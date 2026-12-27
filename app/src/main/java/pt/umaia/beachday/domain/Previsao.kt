package pt.umaia.beachday.domain

import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import pt.umaia.beachday.data.local.PerfilUtilizador
import pt.umaia.beachday.data.local.Praia
import pt.umaia.beachday.data.remote.AvisoIpma

const val NOME_PERFIL_PREDEFINIDO = "Apanhar sol"

enum class Condicao { TEMPERATURA, CHUVA, VENTO, MAR, AGUA }

// Pontos que um perfil pode tirar por cada condição que falha
const val PONTOS_MAXIMOS = 10

// Que praias entram num perfil
const val TIPO_PRAIA_TODAS = "todas"
const val TIPO_PRAIA_MAR = "mar"
const val TIPO_PRAIA_FLUVIAL = "fluvial"

const val ICONE_PREDEFINIDO = "ondas"

data class Penalizacao(
    val condicao: Condicao,
    val motivo: String,
    val pontos: Int
)

data class Avaliacao(
    val nota: Int,
    val penalizacoes: List<Penalizacao>
)

data class DiaPrevisao(
    val dia: String,
    val temperaturaMaxima: Double,
    val probabilidadeChuva: Double,
    val classeVento: Int,
    val direcaoVento: String?,
    val relacaoVento: String?,
    val alturaMaximaMar: Double?,
    val temperaturaMaximaAgua: Double?,
    val nota: Int?,
    val penalizacoes: List<Penalizacao>
)

/** Número enviado pelo IPMA, ou null se faltar. O IPMA usa -99 para "sem dados". */
fun numeroIpma(texto: String?): Double? = texto?.toDoubleOrNull()?.takeIf { it > -90 }

private val ACENTOS = Regex("\\p{Mn}+")

/** Texto sem acentos, maiúsculas nem espaços nas pontas, para a pesquisa. */
fun textoPesquisa(texto: String): String =
    Normalizer.normalize(texto.trim(), Normalizer.Form.NFD)
        .replace(ACENTOS, "")
        .lowercase(Locale.ROOT)

fun orientacaoPraia(praia: Praia): String? = when {
    praia.tipo == "fluvial" -> null
    praia.regiao == "Madeira" || praia.regiao == "Açores" -> null
    // Costa vicentina e cabo de São Vicente: fica no Algarve, mas está virada a oeste
    praia.regiao == "Algarve" &&
        (praia.longitude < -8.97 || praia.longitude < -8.79 && praia.latitude > 37.09) -> "W"
    praia.regiao == "Algarve" -> "S"
    else -> "W"
}

fun relacaoVento(direcao: String?, orientacao: String?): String? {
    if (direcao == null || orientacao == null) return null

    return when (orientacao) {
        "W" -> when (direcao.uppercase()) {
            "E", "NE", "SE" -> "terral"
            "W", "NW", "SW" -> "do mar"
            "N", "S" -> "lateral"
            else -> null
        }
        "S" -> when (direcao.uppercase()) {
            "N", "NE", "NW" -> "terral"
            "S", "SE", "SW" -> "do mar"
            "E", "W" -> "lateral"
            else -> null
        }
        else -> null
    }
}

fun calcularNota(
    perfil: PerfilUtilizador?,
    praia: Praia,
    temperaturaMaxima: Double,
    probabilidadeChuva: Double,
    classeVento: Int,
    alturaMaximaMar: Double?,
    temperaturaMaximaAgua: Double?
): Int? = avaliar(
    perfil, praia, temperaturaMaxima, probabilidadeChuva,
    classeVento, alturaMaximaMar, temperaturaMaximaAgua
)?.nota

/** O tipo de praia que o perfil obriga, ou null se aceita todas. */
fun tipoPraiaDoPerfil(perfil: PerfilUtilizador?): String? =
    perfil?.tipoPraia?.takeIf { it == TIPO_PRAIA_MAR || it == TIPO_PRAIA_FLUVIAL }

