package com.agrointeligencia.app

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Respostas e caches estranhos não chegam às telas. */
class RespostasTest {

    private val gson = Gson()

    @Test
    fun previsaoSemHistoricoEDescartada() {
        // Cache cortado ou de outra versão: o Gson deixa nulo um campo não nulo.
        assertNull(gson.fromJson("{}", PrevisaoResponse::class.java).valida())
        assertNull(gson.fromJson("""{"municipio":"Marabá"}""", PrevisaoResponse::class.java).valida())
    }

    @Test
    fun previsaoCompletaPassa() {
        val json = """{"municipio":"Marabá","historico":[{"ano":2025,"rendimento_predito":3200.0,
            "rendimento_real":3000.0,"margem_erro":300.0}]}"""
        assertNotNull(gson.fromJson(json, PrevisaoResponse::class.java).valida())
    }

    @Test
    fun mercadoGuardadoPelaVersaoAnteriorNaoQuebra() {
        // O que a 2.11.2 guardou, com praças e Chicago: esta versão ignora os dois.
        val m = gson.fromJson("""{"cotacao":{"ultimo_brl_saca":130.0},"pracas_para":[{"praca":"Barcarena"}]}""",
                              MercadoResponse::class.java)
        assertNull(m.dolar)
        assertNull(precoDeReferencia("Marabá", m.conab_semanal_regional.orEmpty(), m.conab_mensal))
    }

    @Test
    fun mercadoComDolarDoBancoCentral() {
        val m = gson.fromJson("""{"dolar":{"valor":5.1234,"data":"2026-12-22"}}""", MercadoResponse::class.java)
        assertEquals(5.1234, m.dolar!!.valor, 1e-9)
        assertEquals("2026-12-22", m.dolar!!.data)
    }

    @Test
    fun mercadoComMediaMensalDaConab() {
        val m = gson.fromJson("""{"cotacao":null,"conab_mensal":{"uf":"PA","mes":"2026-10","preco_saca":133.8,
            "fonte":"CONAB"}}""", MercadoResponse::class.java)
        assertEquals("2026-10", m.conab_mensal?.mes)
        assertEquals(133.8, m.conab_mensal!!.preco_saca, 1e-9)
        // A API antiga não manda o campo: a tela omite a linha.
        assertNull(gson.fromJson("""{"cotacao":null}""", MercadoResponse::class.java).conab_mensal)
    }
    
    @Test
    fun mercadoComSerieRegionalSemConfundirMunicipio() {
        val m = gson.fromJson(
            """{"conab_semanal_regional":[{"uf":"PA","cod_ibge_regiao":"150007",
            "regiao_imediata":"Paragominas","inicio":"2026-11-23","fim":"2026-11-27",
            "preco_saca":145.8,"fonte":"CONAB regional"}]}""",
            MercadoResponse::class.java
        )
        assertEquals("150007", m.conab_semanal_regional?.first()?.cod_ibge_regiao)
        assertEquals("Paragominas", m.conab_semanal_regional?.first()?.regiao_imediata)
        assertEquals(145.8, m.conab_semanal_regional?.first()?.preco_saca ?: 0.0, 1e-9)
        // Sem o campo novo (API antiga), a variação fica nula e a linha sai como antes.
        assertNull(m.conab_semanal_regional?.first()?.variacao_saca)
    }

    @Test
    fun mercadoComVariacaoSemanalDaRegiao() {
        val m = gson.fromJson(
            """{"conab_semanal_regional":[{"uf":"PA","cod_ibge_regiao":"150007",
            "regiao_imediata":"Paragominas","inicio":"2026-11-30","fim":"2026-12-04",
            "preco_saca":156.0,"preco_anterior_saca":145.8,"inicio_anterior":"2026-11-23",
            "variacao_saca":10.2}]}""",
            MercadoResponse::class.java
        )
        assertEquals(10.2, m.conab_semanal_regional?.first()?.variacao_saca ?: 0.0, 1e-9)
    }
}
