package pt.umaia.beachday.ui.praias

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseException
import com.google.gson.JsonParseException
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import pt.umaia.beachday.R
import pt.umaia.beachday.data.PraiaRepository
import pt.umaia.beachday.data.conta.SemLigacaoNuvem
import pt.umaia.beachday.data.conta.Sincronizacao
import pt.umaia.beachday.data.conta.alteracaoFavorita
import pt.umaia.beachday.data.conta.novoIdNuvem
import pt.umaia.beachday.data.conta.perfilApagado
import pt.umaia.beachday.data.conta.perfilGuardado
import pt.umaia.beachday.data.conta.visitaApagada
import pt.umaia.beachday.data.conta.visitaGuardada
import pt.umaia.beachday.data.estadoRede
import pt.umaia.beachday.data.local.AppDatabase
import pt.umaia.beachday.data.local.PerfilUtilizador
import pt.umaia.beachday.data.local.Praia
import pt.umaia.beachday.data.posicaoAtual
import pt.umaia.beachday.data.remote.AvisoIpma
import pt.umaia.beachday.data.remote.IpmaApi
import pt.umaia.beachday.domain.Posicao
import pt.umaia.beachday.domain.PraiaRanking
import pt.umaia.beachday.domain.VisitaComPraia
import pt.umaia.beachday.domain.marcarAvisos
import pt.umaia.beachday.domain.ordenarPorDistancia
import retrofit2.HttpException

private data class Pedido(
    val pesquisa: String,
    val regiao: String?,
    val tipo: String,
    val dia: String,
    val perfil: PerfilUtilizador?
)

// Os avisos mudam durante o dia, por isso voltam a ser pedidos ao fim deste tempo
private const val VALIDADE_AVISOS = 30 * 60 * 1000L

/** Hoje e os dois dias seguintes. */
private fun proximosDias(): List<String> = (0..2).map { deslocamento ->
    val calendario = Calendar.getInstance()
    calendario.add(Calendar.DAY_OF_YEAR, deslocamento)
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(calendario.time)
}

