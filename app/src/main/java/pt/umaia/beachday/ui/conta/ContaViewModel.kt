package pt.umaia.beachday.ui.conta

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.content.edit
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import pt.umaia.beachday.R
import pt.umaia.beachday.data.conta.AlteracoesPorEnviar
import pt.umaia.beachday.data.conta.DadosDeOutraConta
import pt.umaia.beachday.data.conta.SemLigacaoNuvem
import pt.umaia.beachday.data.conta.Sincronizacao
import pt.umaia.beachday.data.conta.guardarPassword
import pt.umaia.beachday.data.conta.limparContaGoogle
import pt.umaia.beachday.data.conta.pedirContaGoogle

data class EstadoConta(
    val email: String? = null,
    val nome: String? = null,
    val foto: String? = null,
    val emailVerificado: Boolean = false,
    val temGoogle: Boolean = false,
    val temPassword: Boolean = false,
    val sessaoExpirada: Boolean = false
)

/**
 * Conta que já iniciou sessão neste telemóvel.
 * [sessao] é o nome da sessão guardada: enquanto existir, muda-se para a conta sem password.
 * [sessaoTerminada] fica true quando o utilizador carrega em "Terminar sessão" nessa conta.
 */
data class ContaGuardada(
    val email: String,
    val nome: String?,
    val foto: String?,
    val google: Boolean,
    val sessao: String? = null,
    val sessaoTerminada: Boolean = false
)

/**
 * Folha que sobe do fundo:
 * ENTRAR e CRIAR têm Google e email; CONTA é para voltar a uma conta conhecida (só a password).
 */
enum class Folha { ENTRAR, CRIAR, CONTA }

/** O utilizador escolheu na janela do Google uma conta diferente da que queria. */
private class ContaGoogleDiferente(val esperada: String) : Exception()

/** O Firebase terminou a sessão sozinho (password mudada, conta apagada noutro lado...). */
private class SessaoExpirada : Exception()

// Em que situação aconteceu o erro, para a mensagem fazer sentido
private enum class Acao { EMAIL, GOOGLE, APAGAR, OUTRA }

class ContaViewModel(application: Application) : AndroidViewModel(application) {
    private val sincronizacao = Sincronizacao(application)
    private val preferencias = application.getSharedPreferences("contas", Context.MODE_PRIVATE)

    val estado = MutableStateFlow(lerEstado())
    val aCarregar = MutableStateFlow(false)
    val mensagem = MutableStateFlow<String?>(null)

    val painelAberto = MutableStateFlow(false)
    val folha = MutableStateFlow<Folha?>(null)

    /** Conta para onde se quer voltar (Folha.CONTA). */
    val contaAlvo = MutableStateFlow<ContaGuardada?>(null)
    val contasGuardadas = MutableStateFlow(lerContas())

    private fun lerEstado() = EstadoConta(
        email = sincronizacao.emailAtual,
        nome = sincronizacao.nomeAtual,
        foto = sincronizacao.fotoAtual,
        emailVerificado = sincronizacao.emailVerificado,
        temGoogle = sincronizacao.temGoogle,
        temPassword = sincronizacao.temPassword,
        sessaoExpirada = sincronizacao.sessaoExpirada
    )

    private fun atualizarEstado() {
        estado.value = lerEstado()
    }

    // ---------- Painel e folha ----------

    fun abrirPainel() {
        atualizarEstado()
        mensagem.value = null
        painelAberto.value = true
    }

    fun fecharPainel() {
        painelAberto.value = false
        mensagem.value = null
    }

    fun abrirFolha(qual: Folha) {
        mensagem.value = null
        painelAberto.value = false
        folha.value = qual
    }

    fun fecharFolha() {
        folha.value = null
        contaAlvo.value = null
        mensagem.value = null
    }

    // ---------- Contas guardadas neste telemóvel ----------

    private fun lerContas(): List<ContaGuardada> = try {
        val lista = JSONArray(preferencias.getString("lista", "[]"))
        (0 until lista.length()).map { i ->
            val conta = lista.getJSONObject(i)
            ContaGuardada(
                email = conta.getString("email"),
                nome = conta.optString("nome").ifBlank { null },
                foto = conta.optString("foto").ifBlank { null },
                google = conta.optBoolean("google"),
                sessao = conta.optString("sessao").ifBlank { null },
                sessaoTerminada = conta.optBoolean("sessaoTerminada")
            )
        }
    } catch (e: Exception) {
        Log.w("BeachDay", "Lista de contas guardadas inválida", e)
        emptyList()
    }

