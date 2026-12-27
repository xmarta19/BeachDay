package pt.umaia.beachday

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.umaia.beachday.data.conta.Alteracao
import pt.umaia.beachday.data.conta.CopiaNuvem
import pt.umaia.beachday.data.conta.alteracaoAtual
import pt.umaia.beachday.data.conta.alteracaoFavorita
import pt.umaia.beachday.data.conta.criarCopia
import pt.umaia.beachday.data.conta.juntar
import pt.umaia.beachday.data.conta.lerCopia
import pt.umaia.beachday.data.conta.paraDocumento
import pt.umaia.beachday.data.conta.perfilGuardado
import pt.umaia.beachday.data.conta.perfisComIdLocal
import pt.umaia.beachday.data.conta.visitaApagada
import pt.umaia.beachday.data.conta.visitaGuardada
import pt.umaia.beachday.data.local.PerfilUtilizador
import pt.umaia.beachday.data.local.Visita

class CopiaNuvemTest {
    /** Imita o Firestore: cada alteração só mexe no seu item. */
    private class Nuvem(copia: CopiaNuvem = CopiaNuvem()) {
        private var documento = copia.paraDocumento()

        fun receber(alteracao: Alteracao) {
            val itens = documento[alteracao.campo] as Map<*, *>
            val novos = if (alteracao.valor == null) itens - alteracao.chave
            else itens + (alteracao.chave to alteracao.valor)
            documento = documento + (alteracao.campo to novos)
        }

        fun ler() = lerCopia(documento)
    }

    private val visita = Visita(idPraia = 3, data = 1000, nota = 5, comentario = "Boa")
    private val surf = PerfilUtilizador(id = 7, nome = "Surf", marMaximo = 3.0, idNuvem = "a")

    @Test
    fun telemovelDesatualizadoNaoApagaOQueOOutroGuardou() {
        val nuvem = Nuvem(CopiaNuvem(favoritas = setOf(1, 2)))
        (3..5).forEach { nuvem.receber(alteracaoFavorita(it, true)) } // telemóvel B
        nuvem.receber(alteracaoFavorita(6, true)) // telemóvel A, que ainda só via 1 e 2
        assertEquals((1..6).toSet(), nuvem.ler().favoritas)
    }

    @Test
    fun oQueFoiApagadoNaoVoltaQuandoOOutroAltera() {
        val nuvem = Nuvem(criarCopia(listOf(1), listOf(visita), emptyList()))
        nuvem.receber(visitaApagada(visita)) // telemóvel A
        nuvem.receber(alteracaoFavorita(2, true)) // telemóvel B, que ainda tem a visita
        assertTrue(nuvem.ler().visitas.isEmpty())
        assertEquals(setOf(1, 2), nuvem.ler().favoritas)
    }

    @Test
    fun perfilEditadoMudaNosOutrosEMantemOIdLocal() {
        val nuvem = Nuvem(criarCopia(emptyList(), emptyList(), listOf(surf)))
        nuvem.receber(perfilGuardado(surf.copy(nome = "Ondas grandes", pontosVento = 9)))
        val noOutro = perfisComIdLocal(listOf(surf.copy(id = 42)), nuvem.ler().perfis.values).single()
        assertEquals(surf.copy(id = 42, nome = "Ondas grandes", pontosVento = 9), noOutro)
    }

    @Test
    fun oQueMudouComASessaoExpiradaChegaANuvem() {
        val nuvem = Nuvem(criarCopia(listOf(1, 2), listOf(visita), listOf(surf)))
        nuvem.receber(alteracaoFavorita(9, true)) // outro telemóvel, entretanto

        // Neste telemóvel: tirou a favorita 1, apagou a visita e editou o perfil
        val editado = surf.copy(pontosVento = 9)
        val local = criarCopia(listOf(2), emptyList(), listOf(editado))
        listOf(alteracaoFavorita(1, false), visitaApagada(visita), perfilGuardado(editado))
            .forEach { nuvem.receber(alteracaoAtual(local, it.campo, it.chave)) }

        val depois = nuvem.ler()
        assertEquals(setOf(2, 9), depois.favoritas)
        assertTrue(depois.visitas.isEmpty())
        assertEquals(9, depois.perfis.values.single().pontosVento)
    }

    @Test
    fun visitaVaiEVoltaIgual() {
        val nuvem = Nuvem()
        nuvem.receber(visitaGuardada(visita))
        assertEquals(visita, nuvem.ler().visitas.values.single())
    }

    @Test
    fun primeiraSincronizacaoJuntaOsDoisLados() {
        val local = criarCopia(listOf(1), listOf(visita), listOf(surf.copy(idNuvem = "local")))
        val nuvem = criarCopia(listOf(2), emptyList(), listOf(surf.copy(id = 0, marMaximo = 2.0)))
        val junta = juntar(local, nuvem)
        assertEquals(setOf(1, 2), junta.favoritas)
        assertEquals(1, junta.visitas.size)
        // Mesmo nome: fica só o perfil da nuvem
        assertEquals(2.0, junta.perfis.values.single().marMaximo, 0.0)
        assertEquals(7, perfisComIdLocal(local.perfis.values.toList(), junta.perfis.values).single().id)
    }

    // O Firestore devolve os números inteiros como Long
    private val antigo = mapOf(
        "favoritas" to listOf(1L, 2L),
        "visitas" to listOf(mapOf("idPraia" to 3L, "data" to 1000L, "nota" to 5L, "comentario" to "Boa")),
        "perfis" to listOf(
            mapOf("nome" to "Surf", "marMinimo" to 1.0),
            mapOf("nome" to "Família")
        )
    )

    @Test
    fun leOFormatoAntigo() {
        val copia = lerCopia(antigo)
        assertEquals(setOf(1, 2), copia.favoritas)
        assertEquals(visita, copia.visitas.values.single())
        assertEquals(mapOf("Surf" to "mar", "Família" to "todas"),
            copia.perfis.values.associate { it.nome to it.tipoPraia })
        // Os ids têm de ser iguais em todos os telemóveis
        assertEquals(copia.perfis.keys, lerCopia(antigo).perfis.keys)
    }

    @Test
    fun depoisDeConvertidaIgnoraAsListasAntigas() {
        val documento = antigo + CopiaNuvem(favoritas = setOf(9)).paraDocumento()
        assertEquals(CopiaNuvem(favoritas = setOf(9)), lerCopia(documento))
    }

    @Test
    fun documentoVazioOuEstragadoNaoFalha() {
        assertEquals(CopiaNuvem(), lerCopia(emptyMap()))
        assertEquals(CopiaNuvem(), lerCopia(mapOf("favoritas" to "x", "visitas" to listOf(1), "perfis" to null)))
    }
}
