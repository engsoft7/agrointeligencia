package com.agrointeligencia.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * O preço padrão da saca (precoDeReferencia): a CONAB semanal da região mais
 * perto, a média do mês no estado e, sem nenhum, nulo (quem chama fica com o
 * levantamento de custos).
 */
class PrecoDeReferenciaTest {

    // Como a API respondia por Rondônia em 17/12/2026: as duas
    // regiões da CONAB na semana de 30/11 a 04/12 e a média de
    // novembro. O levantamento de custos (o padrão até a 2.11.1) era R$ 103,90.
    private val hoje = LocalDate.of(2026, 12, 17)
    private val sedesRO = mapOf(
        "Cerejeiras" to LugarTempo("Cerejeiras", -13.187, -60.8168, "1100056"),
        "Cujubim" to LugarTempo("Cujubim", -9.36065, -62.5846, "1100940"),
        "Chupinguaia" to LugarTempo("Chupinguaia", -12.5611, -60.8877, "1100924"),
    )
    private val semanalRO = listOf(
        PrecoConabRegional("RO", "110002", "Ariquemes", "2026-11-30", "2026-12-04", 130.8,
                           latitude = -9.90571, longitude = -63.0325),
        PrecoConabRegional("RO", "110006", "Vilhena", "2026-11-30", "2026-12-04", 121.2,
                           latitude = -12.7502, longitude = -60.1488),
    )
    private val mensalRO = PrecoConabMensal("RO", "2026-11", 124.8)

    @Test
    fun vaiARegiaoDaConabMaisPerto() {
        val cerejeiras = precoDeReferencia("Cerejeiras", semanalRO, mensalRO, hoje, sedesRO)
        assertEquals(PrecoDeReferencia(121.2, OrigemDoPreco.CONAB_SEMANAL, "Vilhena", "2026-12-04"), cerejeiras)
        val cujubim = precoDeReferencia("Cujubim", semanalRO, mensalRO, hoje, sedesRO)
        assertEquals("Ariquemes", cujubim?.lugar)
        assertEquals(130.8, cujubim!!.valor, 0.0)
    }

    @Test
    fun semanaVelhaVaiAMediaDoMes() {
        // Em 26/12, a semana que terminou em 04/12 tem 22 dias.
        val p = precoDeReferencia("Cerejeiras", semanalRO, mensalRO, LocalDate.of(2026, 12, 26), sedesRO)
        assertEquals(PrecoDeReferencia(124.8, OrigemDoPreco.CONAB_MENSAL, "RO", "2026-11"), p)
        // Com 21 dias, ainda vale.
        assertEquals(OrigemDoPreco.CONAB_SEMANAL,
                     precoDeReferencia("Cerejeiras", semanalRO, mensalRO, LocalDate.of(2026, 12, 25), sedesRO)?.origem)
    }

    @Test
    fun semMunicipioNaoHaRegiaoMaisPerto() {
        assertEquals(OrigemDoPreco.CONAB_MENSAL, precoDeReferencia(null, semanalRO, mensalRO, hoje, sedesRO)?.origem)
        assertEquals(OrigemDoPreco.CONAB_MENSAL,
                     precoDeReferencia("Município fora da lista", semanalRO, mensalRO, hoje, sedesRO)?.origem)
    }

    @Test
    fun tudoVelhoNenhum() {
        // Nada em dia: a tela fica com o levantamento de custos, como antes.
        assertNull(precoDeReferencia("Cerejeiras", semanalRO, PrecoConabMensal("RO", "2026-09", 120.0),
                                     LocalDate.of(2027, 1, 10), sedesRO))
        assertNull(precoDeReferencia("Cerejeiras", emptyList(), null, hoje, sedesRO))
    }

    @Test
    fun mediaDoMesAteDoisMesesAntes() {
        assertTrue(conabMensalEmDia(PrecoConabMensal("RO", "2026-10", 1.0), hoje))
        assertTrue(conabMensalEmDia(PrecoConabMensal("RO", "2026-12", 1.0), hoje))
        assertFalse(conabMensalEmDia(PrecoConabMensal("RO", "2026-09", 1.0), hoje))
        // Mês no futuro ou ilegível não vale.
        assertFalse(conabMensalEmDia(PrecoConabMensal("RO", "2027-01", 1.0), hoje))
        assertFalse(conabMensalEmDia(PrecoConabMensal("RO", "nov/2026", 1.0), hoje))
    }

    @Test
    fun comAApiAntigaASedeSaiPeloNome() {
        // Sem latitude e longitude (API anterior à do app 2.11.2), a região se
        // acha pela sede de mesmo nome, sem caixa nem acento.
        val semCoordenadas = semanalRO.map { it.copy(latitude = null, longitude = null) }
        val sedes = sedesRO + mapOf(
            "Ariquemes" to LugarTempo("Ariquemes", -9.90571, -63.0325, "1100023"),
            "Vilhena" to LugarTempo("Vilhena", -12.7502, -60.1488, "1100304"),
        )
        assertEquals("Vilhena", conabSemanalParaUsar("Cerejeiras", semCoordenadas, hoje, sedes)?.regiao_imediata)
        val maiuscula = listOf(semCoordenadas[0].copy(regiao_imediata = "ARIQUEMES"))
        assertEquals("ARIQUEMES", conabSemanalParaUsar("Cujubim", maiuscula, hoje, sedes)?.regiao_imediata)
        // Sem sede achada, a região não entra: não há como dizer que é a mais perto.
        assertNull(conabSemanalParaUsar("Cerejeiras", semCoordenadas, hoje, sedesRO))
    }

    @Test
    fun noParaValeARegiaoDoProprioMunicipio() {
        // Paragominas dá nome à região: o preço dela é o padrão do município.
        val semanal = listOf(PrecoConabRegional("PA", "150007", "Paragominas", "2026-12-07", "2026-12-11", 160.2,
                                                latitude = -3.00212, longitude = -47.3527))
        val p = precoDeReferencia("Paragominas", semanal, PrecoConabMensal("PA", "2026-11", 135.0), hoje)
        assertEquals(PrecoDeReferencia(160.2, OrigemDoPreco.CONAB_SEMANAL, "Paragominas", "2026-12-11"), p)
    }

    @Test
    fun idadeEData() {
        assertEquals(1L, idadeEmDias("2026-11-05", LocalDate.of(2026, 11, 6)))
        assertNull(idadeEmDias("05/11/26", LocalDate.of(2026, 11, 6)))
        assertEquals("05/11", dataCurta("2026-11-05"))
    }

    @Test
    fun paginaDaAgrolinkEmCadaEstado() {
        assertEquals("https://www.agrolink.com.br/cotacoes/historico/mt/soja-em-grao-sc-60kg", paginaAgrolink("MT"))
    }

    @Test
    fun nomeDoMesNoIdiomaDoApp() {
        assertEquals("novembro", nomeDoMes("2026-11"))
        assertEquals("nov/2026", nomeDoMes("nov/2026"))
    }
}
