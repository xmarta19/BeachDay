package pt.umaia.beachday

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.umaia.beachday.data.local.PerfilUtilizador
import pt.umaia.beachday.data.local.Praia
import pt.umaia.beachday.data.remote.AvisoIpma
import pt.umaia.beachday.domain.Posicao
import pt.umaia.beachday.domain.PraiaRanking
import pt.umaia.beachday.domain.areaAvisoCosta
import pt.umaia.beachday.domain.calcularNota
import pt.umaia.beachday.domain.avisoAtivoEm
import pt.umaia.beachday.domain.distanciaKm
import pt.umaia.beachday.domain.marcarAvisos
import pt.umaia.beachday.domain.numeroIpma
import pt.umaia.beachday.domain.ordenarPorDistancia
import pt.umaia.beachday.domain.orientacaoPraia
import pt.umaia.beachday.domain.relacaoVento
import pt.umaia.beachday.domain.textoPesquisa

class PrevisaoTest {
    private fun praia(
        tipo: String = "costeira", regiao: String = "Norte", area: String? = "PTO", id: Int = 1
    ) = Praia(id, "Praia $id", 41.0, -8.6, regiao, tipo, idAreaAviso = area)

    private fun nota(
        perfil: PerfilUtilizador? = null, praia: Praia = praia(),
        temperatura: Double = 25.0, chuva: Double = 0.0, vento: Int = 1,
        mar: Double? = 1.0, agua: Double? = 20.0
    ) = calcularNota(perfil, praia, temperatura, chuva, vento, mar, agua)

    // ---------- Nota do perfil "Apanhar sol" ----------

    @Test
    fun diaPerfeitoTemDez() = assertEquals(10, nota())

    @Test
    fun limitesDaTemperatura() {
        assertEquals(8, nota(temperatura = 24.9))
        assertEquals(8, nota(temperatura = 18.0))
        assertEquals(6, nota(temperatura = 17.9))
    }

    @Test
    fun limitesDaChuva() {
        assertEquals(10, nota(chuva = 15.0))
        assertEquals(9, nota(chuva = 30.0))
        assertEquals(7, nota(chuva = 60.0))
        assertEquals(5, nota(chuva = 60.1))
    }

    @Test
    fun limitesDoVento() {
        assertEquals(10, nota(vento = 2))
        assertEquals(8, nota(vento = 3))
        assertEquals(7, nota(vento = 4))
    }

    @Test
    fun limitesDoMarEDaAgua() {
        assertEquals(8, nota(mar = 1.5))
        assertEquals(8, nota(mar = 2.5))
        assertEquals(7, nota(mar = 2.6))
        assertEquals(9, nota(agua = 19.9))
        assertEquals(8, nota(agua = 14.9))
        assertEquals(7, nota(agua = 9.9))
    }

    @Test
    fun semDadosDoMarNaoPerdePontos() = assertEquals(10, nota(mar = null, agua = null))

    @Test
    fun notaNuncaDesceDeZero() =
        assertEquals(0, nota(temperatura = 5.0, chuva = 100.0, vento = 4, mar = 5.0, agua = 5.0))

    // ---------- Perfis do utilizador ----------

    @Test
    fun perfilTiraExatamenteOsPontosEscolhidos() {
        val perfil = PerfilUtilizador(nome = "Teste", pontosVento = 7, ventoMaximo = 2)
        assertEquals(10, nota(perfil, vento = 2))
        assertEquals(3, nota(perfil, vento = 3))
    }

    @Test
    fun perfilSoDeMarNaoAvaliaPraiasFluviais() {
        val perfil = PerfilUtilizador(nome = "Mar", tipoPraia = "mar")
        assertNull(nota(perfil, praia(tipo = "fluvial")))
        assertEquals(10, nota(perfil, praia(tipo = "estuario")))
    }

    // ---------- Vento ----------

