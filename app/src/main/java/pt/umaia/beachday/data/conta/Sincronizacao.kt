package pt.umaia.beachday.data.conta

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import androidx.room.withTransaction
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import pt.umaia.beachday.data.local.AppDatabase

/** A nuvem não respondeu a tempo. */
class SemLigacaoNuvem : Exception()

/** Há alterações que ainda não chegaram à nuvem e que se perdiam ao terminar sessão. */
class AlteracoesPorEnviar : Exception()

/** A sessão expirou e os dados do telemóvel são dessa conta: não podem passar para outra. */
class DadosDeOutraConta : Exception()

// Partilhados por todos os ecrãs. O primeiro evita duas sincronizações ao mesmo tempo,
// o segundo evita mudar os dados do telemóvel a meio de uma.
private val trincoSincronizacao = Mutex()
private val trincoDados = Mutex()

/** Envia uma alteração para a nuvem sem tocar no resto da cópia. */
internal fun enviar(documento: DocumentReference, alteracao: Alteracao) {
    val valor = alteracao.valor ?: FieldValue.delete()
    documento.set(
        mapOf(
            alteracao.campo to mapOf(alteracao.chave to valor),
            "atualizadoEm" to System.currentTimeMillis()
        ),
        // Só mexe neste item: o resto da cópia fica como está
        SetOptions.mergeFieldPaths(
            listOf(
                FieldPath.of(alteracao.campo, alteracao.chave),
                FieldPath.of("atualizadoEm")
            )
        )
    ).addOnFailureListener { Log.e("BeachDay", "A nuvem recusou a alteração", it) }
}

class Sincronizacao(context: Context) {
    private val baseDados = AppDatabase.obter(context)
    private val praiaDao = baseDados.praiaDao()
    private val perfilDao = baseDados.perfilDao()
    private val preferencias = context.getSharedPreferences("beachday", Context.MODE_PRIVATE)

    init {
        GestorContas.iniciar(context)
    }

    /** Conta a que pertencem os dados do telemóvel, depois de juntos com a nuvem. */
    private var uidSincronizado: String?
        get() = preferencias.getString("uidSincronizado", null)
        set(valor) = preferencias.edit { putString("uidSincronizado", valor) }

    /**
     * Itens ("campo/chave") mudados que a nuvem ainda não confirmou.
     * Se a sessão expirar, são enviados quando a mesma conta voltar a entrar.
     */
    private var porEnviar: Set<String>
        get() = preferencias.getStringSet("porEnviar", emptySet()).orEmpty().toSet()
        set(valor) = preferencias.edit { putStringSet("porEnviar", valor) }

    // Conta ativa (muda quando se muda de conta)
    private val utilizador: FirebaseUser?
        get() = GestorContas.authAtiva?.currentUser

    val emailAtual: String?
        get() = utilizador?.email

    val nomeAtual: String?
        // Contas de email têm o nome vazio (""), não null
        get() = utilizador?.displayName?.takeIf { it.isNotBlank() }

    /** Foto da conta Google (se houver). */
    val fotoAtual: String?
        get() = utilizador?.let { conta ->
            (conta.providerData.firstOrNull { it.providerId == GoogleAuthProvider.PROVIDER_ID }?.photoUrl
                ?: conta.photoUrl)?.toString()
        }

    val emailVerificado: Boolean
        get() = utilizador?.isEmailVerified == true

    val temGoogle: Boolean
        get() = utilizador?.providerData.orEmpty()
            .any { it.providerId == GoogleAuthProvider.PROVIDER_ID }

    val temPassword: Boolean
        get() = utilizador?.providerData.orEmpty()
            .any { it.providerId == EmailAuthProvider.PROVIDER_ID }

    /** Nome da sessão ativa, para a lista de contas saber onde está cada uma. */
    val sessaoAtual: String?
        get() = GestorContas.ativa.value?.name

    /** O Firebase terminou a sessão sozinho (password mudada, conta apagada noutro lado...). */
    val sessaoExpirada: Boolean
        get() = GestorContas.ativa.value != null && utilizador == null

    // ---------- Iniciar sessão ----------

    // As três devolvem false se a sessão ficou iniciada mas os dados ainda não chegaram da nuvem

