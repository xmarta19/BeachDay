package pt.umaia.beachday.data.conta

import java.util.UUID
import pt.umaia.beachday.data.local.PerfilUtilizador
import pt.umaia.beachday.data.local.Visita
import pt.umaia.beachday.domain.ICONE_PREDEFINIDO
import pt.umaia.beachday.domain.TIPO_PRAIA_MAR
import pt.umaia.beachday.domain.TIPO_PRAIA_TODAS

// Regras da cópia na nuvem, sem Firebase nem Room, para se poderem testar.

/** Versão 1: listas inteiras. Versão 2: um campo por cada item. */
const val VERSAO_COPIA = 2

private const val CAMPO_FAVORITAS = "favoritasPorId"
private const val CAMPO_VISITAS = "visitasPorId"
private const val CAMPO_PERFIS = "perfisPorId"

data class CopiaNuvem(
    val favoritas: Set<Int> = emptySet(),
    val visitas: Map<String, Visita> = emptyMap(),
    val perfis: Map<String, PerfilUtilizador> = emptyMap()
)

/** Uma alteração a um só item da cópia. Com [valor] null, o item é apagado. */
data class Alteracao(val campo: String, val chave: String, val valor: Any?)

fun chaveVisita(visita: Visita): String = "${visita.idPraia}_${visita.data}"

fun novoIdNuvem(): String = UUID.randomUUID().toString()

fun alteracaoFavorita(id: Int, favorita: Boolean) =
    Alteracao(CAMPO_FAVORITAS, id.toString(), if (favorita) true else null)

fun visitaGuardada(visita: Visita) =
    Alteracao(CAMPO_VISITAS, chaveVisita(visita), visita.paraMapa())

fun visitaApagada(visita: Visita) =
    Alteracao(CAMPO_VISITAS, chaveVisita(visita), null)

fun perfilGuardado(perfil: PerfilUtilizador) =
    Alteracao(CAMPO_PERFIS, perfil.idNuvem, perfil.paraMapa())

fun perfilApagado(perfil: PerfilUtilizador) =
    Alteracao(CAMPO_PERFIS, perfil.idNuvem, null)

fun criarCopia(
    favoritas: List<Int>,
    visitas: List<Visita>,
    perfis: List<PerfilUtilizador>
) = CopiaNuvem(
    favoritas = favoritas.toSet(),
    visitas = visitas.associateBy { chaveVisita(it) },
    perfis = perfis.associateBy { it.idNuvem }
)

fun versaoDaCopia(dados: Map<String, Any?>?): Int =
    (dados?.get("versao") as? Number)?.toInt() ?: 1

/** Lê o documento da nuvem. As listas da versão 1 só contam se ainda não foi convertido. */
fun lerCopia(dados: Map<String, Any?>): CopiaNuvem {
    val nova = CopiaNuvem(
        favoritas = mapa(dados[CAMPO_FAVORITAS]).keys
            .mapNotNull { it.toString().toIntOrNull() }.toSet(),
        visitas = mapa(dados[CAMPO_VISITAS]).values
            .mapNotNull { lerVisita(it) }.associateBy { chaveVisita(it) },
        perfis = mapa(dados[CAMPO_PERFIS])
            .mapNotNull { (id, valor) -> lerPerfil(id.toString(), valor) }.associateBy { it.idNuvem }
    )
    return if (versaoDaCopia(dados) >= VERSAO_COPIA) nova else juntar(lerListasAntigas(dados), nova)
}

private fun lerListasAntigas(dados: Map<String, Any?>): CopiaNuvem {
    val repetidos = mutableMapOf<String, Int>()
    return criarCopia(
        favoritas = lista(dados["favoritas"]).mapNotNull { (it as? Number)?.toInt() },
        visitas = lista(dados["visitas"]).mapNotNull { lerVisita(it) },
        perfis = lista(dados["perfis"]).mapNotNull { valor ->
            // Os perfis antigos não tinham id: nasce do nome, para ser igual em todos os telemóveis
            val nome = mapa(valor)["nome"] as? String ?: return@mapNotNull null
            val vez = repetidos.merge(nome, 1, Int::plus)
            lerPerfil(UUID.nameUUIDFromBytes("$nome#$vez".toByteArray()).toString(), valor)
        }
    )
}

/**
 * Junta os dados do telemóvel com os da nuvem (só na primeira sincronização de cada conta).
 * Se houver um perfil com o mesmo nome nos dois lados, fica o da nuvem.
 */
fun juntar(local: CopiaNuvem, nuvem: CopiaNuvem): CopiaNuvem {
    val nomesNuvem = nuvem.perfis.values.map { it.nome }.toSet()
    return CopiaNuvem(
        favoritas = local.favoritas + nuvem.favoritas,
        visitas = local.visitas + nuvem.visitas,
        perfis = local.perfis.filterValues { it.nome !in nomesNuvem } + nuvem.perfis
    )
}