    @Test
    fun ventoDependeDaOrientacao() {
        assertEquals("terral", relacaoVento("E", "W"))
        assertEquals("do mar", relacaoVento("NW", "W"))
        assertEquals("lateral", relacaoVento("N", "W"))
        assertEquals("terral", relacaoVento("N", "S"))
        assertNull(relacaoVento(null, "W"))
        assertNull(relacaoVento("N", null))
    }

    @Test
    fun orientacaoDependeDaRegiao() {
        assertEquals("S", orientacaoPraia(praia(regiao = "Algarve").copy(latitude = 37.08, longitude = -8.2)))
        assertEquals("W", orientacaoPraia(praia(regiao = "Norte")))
        // Arrifana: no Algarve, mas virada a oeste
        assertEquals("W", orientacaoPraia(praia(regiao = "Algarve").copy(latitude = 37.29, longitude = -8.866)))
        assertNull(orientacaoPraia(praia(regiao = "Madeira")))
        assertNull(orientacaoPraia(praia(tipo = "fluvial")))
    }

    // ---------- Avisos ----------

    private fun aviso(nivel: String, area: String = "PTO") = AvisoIpma(
        null, "Agitação Marítima", area, "2026-07-10T06:00:00", "2026-07-11T18:00:00", nivel
    )

    private fun marcada(aviso: AvisoIpma, dia: String) =
        marcarAvisos(listOf(PraiaRanking(praia(), 10)), listOf(aviso), dia, ANTES).single().avisoGrave

    @Test
    fun soAvisosLaranjaEVermelhoMarcamAPraia() {
        assertTrue(marcada(aviso("orange"), "2026-07-10"))
        assertTrue(marcada(aviso("red"), "2026-07-10"))
        assertFalse(marcada(aviso("yellow"), "2026-07-10"))
    }

    @Test
    fun avisoSoContaNaSuaAreaENosSeusDias() {
        assertTrue(marcada(aviso("red"), "2026-07-11"))
        assertFalse(marcada(aviso("red"), "2026-07-09"))
        assertFalse(marcada(aviso("red"), "2026-07-12"))
        assertFalse(marcada(aviso("red", area = "FAR"), "2026-07-10"))
    }

    @Test
    fun praiasComAvisoGraveVaoParaOFim() {
        val lista = listOf(
            PraiaRanking(praia(id = 1, area = "PTO"), 10),
            PraiaRanking(praia(id = 2, area = "FAR"), 5)
        )
        val ordem = marcarAvisos(lista, listOf(aviso("red")), "2026-07-10", ANTES).map { it.praia.id }
        assertEquals(listOf(2, 1), ordem)
    }

    @Test
    fun agitacaoMaritimaNaoContaNasFluviais() {
        val fluvial = listOf(PraiaRanking(praia(tipo = "fluvial"), 10))
        fun grave(aviso: AvisoIpma) =
            marcarAvisos(fluvial, listOf(aviso), "2026-07-10", ANTES).single().avisoGrave
        assertFalse(grave(aviso("red")))
        assertTrue(grave(aviso("red").copy(awarenessTypeName = "Trovoada")))
    }

    @Test
    fun avisoTerminadoDeixaDeContar() {
        val aviso = aviso("red") // de 10 às 06:00 até 11 às 18:00
        assertTrue(avisoAtivoEm(aviso, "2026-07-11", "2026-07-11T17:59:00"))
        assertFalse(avisoAtivoEm(aviso, "2026-07-11", "2026-07-11T18:01:00"))
    }

    @Test
    fun avisoQueAcabaAMeiaNoiteNaoContaNoDiaSeguinte() {
        val aviso = aviso("red").copy(endTime = "2026-07-11T00:00:00")
        assertTrue(avisoAtivoEm(aviso, "2026-07-10", ANTES))
        assertFalse(avisoAtivoEm(aviso, "2026-07-11", ANTES))
    }