    suspend fun entrar(email: String, password: String): Boolean =
        iniciarSessao(email) { auth -> auth.signInWithEmailAndPassword(email, password).await() }

    suspend fun entrarComGoogle(idToken: String, email: String): Boolean =
        iniciarSessao(email) { auth ->
            auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        }

    /** Cria a conta e devolve se o email de confirmação foi enviado. */
    suspend fun criarConta(email: String, password: String): Boolean {
        // Uma conta nova nunca é a dona dos dados. Vê-se antes, para não criar a conta em vão
        if (sessaoExpirada && uidSincronizado != null) throw DadosDeOutraConta()

        var emailEnviado = false
        iniciarSessao(null) { auth ->
            auth.createUserWithEmailAndPassword(email, password).await()
            // A conta já existe: se o email falhar, pode ser pedido outra vez no painel
            try {
                auth.currentUser?.sendEmailVerification()?.await()
                emailEnviado = true
            } catch (e: FirebaseException) {
                Log.w("BeachDay", "O email de confirmação não foi enviado", e)
            }
        }
        return emailEnviado
    }

    /**
     * Inicia sessão numa conta sem mexer nas outras:
     * usa a sessão que já existia para esse email ou cria uma nova.
     * Se falhar (password errada...), a conta ativa continua a mesma.
     */
    private suspend fun iniciarSessao(email: String?, entrar: suspend (FirebaseAuth) -> Unit): Boolean {
        guardarContaAtual()
        val existente = email?.let { GestorContas.sessaoCom(it) }
        val app = existente ?: GestorContas.novaSessao()
        try {
            entrar(FirebaseAuth.getInstance(app))
        } catch (e: Exception) {
            if (existente == null) GestorContas.esquecer(app)
            throw e
        }
        try {
            return mudarPara(app)
        } catch (e: Exception) {
            // Não chegou a mudar de conta: a sessão nova não fica perdida no telemóvel
            if (existente == null && sessaoAtual != app.name) {
                FirebaseAuth.getInstance(app).signOut()
                GestorContas.esquecer(app)
            }
            throw e
        }
    }

    /** Sessão que ainda está iniciada para esta conta (para mudar sem password). */
    fun sessaoValida(nome: String?, email: String): FirebaseApp? {
        if (nome == null) return null
        val app = GestorContas.todas().find { it.name == nome } ?: return null
        val conta = FirebaseAuth.getInstance(app).currentUser ?: return null
        return if (conta.email.equals(email, ignoreCase = true)) app else null
    }

    /**
     * Muda a conta ativa sem perder dados:
     * 1. Confirma que os dados da conta que estava ativa estão na nuvem.
     * 2. Ativa a outra conta e limpa do telemóvel os dados da anterior.
     * 3. Traz os dados da conta nova (e junta os do convidado, se não havia conta).
     *
     * Se o passo 3 falhar, a conta fica ativa na mesma e devolve false:
     * a app volta a tentar quando abrir ou quando houver rede.
     */
    suspend fun mudarPara(app: FirebaseApp): Boolean {
        if (GestorContas.ativa.value?.name != app.name) {
            guardarContaAtual()
            trincoDados.withLock {
                val tinhaConta = utilizador != null
                // Se a sessão expirou sozinha, os dados continuam a ser dessa conta
                val dono = uidSincronizado
                val novo = FirebaseAuth.getInstance(app).currentUser?.uid
                if (!tinhaConta && dono != null && dono != novo) throw DadosDeOutraConta()
                GestorContas.ativar(app)
                when {
                    tinhaConta -> limparDadosLocais()
                    dono != null -> enviarPendentes()
                }
            }
        }
        return try {
            sincronizar()
            true
        } catch (e: SemLigacaoNuvem) {
            Log.w("BeachDay", "Sessão iniciada, mas a nuvem não respondeu", e)
            false
        } catch (e: FirebaseException) {
            Log.w("BeachDay", "Sessão iniciada, mas não foi possível sincronizar", e)
            false
        }
    }

    // A mesma conta voltou a entrar: envia só o que a nuvem não chegou a receber
    private suspend fun enviarPendentes() {
        val documento = documento() ?: return
        val copia = lerTelemovel()
        porEnviar.forEach { item ->
            val (campo, chave) = item.split("/", limit = 2)
            enviar(documento, alteracaoAtual(copia, campo, chave))
        }
    }