    private fun gravarContas(contas: List<ContaGuardada>) {
        val lista = JSONArray()
        contas.forEach { conta ->
            lista.put(
                JSONObject()
                    .put("email", conta.email)
                    .put("nome", conta.nome.orEmpty())
                    .put("foto", conta.foto.orEmpty())
                    .put("google", conta.google)
                    .put("sessao", conta.sessao.orEmpty())
                    .put("sessaoTerminada", conta.sessaoTerminada)
            )
        }
        preferencias.edit { putString("lista", lista.toString()) }
        contasGuardadas.value = contas
    }

    /** Guarda (ou atualiza) a conta ativa na lista, com a sessão onde está. */
    private fun lembrarContaAtual(google: Boolean) {
        val email = sincronizacao.emailAtual ?: return
        val antiga = contasGuardadas.value.find { it.email.equals(email, ignoreCase = true) }
        val outras = contasGuardadas.value.filter { it !== antiga }
        val atual = ContaGuardada(
            email = email,
            nome = sincronizacao.nomeAtual ?: antiga?.nome,
            foto = sincronizacao.fotoAtual ?: antiga?.foto,
            google = google || antiga?.google == true,
            sessao = sincronizacao.sessaoAtual
        )
        gravarContas(listOf(atual) + outras)
    }

    fun removerConta(conta: ContaGuardada) {
        gravarContas(contasGuardadas.value.filter { it.email != conta.email })
    }

    private fun marcarSessaoTerminada(emails: Set<String>?) {
        gravarContas(
            contasGuardadas.value.map {
                if (emails == null || it.email in emails) it.copy(sessaoTerminada = true, sessao = null) else it
            }
        )
    }

    // ---------- Mudar de conta e iniciar sessão ----------

    /**
     * Tocar numa conta da lista:
     * - se a sessão dessa conta ainda está iniciada, muda logo (sem password);
     * - se não, pede só o que falta para ESSA conta (Google ou password).
     */
    fun mudarParaConta(context: Context, conta: ContaGuardada) {
        val sessao = sincronizacao.sessaoValida(conta.sessao, conta.email)
        when {
            sessao != null -> executar(Acao.OUTRA, fecharNoFim = true) {
                val completa = sincronizacao.mudarPara(sessao)
                comDados(texto(R.string.mudaste_para, conta.email), completa)
            }
            conta.google -> entrarComGoogle(context, esperada = conta.email)
            else -> {
                contaAlvo.value = conta
                abrirFolha(Folha.CONTA)
            }
        }
    }

    /** "Continuar com Google". Com [esperada], só aceita essa conta Google. */
    fun entrarComGoogle(context: Context, esperada: String? = null) {
        executar(Acao.GOOGLE, fecharNoFim = true) {
            val google = pedirContaGoogle(context)
            if (esperada != null && !google.email.equals(esperada, ignoreCase = true)) {
                throw ContaGoogleDiferente(esperada)
            }
            val completa = sincronizacao.entrarComGoogle(google.idToken, google.email)
            lembrarContaAtual(google = true)
            comDados(texto(R.string.sessao_iniciada, google.email), completa)
        }
    }

    fun entrarComEmail(context: Context, email: String, password: String) {
        if (!dadosValidos(email, password)) return

        executar(Acao.EMAIL, fecharNoFim = true) {
            val completa = sincronizacao.entrar(email.trim(), password)
            lembrarContaAtual(google = false)
            guardarPassword(context, email.trim(), password)
            comDados(texto(R.string.sessao_iniciada, email.trim()), completa)
        }
    }

    fun criarConta(context: Context, email: String, password: String) {
        if (!dadosValidos(email, password)) return

        executar(Acao.EMAIL, fecharNoFim = true) {
            val emailEnviado = sincronizacao.criarConta(email.trim(), password)
            lembrarContaAtual(google = false)
            guardarPassword(context, email.trim(), password)
            if (emailEnviado) texto(R.string.conta_criada)
            else texto(R.string.conta_criada_sem_email)
        }
    }

    // ---------- Conta ativa ----------

    fun reenviarVerificacao() {
        executar(Acao.OUTRA) {
            sincronizacao.reenviarVerificacao()
            texto(R.string.confirmacao_reenviada)
        }
    }

    fun jaVerifiquei() {
        executar(Acao.OUTRA) {
            sincronizacao.recarregar()
            if (sincronizacao.emailVerificado) texto(R.string.email_confirmado) else texto(R.string.email_por_confirmar)
        }
    }

    fun recuperarPassword(email: String) {
        if (email.isBlank()) {
            mensagem.value = texto(R.string.escreve_email)
            return
        }

        executar(Acao.EMAIL) {
            sincronizacao.recuperarPassword(email.trim())
            texto(R.string.recuperacao_enviada)
        }
    }

    fun sincronizar() {
        executar(Acao.OUTRA) {
            if (sincronizacao.emailAtual == null) throw SessaoExpirada()
            sincronizacao.sincronizar()
            texto(R.string.dados_sincronizados)
        }
    }