    private fun area(latitude: Double, longitude: Double, regiao: String = "Centro") =
        areaAvisoCosta(praia(regiao = regiao).copy(latitude = latitude, longitude = longitude))

    @Test
    fun areaDeAvisoESempreADoDistritoDaPraia() {
        assertEquals("VCT", area(41.6299, -8.8203)) // Castelo do Neiva
        assertEquals("BRG", area(41.5184, -8.7878)) // Ofir
        assertEquals("PTO", area(41.0247, -8.6453)) // Brito
        assertEquals("AVR", area(41.0158, -8.6462)) // Espinho
        assertEquals("CBR", area(40.4510, -8.8056)) // Mira
        assertEquals("LRA", area(39.3655, -9.3559)) // Baleal
        assertEquals("LSB", area(38.6792, -9.3361)) // Carcavelos
        assertEquals("LSB", area(38.6957, -9.2310)) // Algés
        assertEquals("STB", area(38.6738, -9.2331)) // Trafaria
        assertEquals("STB", area(38.7489, -8.9714)) // Moinhos, em Alcochete
        assertEquals("BJA", area(37.5009, -8.7926)) // Carvalhal
        assertEquals("FAR", area(37.4421, -8.7978)) // Odeceixe
    }

    @Test
    fun areaDeAvisoNasIlhas() {
        assertEquals("MCN", area(32.8219, -17.1030, "Madeira")) // Seixal
        assertEquals("MCS", area(32.7187, -17.1743, "Madeira")) // Calheta
        assertNull(area(33.06, -16.33, "Madeira")) // Porto Santo
        assertNull(area(37.74, -25.66, "Açores"))
    }

    // ---------- Distância ----------

    @Test
    fun distanciaEntreDoisPontos() {
        val porto = Posicao(41.1496, -8.6109)
        val lisboa = Posicao(38.7223, -9.1393)
        assertEquals(274.0, distanciaKm(porto, lisboa), 2.0)
        assertEquals(distanciaKm(porto, lisboa), distanciaKm(lisboa, porto), 0.001)
        assertEquals(0.0, distanciaKm(porto, porto), 0.0)
    }

    @Test
    fun ordenarPorDistanciaPoeAsMaisProximasPrimeiro() {
        val longe = PraiaRanking(praia(id = 1).copy(latitude = 37.0), nota = 10)
        val perto = PraiaRanking(praia(id = 2).copy(latitude = 41.1), nota = 3, avisoGrave = true)
        val semNota = PraiaRanking(praia(id = 3).copy(latitude = 40.0), nota = null)

        val lista = ordenarPorDistancia(listOf(longe, perto, semNota), Posicao(41.15, -8.6))

        assertEquals(listOf(2, 3, 1), lista.map { it.praia.id })
        // Só muda a ordem: a nota e o aviso continuam iguais
        assertEquals(listOf(3, null, 10), lista.map { it.nota })
        assertTrue(lista.first().avisoGrave)
        assertEquals(5.6, lista.first().distanciaKm!!, 0.1)
    }

    // ---------- Dados do IPMA e pesquisa ----------

    @Test
    fun valoresEmFaltaDoIpmaNaoSaoNumeros() {
        assertEquals(12.5, numeroIpma("12.5")!!, 0.0)
        assertEquals(-3.0, numeroIpma("-3.0")!!, 0.0)
        assertNull(numeroIpma("-99.0"))
        assertNull(numeroIpma(null))
        assertNull(numeroIpma(""))
    }

    @Test
    fun pesquisaIgnoraAcentosMaiusculasEEspacos() {
        assertTrue(textoPesquisa("agua ") in textoPesquisa("Praia dos Olhos de Água"))
        assertTrue(textoPesquisa("SÃO") in textoPesquisa("Praia de São Julião"))
        assertFalse(textoPesquisa("%") in textoPesquisa("Praia de Mira"))
    }

    private companion object {
        // Antes de todos os avisos dos testes
        const val ANTES = "2026-07-01T00:00:00"
    }
}