/** Como está agora um item da cópia, para o enviar: se já não existir, é para apagar. */
fun alteracaoAtual(copia: CopiaNuvem, campo: String, chave: String): Alteracao =
    Alteracao(campo, chave, mapa(copia.paraDocumento()[campo])[chave])

/** O documento completo, na versão atual. */
fun CopiaNuvem.paraDocumento(): Map<String, Any?> = mapOf(
    "versao" to VERSAO_COPIA,
    CAMPO_FAVORITAS to favoritas.associate { it.toString() to true },
    CAMPO_VISITAS to visitas.mapValues { it.value.paraMapa() },
    CAMPO_PERFIS to perfis.mapValues { it.value.paraMapa() }
)

/**
 * Perfis a guardar no telemóvel para ficar igual à nuvem.
 * Mantém o id local dos que já existem, para o perfil escolhido não mudar.
 */
fun perfisComIdLocal(
    locais: List<PerfilUtilizador>,
    nuvem: Collection<PerfilUtilizador>
): List<PerfilUtilizador> {
    val porId = locais.associateBy { it.idNuvem }
    val idsNuvem = nuvem.map { it.idNuvem }.toSet()
    val livres = locais.filter { it.idNuvem !in idsNuvem }.toMutableList()

    return nuvem.map { perfil ->
        val local = porId[perfil.idNuvem]
            ?: livres.find { it.nome == perfil.nome }?.also { livres.remove(it) }
        perfil.copy(id = local?.id ?: 0)
    }
}

private fun mapa(valor: Any?): Map<*, *> = valor as? Map<*, *> ?: emptyMap<Any, Any>()

private fun lista(valor: Any?): List<*> = valor as? List<*> ?: emptyList<Any>()

private fun Visita.paraMapa(): Map<String, Any?> = mapOf(
    "idPraia" to idPraia,
    "data" to data,
    "nota" to nota,
    "comentario" to comentario
)

private fun lerVisita(valor: Any?): Visita? {
    val mapa = mapa(valor)
    return Visita(
        idPraia = (mapa["idPraia"] as? Number)?.toInt() ?: return null,
        data = (mapa["data"] as? Number)?.toLong() ?: return null,
        nota = (mapa["nota"] as? Number)?.toInt() ?: 3,
        comentario = mapa["comentario"] as? String
    )
}

private fun PerfilUtilizador.paraMapa(): Map<String, Any?> = mapOf(
    "nome" to nome,
    "temperaturaMinima" to temperaturaMinima,
    "chuvaMaxima" to chuvaMaxima,
    "ventoMaximo" to ventoMaximo,
    "marMaximo" to marMaximo,
    "aguaMinima" to aguaMinima,
    "pontosTemperatura" to pontosTemperatura,
    "pontosChuva" to pontosChuva,
    "pontosVento" to pontosVento,
    "pontosMar" to pontosMar,
    "pontosAgua" to pontosAgua,
    "tipoPraia" to tipoPraia,
    "icone" to icone
)

private fun lerPerfil(idNuvem: String, valor: Any?): PerfilUtilizador? {
    val mapa = mapa(valor)
    val nome = mapa["nome"] as? String ?: return null
    val base = PerfilUtilizador(nome = nome)

    fun decimal(campo: String, predefinido: Double) =
        (mapa[campo] as? Number)?.toDouble() ?: predefinido
    fun inteiro(campo: String, predefinido: Int) =
        (mapa[campo] as? Number)?.toInt() ?: predefinido

    return PerfilUtilizador(
        nome = nome,
        temperaturaMinima = decimal("temperaturaMinima", base.temperaturaMinima),
        chuvaMaxima = decimal("chuvaMaxima", base.chuvaMaxima),
        ventoMaximo = inteiro("ventoMaximo", base.ventoMaximo),
        marMaximo = decimal("marMaximo", base.marMaximo),
        aguaMinima = decimal("aguaMinima", base.aguaMinima),
        pontosTemperatura = inteiro("pontosTemperatura", base.pontosTemperatura),
        pontosChuva = inteiro("pontosChuva", base.pontosChuva),
        pontosVento = inteiro("pontosVento", base.pontosVento),
        pontosMar = inteiro("pontosMar", base.pontosMar),
        pontosAgua = inteiro("pontosAgua", base.pontosAgua),
        // Cópias antigas: um perfil que pedia ondas passa a ser "só mar"
        tipoPraia = mapa["tipoPraia"] as? String
            ?: if (mapa["marMinimo"] != null) TIPO_PRAIA_MAR else TIPO_PRAIA_TODAS,
        icone = mapa["icone"] as? String ?: ICONE_PREDEFINIDO,
        idNuvem = idNuvem
    )
}
