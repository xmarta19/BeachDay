package pt.umaia.beachday.data

import android.content.Context
import android.location.Location
import androidx.core.content.edit
import com.google.gson.Gson
import com.google.gson.JsonParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import pt.umaia.beachday.data.local.AssociacaoIpma
import pt.umaia.beachday.data.local.CacheMar
import pt.umaia.beachday.data.local.CacheTempo
import pt.umaia.beachday.data.local.PerfilUtilizador
import pt.umaia.beachday.data.local.Praia
import pt.umaia.beachday.data.local.PraiaDao
import pt.umaia.beachday.data.local.Visita
import pt.umaia.beachday.data.remote.AvisoIpma
import pt.umaia.beachday.data.remote.IpmaApi
import pt.umaia.beachday.data.remote.LocalIpma
import pt.umaia.beachday.data.remote.RespostaMar
import pt.umaia.beachday.domain.DiaPrevisao
import pt.umaia.beachday.domain.PraiaRanking
import pt.umaia.beachday.domain.areaAvisoCosta
import pt.umaia.beachday.domain.avaliar
import pt.umaia.beachday.domain.calcularNota
import pt.umaia.beachday.domain.numeroIpma
import pt.umaia.beachday.domain.orientacaoPraia
import pt.umaia.beachday.domain.perfilAceitaPraia
import pt.umaia.beachday.domain.tipoPraiaDoPerfil
import pt.umaia.beachday.domain.relacaoVento
import pt.umaia.beachday.domain.textoPesquisa
import retrofit2.HttpException

private const val VALIDADE_DADOS = 30 * 60 * 1000L

// Aumenta quando muda a forma de associar as praias ao IPMA, para refazer as que já existem
private const val VERSAO_ASSOCIACAO = 2