class PraiasViewModel(
    application: Application,
    // Guarda os filtros se o Android fechar a app em segundo plano
    estadoGuardado: SavedStateHandle
) : AndroidViewModel(application) {
    private val repository = PraiaRepository(
        application,
        AppDatabase.obter(application).praiaDao(),
        IpmaApi.criar()
    )

    private val perfilDao = AppDatabase.obter(application).perfilDao()
    private val sincronizacao = Sincronizacao(application)

    private val preferencias =
        application.getSharedPreferences("beachday", Context.MODE_PRIVATE)

    private val _dias = MutableStateFlow(proximosDias())
    val dias: StateFlow<List<String>> = _dias

    val pesquisa = estadoGuardado.getMutableStateFlow("pesquisa", "")
    val regiao = estadoGuardado.getMutableStateFlow<String?>("regiao", null)
    val tipo = estadoGuardado.getMutableStateFlow("tipo", "Costeiras")
    val dia = estadoGuardado.getMutableStateFlow("dia", dias.value.first())

    /** null = lista ordenada pela nota. Fica só na memória, para não guardar onde a pessoa está. */
    val posicao = MutableStateFlow<Posicao?>(null)
    val aLocalizar = MutableStateFlow(false)
    val erroLocalizacao = MutableStateFlow<String?>(null)
    private var localizacao: Job? = null

    val idPerfil = MutableStateFlow(preferencias.getInt("idPerfil", 0))

    // Quando se muda de conta, o perfil escolhido volta a "Apanhar sol":
    // ouvir a preferência evita ficar com o id de um perfil da conta anterior
    private val ouvintePreferencias =
        SharedPreferences.OnSharedPreferenceChangeListener { _, chave ->
            if (chave == "idPerfil") idPerfil.value = preferencias.getInt("idPerfil", 0)
        }

    init {
        preferencias.registerOnSharedPreferenceChangeListener(ouvintePreferencias)
    }

    override fun onCleared() {
        preferencias.unregisterOnSharedPreferenceChangeListener(ouvintePreferencias)
    }

    val perfis = perfilDao.todos()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val perfil = combine(idPerfil, perfis) { id, lista -> lista.find { it.id == id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val avisos = MutableStateFlow<List<AvisoIpma>>(emptyList())
    val aAtualizar = MutableStateFlow(false)
    val botaoBloqueado = MutableStateFlow(false)
    val erroAtualizacao = MutableStateFlow<String?>(null)

    /** Fica true se ainda não foi possível saber os avisos do IPMA. */
    val semAvisos = MutableStateFlow(false)
    private var avisosPedidosEm = 0L
    private val trincoAtualizacao = Mutex()
    private val praiasImportadas = CompletableDeferred<Unit>()
    private var sincronizacaoAoAbrir: Job? = null

    val temRede = estadoRede(application)
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    @OptIn(ExperimentalCoroutinesApi::class)
    val ultimaAtualizacao = dias.flatMapLatest { repository.ultimaAtualizacao(it.first()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    // null = ainda a carregar (para não dizer que não há praias)
    val praias: StateFlow<List<PraiaRanking>?> = combine(
        combine(pesquisa, regiao, tipo) { texto, zona, filtro -> Triple(texto, zona, filtro) },
        dia,
        perfil
    ) { (texto, zona, filtro), diaEscolhido, perfilAtual ->
        Pedido(texto, zona, filtro, diaEscolhido, perfilAtual)
    }.flatMapLatest { pedido ->
        combine(
            repository.ranking(
                pedido.pesquisa, pedido.regiao, pedido.tipo,
                pedido.dia, pedido.perfil
            ),
            avisos,
            posicao
        ) { lista, avisosAtuais, posicaoAtual ->
            val comAvisos = marcarAvisos(lista, avisosAtuais, pedido.dia)
            if (posicaoAtual == null) comAvisos else ordenarPorDistancia(comAvisos, posicaoAtual)
        }
    }.onStart { praiasImportadas.await() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val favoritas: StateFlow<List<PraiaRanking>?> = combine(dia, perfil) { diaEscolhido, perfilAtual ->
        diaEscolhido to perfilAtual
    }.flatMapLatest { (diaEscolhido, perfilAtual) ->
        combine(
            repository.rankingFavoritas(diaEscolhido, perfilAtual),
            avisos
        ) { lista, avisosAtuais -> marcarAvisos(lista, avisosAtuais, diaEscolhido) }
    }.onStart { praiasImportadas.await() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // Melhor praia de cada um dos 3 dias, para o ecrã de escolha do dia
    @OptIn(ExperimentalCoroutinesApi::class)
    val melhoresPorDia = combine(tipo, perfil, dias) { filtro, perfilAtual, lista ->
        Triple(filtro, perfilAtual, lista)
    }.flatMapLatest { (filtro, perfilAtual, diasAtuais) ->
        combine(
            diasAtuais.map { diaLista ->
                combine(
                    repository.ranking("", null, filtro, diaLista, perfilAtual),
                    avisos
                ) { lista, avisosAtuais ->
                    diaLista to marcarAvisos(lista, avisosAtuais, diaLista)
                        .firstOrNull { it.nota != null }
                }
            }
        ) { melhores -> melhores.toMap() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val visitas: StateFlow<List<VisitaComPraia>?> = repository.visitas()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            repository.importarSeNecessario()
            praiasImportadas.complete(Unit)
        }
        // Quando a rede volta, tenta outra vez o que tinha falhado
        viewModelScope.launch {
            temRede.filter { it }.collect { atualizarAoAbrir() }
        }
    }

    /** Chamado sempre que a app abre: pode ter ficado em segundo plano horas ou dias. */
    fun atualizarAoAbrir() {
        _dias.value = proximosDias()
        if (dia.value !in dias.value) dia.value = dias.value.first()

        viewModelScope.launch {
            praiasImportadas.await()
            atualizarDados()
        }
        sincronizarAoAbrir()
    }

    /** Passou da meia-noite com a app aberta: "Hoje" tem de mudar. */
    fun verificarDia() {
        if (dias.value != proximosDias()) atualizarAoAbrir()
    }

    /** Traz da nuvem o que mudou noutros telemóveis. */
    private fun sincronizarAoAbrir() {
        if (sincronizacaoAoAbrir?.isActive == true) return
        sincronizacaoAoAbrir = viewModelScope.launch {
            praiasImportadas.await()
            comNuvem { sincronizacao.sincronizar() }
        }
    }

    private fun texto(@StringRes id: Int, vararg valores: Any): String =
        getApplication<Application>().getString(id, *valores)

    fun nomeDia(valor: String, lista: List<String>): String = when (lista.indexOf(valor)) {
        0 -> texto(R.string.hoje)
        1 -> texto(R.string.amanha)
        2 -> texto(R.string.depois_de_amanha)
        else -> valor
    }

    fun escolherDia(valor: String) {
        dia.value = valor
        // Uma pesquisa antiga podia esconder a praia que o cartão do dia mostra
        pesquisa.value = ""
    }

    fun escolherPerfil(id: Int) {
        idPerfil.value = id
        preferencias.edit { putInt("idPerfil", id) }
    }

    fun guardarPerfil(novo: PerfilUtilizador) {
        viewModelScope.launch {
            comNuvem {
                sincronizacao.alterar {
                    // O id local pode ter mudado com uma sincronização, o da nuvem não
                    val idNuvem = novo.idNuvem.ifBlank { novoIdNuvem() }
                    val atual = perfilDao.lista().find { it.idNuvem == idNuvem }
                    val perfil = novo.copy(id = atual?.id ?: 0, idNuvem = idNuvem)
                    escolherPerfil(perfilDao.guardar(perfil).toInt())
                    perfilGuardado(perfil)
                }
            }
        }
    }

    fun apagarPerfil(antigo: PerfilUtilizador) {
        viewModelScope.launch {
            comNuvem {
                sincronizacao.alterar {
                    perfilDao.apagar(antigo)
                    if (idPerfil.value == antigo.id) escolherPerfil(0)
                    perfilApagado(antigo)
                }
            }
        }
    }

    fun atualizar() {
        if (!temRede.value || aAtualizar.value || botaoBloqueado.value) return
        // Já aqui, para um segundo toque não pedir tudo outra vez
        aAtualizar.value = true
        viewModelScope.launch { atualizarDados(forcar = true) }
    }

    private suspend fun atualizarDados(forcar: Boolean = false) {
        val correuBem = trincoAtualizacao.withLock { pedirDados(forcar) }

        if (forcar && correuBem) {
            botaoBloqueado.value = true
            delay(30.seconds)
            botaoBloqueado.value = false
        }
    }

    private suspend fun pedirDados(forcar: Boolean): Boolean {
        if (!forcar && erroAtualizacao.value == null && repository.dadosRecentes()) {
            val validos = System.currentTimeMillis() - avisosPedidosEm in 0 until VALIDADE_AVISOS
            if (!validos) atualizarAvisos()
            return true
        }

        aAtualizar.value = true
        var correuBem = false

        try {
            repository.associarAoIpma()
            repository.atualizarDias(null)
            erroAtualizacao.value = null
            correuBem = true
        } catch (e: IOException) {
            Log.e("BeachDay", "Sem ligação ao IPMA", e)
            erroAtualizacao.value = texto(R.string.erro_ligar_ipma)
        } catch (e: HttpException) {
            Log.e("BeachDay", "Erro do IPMA: ${e.code()}", e)
            erroAtualizacao.value = texto(R.string.erro_resposta_ipma, e.code())
        } catch (e: JsonParseException) {
            Log.e("BeachDay", "Formato inesperado do IPMA", e)
            erroAtualizacao.value = texto(R.string.erro_formato_ipma)
        } finally {
            aAtualizar.value = false
        }

        atualizarAvisos()
        return correuBem
    }

    private suspend fun atualizarAvisos() {
        try {
            avisos.value = repository.obterAvisos()
            avisosPedidosEm = System.currentTimeMillis()
        } catch (e: IOException) {
            Log.e("BeachDay", "Sem ligação aos avisos do IPMA", e)
        } catch (e: HttpException) {
            Log.e("BeachDay", "Erro nos avisos do IPMA: ${e.code()}", e)
        } catch (e: JsonParseException) {
            Log.e("BeachDay", "Formato inesperado dos avisos do IPMA", e)
        }
        semAvisos.value = avisosPedidosEm == 0L
    }

    fun escolherRegiao(novaRegiao: String?) {
        regiao.value = novaRegiao
    }

    fun ordenarPelaNota() {
        localizacao?.cancel()
        posicao.value = null
        erroLocalizacao.value = null
    }

    /** O ecrã pede a autorização antes de chamar esta função. */
    fun ordenarPelaDistancia() {
        if (localizacao?.isActive == true) return
        erroLocalizacao.value = null
        aLocalizar.value = true
        localizacao = viewModelScope.launch {
            try {
                val atual = posicaoAtual(getApplication())
                posicao.value = atual
                if (atual == null) erroLocalizacao.value = texto(R.string.erro_localizacao)
            } finally {
                aLocalizar.value = false
            }
        }
    }

    fun localizacaoRecusada() {
        erroLocalizacao.value = texto(R.string.localizacao_recusada)
    }

    fun definirFavorita(id: Int, favorita: Boolean) {
        viewModelScope.launch {
            comNuvem {
                sincronizacao.alterar {
                    repository.definirFavorita(id, favorita)
                    alteracaoFavorita(id, favorita)
                }
            }
        }
    }

    fun registarVisita(idPraia: Int, nota: Int, comentario: String) {
        viewModelScope.launch {
            comNuvem {
                sincronizacao.alterar {
                    visitaGuardada(
                        repository.registarVisita(idPraia, nota, comentario.trim().ifBlank { null })
                    )
                }
            }
        }
    }

    fun apagarVisita(id: Int) {
        viewModelScope.launch {
            comNuvem {
                sincronizacao.alterar { repository.apagarVisita(id)?.let { visitaApagada(it) } }
            }
        }
    }

    // Se a nuvem falhar, os dados ficam no telemóvel e tenta-se outra vez mais tarde
    private suspend fun comNuvem(tarefa: suspend () -> Unit) {
        try {
            tarefa()
        } catch (e: SemLigacaoNuvem) {
            Log.w("BeachDay", "A nuvem não respondeu", e)
        } catch (e: FirebaseException) {
            Log.w("BeachDay", "Não foi possível sincronizar", e)
        } catch (e: IllegalStateException) {
            // A sessão terminou a meio. Um cancelamento normal tem de continuar
            if (e is CancellationException) throw e
            Log.w("BeachDay", "Sincronização interrompida", e)
        }
    }

    fun praia(id: Int) = repository.obter(id)

    fun previsao(praia: Praia, perfilAtual: PerfilUtilizador?) =
        repository.previsao(praia, perfilAtual)

    suspend fun carregarPrevisao(praia: Praia): String? {
        if (!temRede.value) return null

        return try {
            repository.atualizarPrevisao(praia)
            null
        } catch (e: IOException) {
            Log.e("BeachDay", "Sem ligação ao IPMA", e)
            texto(R.string.erro_ligar_ipma)
        } catch (e: HttpException) {
            Log.e("BeachDay", "Erro do IPMA: ${e.code()}", e)
            texto(R.string.erro_resposta_ipma, e.code())
        } catch (e: JsonParseException) {
            Log.e("BeachDay", "Formato inesperado do IPMA", e)
            texto(R.string.erro_formato_ipma)
        }
    }
}