    fun terminarSessao() {
        executar(Acao.OUTRA, fecharNoFim = true) {
            val email = sincronizacao.emailAtual
            sincronizacao.terminarSessao()
            email?.let { marcarSessaoTerminada(setOf(it)) }
            limparGoogle()
            texto(R.string.sessao_terminada_nuvem)
        }
    }

    fun terminarTodas() {
        executar(Acao.OUTRA, fecharNoFim = true) {
            sincronizacao.terminarTodas()
            limparGoogle()
            marcarSessaoTerminada(null)
            texto(R.string.terminaste_todas)
        }
    }

    fun apagarConta() {
        executar(Acao.APAGAR, fecharNoFim = true) {
            val email = sincronizacao.emailAtual
            sincronizacao.apagarConta()
            limparGoogle()
            gravarContas(contasGuardadas.value.filter { it.email != email })
            texto(R.string.conta_apagada)
        }
    }

    // ---------- Auxiliares ----------

    private fun texto(@StringRes id: Int, vararg valores: Any): String =
        getApplication<Application>().getString(id, *valores)

    // Avisa quando a sessão começou mas a nuvem não respondeu
    private fun comDados(mensagem: String, completa: Boolean): String =
        if (completa) mensagem else "$mensagem ${texto(R.string.dados_depois)}"

    private suspend fun limparGoogle() {
        try {
            limparContaGoogle(getApplication())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("BeachDay", "Não foi possível limpar a conta escolhida", e)
        }
    }

    private fun dadosValidos(email: String, password: String): Boolean {
        if (email.isBlank() || password.isBlank()) {
            mensagem.value = texto(R.string.preenche_dados)
            return false
        }
        return true
    }

    /**
     * Corre a [tarefa] e mostra a mensagem que ela devolve.
     * Com [fecharNoFim], fecha o painel e a folha quando corre bem
     * (a mensagem aparece então numa barra no fundo do ecrã).
     */
    private fun executar(
        acao: Acao,
        fecharNoFim: Boolean = false,
        tarefa: suspend () -> String
    ) {
        if (aCarregar.value) return

        viewModelScope.launch {
            aCarregar.value = true
            mensagem.value = try {
                val resultado = tarefa()
                if (fecharNoFim) {
                    folha.value = null
                    contaAlvo.value = null
                    painelAberto.value = false
                }
                resultado
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("BeachDay", "Erro na conta", e)
                traduzirErro(e, acao)
            } finally {
                aCarregar.value = false
                atualizarEstado()
            }
        }
    }

    // Devolve null quando não é preciso mostrar nada (por exemplo, o utilizador fechou a janela)
    private fun traduzirErro(erro: Exception, acao: Acao): String? = when (erro) {
        is GetCredentialCancellationException ->
            null
        is AlteracoesPorEnviar ->
            texto(R.string.erro_por_enviar)
        is SemLigacaoNuvem ->
            texto(R.string.erro_nuvem)
        is DadosDeOutraConta ->
            texto(R.string.erro_outra_conta)
        is SessaoExpirada ->
            texto(R.string.erro_sessao_expirou)
        is ContaGoogleDiferente ->
            texto(R.string.erro_google_diferente, erro.esperada)
        is NoCredentialException ->
            texto(R.string.erro_sem_google)
        is FirebaseAuthRecentLoginRequiredException ->
            texto(R.string.erro_entrar_de_novo)
        is FirebaseAuthWeakPasswordException ->
            texto(R.string.erro_password_curta)
        is FirebaseAuthUserCollisionException ->
            if (acao == Acao.GOOGLE) texto(R.string.erro_email_com_password)
            else texto(R.string.erro_email_usado)
        is FirebaseAuthInvalidUserException ->
            when (erro.errorCode) {
                "ERROR_USER_DISABLED" -> texto(R.string.erro_conta_desativada)
                "ERROR_USER_TOKEN_EXPIRED", "ERROR_INVALID_USER_TOKEN" ->
                    texto(R.string.erro_sessao_expirou)
                else -> texto(R.string.erro_sem_conta)
            }
        is FirebaseTooManyRequestsException ->
            texto(R.string.erro_tentativas)
        is FirebaseAuthInvalidCredentialsException ->
            if (erro.errorCode == "ERROR_INVALID_EMAIL") texto(R.string.erro_email_invalido)
            else if (acao == Acao.EMAIL) texto(R.string.erro_dados_incorretos)
            else texto(R.string.erro_google)
        is FirebaseNetworkException ->
            texto(R.string.sem_ligacao)
        is FirebaseFirestoreException ->
            if (erro.code == FirebaseFirestoreException.Code.UNAVAILABLE) texto(R.string.sem_ligacao)
            else texto(R.string.erro_sincronizar, erro.code)
        else ->
            texto(R.string.erro_geral)
    }
}