    /** Se os dados da conta ativa ainda não foram juntos com a nuvem, junta-os antes de sair dela. */
    private suspend fun guardarContaAtual() {
        val uid = utilizador?.uid ?: return
        if (uidSincronizado != uid) sincronizar()
    }

    /** Espera um pouco que a nuvem receba tudo. Devolve false se ainda faltar alguma coisa. */
    private suspend fun tudoEnviado(app: FirebaseApp): Boolean =
        withTimeoutOrNull(5.seconds) {
            FirebaseFirestore.getInstance(app).waitForPendingWrites().await()
            true
        } ?: false

    // ---------- Conta ativa ----------

    suspend fun reenviarVerificacao() {
        utilizador?.sendEmailVerification()?.await()
    }

    /** Vai buscar ao Firebase o estado mais recente (por exemplo, se o email já foi verificado). */
    suspend fun recarregar() {
        utilizador?.reload()?.await()
    }

    /** Apaga a cópia no Firestore, a conta no Firebase e os dados da conta neste telemóvel. */
    suspend fun apagarConta() {
        // Com os dois trincos, nenhuma sincronização volta a criar a cópia a meio
        trincoSincronizacao.withLock {
            trincoDados.withLock {
                val app = GestorContas.ativa.value ?: return
                val conta = utilizador ?: return
                val documento = documento() ?: return
                val copia = comLimite { documento.get(Source.SERVER).await() }.data
                try {
                    comLimite {
                        documento.delete().await()
                        true
                    }
                    conta.delete().await()
                } catch (e: Exception) {
                    // A conta não foi apagada: volta a pôr a cópia na nuvem
                    copia?.let { documento.set(it) }
                    throw e
                }
                sairDaConta(app)
            }
        }
    }

    suspend fun recuperarPassword(email: String) {
        FirebaseAuth.getInstance().sendPasswordResetEmail(email).await()
    }

    /**
     * Termina a sessão da conta ativa. Os dados ficam na nuvem
     * e o telemóvel volta ao modo convidado.
     * Se houver alterações por enviar, não termina (senão perdiam-se).
     */
    suspend fun terminarSessao() {
        val app = GestorContas.ativa.value ?: return
        guardarContaAtual()
        trincoDados.withLock {
            if (!tudoEnviado(app)) throw AlteracoesPorEnviar()
            FirebaseAuth.getInstance(app).signOut()
            sairDaConta(app)
        }
    }

    // Só se chama com o trincoDados fechado
    private suspend fun sairDaConta(app: FirebaseApp) {
        GestorContas.ativar(null)
        limparDadosLocais()
        GestorContas.esquecer(app)
    }

    /** Termina a sessão em todas as contas guardadas neste telemóvel. */
    suspend fun terminarTodas() {
        if (GestorContas.todas().any { !tudoEnviado(it) }) throw AlteracoesPorEnviar()
        // Também quando a sessão ativa expirou, para limpar os dados dela
        if (GestorContas.ativa.value != null) terminarSessao()
        GestorContas.todas().forEach { app ->
            try {
                FirebaseAuth.getInstance(app).signOut()
                GestorContas.esquecer(app)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Se uma falhar, continua com as outras
                Log.w("BeachDay", "Não foi possível terminar a sessão ${app.name}", e)
            }
        }
    }

    private suspend fun limparDadosLocais() {
        baseDados.withTransaction {
            praiaDao.limparFavoritas()
            praiaDao.apagarVisitas()
            perfilDao.apagarTodos()
        }
        preferencias.edit { putInt("idPerfil", 0) }
        uidSincronizado = null
        porEnviar = emptySet()
    }

    private fun documento(): DocumentReference? {
        val app = GestorContas.ativa.value ?: return null
        val conta = utilizador ?: return null
        return FirebaseFirestore.getInstance(app)
            .collection("utilizadores")
            .document(conta.uid)
            .collection("dados")
            .document("copia")
    }

    // ---------- Sincronização ----------