/** Se esta praia entra no perfil (só mar, só fluviais ou todas). */
fun perfilAceitaPraia(perfil: PerfilUtilizador?, praia: Praia): Boolean =
    when (tipoPraiaDoPerfil(perfil)) {
        TIPO_PRAIA_MAR -> praia.tipo != "fluvial"
        TIPO_PRAIA_FLUVIAL -> praia.tipo == "fluvial"
        else -> true
    }

fun avaliar(
    perfil: PerfilUtilizador?,
    praia: Praia,
    temperaturaMaxima: Double,
    probabilidadeChuva: Double,
    classeVento: Int,
    alturaMaximaMar: Double?,
    temperaturaMaximaAgua: Double?
): Avaliacao? {
    if (!perfilAceitaPraia(perfil, praia)) return null

    val lista = mutableListOf<Penalizacao>()

    if (perfil == null) {
        lista.penalizacoesSol(
            temperaturaMaxima, probabilidadeChuva, classeVento,
            alturaMaximaMar, temperaturaMaximaAgua
        )
    } else {
        lista.penalizacoesPersonalizadas(
            perfil, temperaturaMaxima, probabilidadeChuva, classeVento,
            alturaMaximaMar, temperaturaMaximaAgua
        )
    }

    val nota = (10 - lista.sumOf { it.pontos }).coerceIn(0, 10)
    return Avaliacao(nota, lista)
}

private fun MutableList<Penalizacao>.tirar(pontos: Int, condicao: Condicao, motivo: String) {
    if (pontos > 0) add(Penalizacao(condicao, motivo, pontos))
}

private fun decimal(valor: Double): String =
    String.format(Locale.forLanguageTag("pt-PT"), "%.1f", valor)

private fun inteiro(valor: Double): String =
    String.format(Locale.forLanguageTag("pt-PT"), "%.0f", valor)

private fun MutableList<Penalizacao>.penalizacoesSol(
    temperatura: Double,
    chuva: Double,
    vento: Int,
    mar: Double?,
    agua: Double?
) {
    tirar(
        when {
            temperatura >= 25 -> 0
            temperatura >= 18 -> 2
            else -> 4
        },
        Condicao.TEMPERATURA, "Temperatura de ${decimal(temperatura)} °C"
    )
    tirar(
        when {
            chuva <= 15 -> 0
            chuva <= 30 -> 1
            chuva <= 60 -> 3
            else -> 5
        },
        Condicao.CHUVA, "Chuva de ${inteiro(chuva)}%"
    )
    tirar(
        when {
            vento >= 4 -> 3
            vento == 3 -> 2
            else -> 0
        },
        Condicao.VENTO, "Vento ${descricaoVento(vento).lowercase()}"
    )
    if (mar != null) {
        tirar(
            when {
                mar > 2.5 -> 3
                mar >= 1.5 -> 2
                else -> 0
            },
            Condicao.MAR, "Mar de ${decimal(mar)} m"
        )
    }
    if (agua != null) {
        tirar(
            when {
                agua < 10 -> 3
                agua < 15 -> 2
                agua < 20 -> 1
                else -> 0
            },
            Condicao.AGUA, "Água a ${decimal(agua)} °C"
        )
    }
}

/**
 * Perfis do utilizador: cada condição que falha tira exatamente
 * os pontos que o utilizador escolheu para ela (0 a 10).
 */
private fun MutableList<Penalizacao>.penalizacoesPersonalizadas(
    limites: PerfilUtilizador,
    temperatura: Double,
    chuva: Double,
    vento: Int,
    mar: Double?,
    agua: Double?
) {
    fun falha(falhou: Boolean, pontos: Int, condicao: Condicao, motivo: String) {
        if (falhou) tirar(pontos, condicao, motivo)
    }

    falha(temperatura < limites.temperaturaMinima, limites.pontosTemperatura,
        Condicao.TEMPERATURA, "Temperatura de ${decimal(temperatura)} °C")
    falha(chuva > limites.chuvaMaxima, limites.pontosChuva,
        Condicao.CHUVA, "Chuva de ${inteiro(chuva)}%")
    falha(vento > limites.ventoMaximo, limites.pontosVento,
        Condicao.VENTO, "Vento ${descricaoVento(vento).lowercase()}")
    if (mar != null) {
        falha(mar > limites.marMaximo, limites.pontosMar,
            Condicao.MAR, "Ondas de ${decimal(mar)} m")
    }
    if (agua != null) {
        falha(agua < limites.aguaMinima, limites.pontosAgua,
            Condicao.AGUA, "Água a ${decimal(agua)} °C")
    }
}