class PraiaRepository(
    private val context: Context,
    private val dao: PraiaDao,
    private val api: IpmaApi
) {
    private val preferencias =
        context.getSharedPreferences("beachday", Context.MODE_PRIVATE)

    private fun recente(instante: Long?): Boolean =
        // Um instante no futuro (relógio que esteve adiantado) não conta
        instante != null && System.currentTimeMillis() - instante in 0 until VALIDADE_DADOS

    /** Só conta uma atualização que chegou ao fim: a meio, faltam cidades ou o mar. */
    fun dadosRecentes(): Boolean = recente(preferencias.getLong("atualizacaoCompleta", 0))

    fun obter(id: Int) = dao.obter(id)

    fun ultimaAtualizacao(hoje: String) = dao.ultimaAtualizacao(hoje)

    suspend fun importarSeNecessario() {
        if (dao.contar() > 0) return

        dao.inserirTodas(lerPraias())
    }

    private suspend fun lerPraias(): List<Praia> = withContext(Dispatchers.IO) {
        context.assets.open("praias.json").bufferedReader().use {
            Gson().fromJson(it, Array<Praia>::class.java).toList()
        }
    }

    suspend fun associarAoIpma() {
        val atualizada = preferencias.getInt("versaoAssociacao", 0) == VERSAO_ASSOCIACAO
        if (atualizada && dao.contarSemAssociacao() == 0) return

        val locaisTempo = api.obterLocaisTempo().data.orEmpty()
        val locaisMar = api.obterLocaisMar()
        if (locaisTempo.isEmpty() || locaisMar.isEmpty()) {
            throw JsonParseException("O IPMA não enviou os locais")
        }

        // O tipo volta a ser lido do ficheiro, para corrigir as praias já importadas
        val tipos = lerPraias().associate { it.id to it.tipo }

        val praias = dao.listarTodas().map { guardada ->
            val praia = guardada.copy(tipo = tipos[guardada.id] ?: guardada.tipo)
            val tempo = localMaisProximo(praia, locaisTempo)
            val mar = if (praia.tipo == "fluvial") {
                null
            } else {
                localMaisProximo(praia, locaisMar)
            }

            val area = if (praia.tipo == "fluvial") null else areaAvisoCosta(praia)

            AssociacaoIpma(
                id = praia.id,
                tipo = praia.tipo,
                idLocalTempo = tempo?.globalIdLocal,
                nomeLocalTempo = tempo?.local,
                idAreaAviso = area ?: tempo?.idAreaAviso,
                idLocalMar = mar?.globalIdLocal,
                nomeLocalMar = mar?.local
            )
        }

        dao.atualizarAssociacoes(praias)
        preferencias.edit { putInt("versaoAssociacao", VERSAO_ASSOCIACAO) }
    }

    /**
     * Atualiza as cidades e o mar. Se o IPMA falhar num pedido, continua com os outros
     * e lança o erro no fim. Sem rede, para logo.
     */
    suspend fun atualizarDias(regiao: String?) {
        var falha: Exception? = null
        suspend fun tentar(pedido: suspend () -> Unit) {
            try {
                pedido()
            } catch (e: HttpException) {
                falha = e
            } catch (e: JsonParseException) {
                falha = e
            }
        }

        dao.locaisTempo(regiao).forEach { id -> tentar { guardarTempo(id) } }
        (0..2).forEach { dia ->
            tentar { dao.guardarMar(paraCache(api.obterPrevisaoMar(dia))) }
        }

        falha?.let { throw it }
        preferencias.edit { putLong("atualizacaoCompleta", System.currentTimeMillis()) }
    }

    private fun paraCache(resposta: RespostaMar): List<CacheMar> {
        val dia = resposta.forecastDate ?: return emptyList()
        val agora = System.currentTimeMillis()
        return resposta.data.orEmpty().mapNotNull {
            val altura = numeroIpma(it.totalSeaMax)
            val agua = numeroIpma(it.sstMax)
            if (altura == null || agua == null) null
            else CacheMar(it.globalIdLocal, dia, altura, agua, agora)
        }
    }

    private suspend fun guardarTempo(id: Int) {
        val agora = System.currentTimeMillis()
        val dados = api.obterPrevisaoTempo(id).data.orEmpty().mapNotNull {
            val dia = it.forecastDate
            val temperatura = numeroIpma(it.tMax)
            val chuva = numeroIpma(it.precipitaProb)
            if (dia == null || temperatura == null || chuva == null) {
                null
            } else {
                CacheTempo(
                    idLocal = id,
                    dia = dia,
                    temperaturaMaxima = temperatura,
                    probabilidadeChuva = chuva,
                    classeVento = it.classWindSpeed,
                    atualizadoEm = agora,
                    direcaoVento = it.predWindDir
                )
            }
        }
        dao.guardarTempo(dados)
    }

    fun ranking(
        pesquisa: String,
        regiao: String?,
        tipo: String,
        dia: String,
        perfil: PerfilUtilizador?
    ) = combine(
        dao.daRegiao(regiao),
        dao.tempoDoDia(dia),
        dao.marDoDia(dia)
    ) { praias, tempo, mar ->
        val procurado = textoPesquisa(pesquisa)
        val filtradas = praias.filter { praia ->
            // Se o perfil já escolhe o tipo de praia, o filtro da lista não conta
            val tipoCerto = tipoPraiaDoPerfil(perfil) != null || when (tipo) {
                "Costeiras" -> praia.tipo != "fluvial"
                "Fluviais" -> praia.tipo == "fluvial"
                else -> true
            }
            val perfilCerto = perfilAceitaPraia(perfil, praia)
            tipoCerto && perfilCerto && procurado in textoPesquisa(praia.nome)
        }
        ordenarPorNota(filtradas, tempo, mar, perfil)
    }.flowOn(Dispatchers.Default)

    fun rankingFavoritas(dia: String, perfil: PerfilUtilizador?) = combine(
        dao.favoritas(),
        dao.tempoDoDia(dia),
        dao.marDoDia(dia)
    ) { praias, tempo, mar ->
        ordenarPorNota(praias, tempo, mar, perfil)
    }.flowOn(Dispatchers.Default)

    private fun ordenarPorNota(
        praias: List<Praia>,
        tempo: List<CacheTempo>,
        mar: List<CacheMar>,
        perfil: PerfilUtilizador?
    ): List<PraiaRanking> {
        val tempoPorLocal = tempo.associateBy { it.idLocal }
        val marPorLocal = mar.associateBy { it.idLocal }

        return praias.map { praia ->
            val diaTempo = tempoPorLocal[praia.idLocalTempo]
            val diaMar = marPorLocal[praia.idLocalMar]
            val nota = diaTempo?.let {
                calcularNota(
                    perfil = perfil,
                    praia = praia,
                    temperaturaMaxima = it.temperaturaMaxima,
                    probabilidadeChuva = it.probabilidadeChuva,
                    classeVento = it.classeVento,
                    alturaMaximaMar = diaMar?.alturaMaximaMar,
                    temperaturaMaximaAgua = diaMar?.temperaturaMaximaAgua
                )
            }
            PraiaRanking(
                praia = praia,
                nota = nota,
                semMar = nota != null && diaMar == null && praia.tipo != "fluvial"
            )
        }.sortedWith(
            compareByDescending<PraiaRanking> { it.nota ?: -1 }
                .thenByDescending { it.praia.favorita }
                .thenBy { it.praia.nome }
        )
    }

    suspend fun definirFavorita(id: Int, favorita: Boolean) =
        dao.definirFavorita(id, favorita)

    suspend fun registarVisita(idPraia: Int, nota: Int, comentario: String?): Visita {
        val visita = Visita(
            idPraia = idPraia,
            data = System.currentTimeMillis(),
            nota = nota,
            comentario = comentario
        )
        dao.inserirVisita(visita)
        return visita
    }

    /** Apaga a visita e devolve-a, ou null se já não existia. */
    suspend fun apagarVisita(id: Int): Visita? {
        val visita = dao.obterVisita(id)
        dao.apagarVisita(id)
        return visita
    }

    fun visitas() = dao.visitas()

    suspend fun obterAvisos(): List<AvisoIpma> =
        api.obterAvisos().filter { aviso ->
            aviso.awarenessLevelID == "yellow" ||
                aviso.awarenessLevelID == "orange" ||
                aviso.awarenessLevelID == "red"
        }

    suspend fun atualizarPrevisao(praia: Praia) {
        praia.idLocalTempo?.let { id ->
            if (!recente(dao.atualizacaoTempo(id))) guardarTempo(id)
        }

        praia.idLocalMar?.let { id ->
            if (recente(dao.atualizacaoMar(id))) return
            (0..2).forEach { dia -> dao.guardarMar(paraCache(api.obterPrevisaoMar(dia))) }
        }
    }

    fun previsao(praia: Praia, perfil: PerfilUtilizador?) = run {
        val hoje = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val orientacao = orientacaoPraia(praia)

        combine(
            dao.obterTempo(praia.idLocalTempo ?: -1, hoje),
            dao.obterMar(praia.idLocalMar ?: -1, hoje)
        ) { tempo, mar ->
            tempo.map { dia ->
                val diaMar = mar.find { it.dia == dia.dia }
                val avaliacao = avaliar(
                    perfil = perfil,
                    praia = praia,
                    temperaturaMaxima = dia.temperaturaMaxima,
                    probabilidadeChuva = dia.probabilidadeChuva,
                    classeVento = dia.classeVento,
                    alturaMaximaMar = diaMar?.alturaMaximaMar,
                    temperaturaMaximaAgua = diaMar?.temperaturaMaximaAgua
                )
                DiaPrevisao(
                    dia = dia.dia,
                    temperaturaMaxima = dia.temperaturaMaxima,
                    probabilidadeChuva = dia.probabilidadeChuva,
                    classeVento = dia.classeVento,
                    direcaoVento = dia.direcaoVento,
                    relacaoVento = relacaoVento(dia.direcaoVento, orientacao),
                    alturaMaximaMar = diaMar?.alturaMaximaMar,
                    temperaturaMaximaAgua = diaMar?.temperaturaMaximaAgua,
                    nota = avaliacao?.nota,
                    penalizacoes = avaliacao?.penalizacoes ?: emptyList()
                )
            }
        }
    }

    private fun localMaisProximo(
        praia: Praia,
        locais: List<LocalIpma>
    ): LocalIpma? =
        locais.mapNotNull { local ->
            val latitude = numeroIpma(local.latitude) ?: return@mapNotNull null
            val longitude = numeroIpma(local.longitude) ?: return@mapNotNull null
            val distancia = FloatArray(1)
            Location.distanceBetween(
                praia.latitude,
                praia.longitude,
                latitude,
                longitude,
                distancia
            )
            local to distancia[0]
        }.minByOrNull { it.second }?.first
}