    /**
     * Faz uma alteração no telemóvel e envia para a nuvem só esse item.
     * Sem rede, o Firestore guarda a alteração e envia-a mais tarde.
     */
    suspend fun alterar(mudarLocal: suspend () -> Alteracao?) {
        val enviada = trincoDados.withLock {
            val alteracao = mudarLocal() ?: return
            if (uidSincronizado != null) porEnviar += "${alteracao.campo}/${alteracao.chave}"
            val documento = documento() ?: return
            if (uidSincronizado != utilizador?.uid) {
                false
            } else {
                enviar(documento, alteracao)
                true
            }
        }
        // A conta ainda não foi junta com a nuvem: tenta agora, e a alteração vai incluída
        if (!enviada) sincronizar()
    }

    /**
     * Põe o telemóvel igual à nuvem.
     * Na primeira vez de cada conta, junta antes os dados que já cá estavam.
     * Se não houver rede, lança um erro e não muda nada.
     */
    suspend fun sincronizar() = trincoSincronizacao.withLock {
        val documento = documento() ?: return@withLock
        val uid = utilizador?.uid ?: return@withLock
        val remoto = comLimite { documento.get(Source.SERVER).await() }

        trincoDados.withLock {
            // A conta pode ter mudado enquanto se esperava pela rede
            if (utilizador?.uid != uid) return@withLock

            val primeiraVez = uidSincronizado != uid ||
                !remoto.exists() || versaoDaCopia(remoto.data) < VERSAO_COPIA
            val copia = if (primeiraVez) {
                juntarNaNuvem(documento, uid)
            } else {
                // Lida da cache, já inclui as alterações deste telemóvel que ainda não seguiram
                val dados = documento.get(Source.CACHE).await().data ?: return@withLock
                lerCopia(dados)
            }
            aplicarNoTelemovel(copia)
            uidSincronizado = uid
            val app = GestorContas.ativa.value
            if (porEnviar.isNotEmpty() && app != null && tudoEnviado(app)) porEnviar = emptySet()
        }
    }

    // A transação garante que dois telemóveis a juntar ao mesmo tempo não se apagam
    private suspend fun juntarNaNuvem(documento: DocumentReference, uid: String): CopiaNuvem {
        val dono = uidSincronizado
        val local = if (dono == null || dono == uid) lerTelemovel() else CopiaNuvem()

        return comLimite {
            documento.firestore.runTransaction { transacao ->
                val nuvem = lerCopia(transacao.get(documento).data.orEmpty())
                val junta = juntar(local, nuvem)
                transacao.set(
                    documento,
                    junta.paraDocumento() + ("atualizadoEm" to System.currentTimeMillis())
                )
                junta
            }.await()
        }
    }

    private suspend fun lerTelemovel() = criarCopia(
        favoritas = praiaDao.idsFavoritas(),
        visitas = praiaDao.todasVisitas(),
        perfis = perfilDao.lista()
    )

    private suspend fun aplicarNoTelemovel(copia: CopiaNuvem) = baseDados.withTransaction {
        val favoritas = praiaDao.idsFavoritas().toSet()
        (favoritas - copia.favoritas).forEach { praiaDao.definirFavorita(it, false) }
        (copia.favoritas - favoritas).forEach { praiaDao.definirFavorita(it, true) }

        val visitas = praiaDao.todasVisitas()
        val chaves = visitas.map { chaveVisita(it) }.toSet()
        val praias = praiaDao.idsPraias().toSet()
        visitas.filter { chaveVisita(it) !in copia.visitas }
            .forEach { praiaDao.apagarVisita(it.id) }
        copia.visitas.filterKeys { it !in chaves }.values
            .filter { it.idPraia in praias }
            .forEach { praiaDao.inserirVisita(it) }

        val perfis = perfilDao.lista()
        val novos = perfisComIdLocal(perfis, copia.perfis.values)
        val idsMantidos = novos.map { it.id }.toSet()
        perfis.filter { it.id !in idsMantidos }.forEach { perfilDao.apagar(it) }
        novos.filter { it !in perfis }.forEach { perfilDao.guardar(it) }
    }

    private suspend fun <T : Any> comLimite(tarefa: suspend () -> T): T =
        withTimeoutOrNull(15.seconds) { tarefa() } ?: throw SemLigacaoNuvem()
}