fun descricaoVento(classe: Int): String = when (classe) {
    1 -> "Fraco"
    2 -> "Moderado"
    3 -> "Forte"
    4 -> "Muito forte"
    else -> "Sem dados"
}

data class PraiaRanking(
    val praia: Praia,
    val nota: Int?,
    val avisoGrave: Boolean = false,
    /** Falta a previsão do mar: a nota usa só o tempo e pode estar alta demais. */
    val semMar: Boolean = false
)

/**
 * Área de aviso do IPMA (distrito) de uma praia de mar, pela posição na costa.
 * O local do IPMA mais próximo pode ser de outro distrito, por isso não serve.
 * Devolve null se a posição não chega para saber (Açores e Porto Santo).
 */
fun areaAvisoCosta(praia: Praia): String? {
    val latitude = praia.latitude
    val longitude = praia.longitude

    if (praia.regiao == "Açores") return null
    if (praia.regiao == "Madeira") return when {
        latitude > 32.95 -> null
        latitude > 32.765 -> "MCN"
        else -> "MCS"
    }

    // Do outro lado do Tejo (Trafaria e Caparica, Barreiro, Alcochete) já é Setúbal
    val margemSul = (longitude > -9.27 && latitude < 38.69) ||
        (longitude > -9.08 && latitude < 38.80)

    return when {
        latitude > 41.613 -> "VCT"
        latitude > 41.463 -> "BRG"
        latitude > 41.017 -> "PTO"
        latitude > 40.51 -> "AVR"
        latitude > 40.03 -> "CBR"
        latitude > 39.295 -> "LRA"
        latitude > 38.67 && !margemSul -> "LSB"
        latitude > 37.805 -> "STB"
        latitude > 37.445 -> "BJA"
        else -> "FAR"
    }
}

/** Data e hora atuais no formato dos avisos do IPMA. */
fun agoraIpma(): String =
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }
        .format(Date())

/** Se o aviso vale nesse dia e ainda não terminou. */
fun avisoAtivoEm(aviso: AvisoIpma, dia: String, agora: String = agoraIpma()): Boolean {
    val inicio = aviso.startTime?.take(10) ?: dia
    val fim = aviso.endTime ?: return inicio <= dia
    // Um aviso que acaba à meia-noite já não conta para o dia que começa
    return inicio <= dia && fim > "${dia}T00:00:00" && fim > agora
}

/** Se o aviso é da zona desta praia. Os de agitação marítima não contam nas fluviais. */
fun avisoServe(aviso: AvisoIpma, praia: Praia): Boolean =
    praia.idAreaAviso != null && aviso.idAreaAviso == praia.idAreaAviso &&
        !(praia.tipo == "fluvial" && aviso.awarenessTypeName == "Agitação Marítima")

fun marcarAvisos(
    lista: List<PraiaRanking>,
    avisos: List<AvisoIpma>,
    dia: String,
    agora: String = agoraIpma()
): List<PraiaRanking> {
    val graves = avisos
        .filter { it.awarenessLevelID == "orange" || it.awarenessLevelID == "red" }
        .filter { avisoAtivoEm(it, dia, agora) }

    return lista.map { item ->
        item.copy(avisoGrave = graves.any { avisoServe(it, item.praia) })
    }.sortedBy { it.avisoGrave }
}

data class VisitaComPraia(
    val id: Int,
    val data: Long,
    val nota: Int,
    val comentario: String?,
    val nomePraia: String
)
