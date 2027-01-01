package com.agrointeligencia.app

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.StringReader

/**
 * Os dados do mapa que vão dentro do aplicativo e as contas sobre eles.
 *
 * mapa_servidor.json traz o que o servidor mostra de cada município (média de
 * produtividade e de área, raio do círculo e cor); a API confere esse arquivo
 * com a página dela (test_mapa_offline.py), e aqui se confere o aplicativo.
 */
class MapaCalculoTest {
    private val pasta = File("src/main/assets/mapa")
    private val ufs = listOf("PA", "MT", "MA", "TO", "RO")
    private val textoSafras by lazy { File(pasta, "safras.json").readText() }
    private val safras by lazy { leSafras(StringReader(textoSafras)) }
    private fun limites(uf: String) = File(pasta, "limites.json").reader().use { leLimites(it, uf) }!!
    private val servidor by lazy {
        JsonParser.parseString(javaClass.classLoader!!.getResource("mapa_servidor.json")!!.readText()).asJsonObject
    }

    @Test
    fun mostraOsMesmosNumerosDoServidorNosCincoEstados() {
        assertEquals(ufs.toSet(), safras.keys)
        var conferidos = 0
        for (uf in ufs) {
            val s = safras.getValue(uf)
            val esperado = servidor.getAsJsonObject(uf)
            val escala = s.escalaDaMedia()
            val maior = s.maiorArea(null)
            val legenda = esperado.getAsJsonArray("legenda").map { it.asInt }
            assertEquals(uf, legenda, listOf(escala.min, (escala.min + escala.max) / 2, escala.max).map { it.toInt() })
            val doServidor = esperado.getAsJsonArray("municipios").map { it.asJsonObject }
            // Os mesmos municípios: nem um a mais, nem um a menos.
            assertEquals(uf, doServidor.map { it["c"].asLong }.toSet(), s.valores(VisaoDoMapa()).keys)
            for (e in doServidor) {
                val m = s.porCodigo.getValue(e["c"].asLong)
                val media = s.media(m)!!
                assertEquals(m.nome, e["kg"].asDouble, media.kg, 0.001)
                assertEquals(m.nome, e["ha"].asDouble, media.ha, 0.06)  // a área vai com uma casa
                assertEquals(m.nome, e["raio"].asDouble, raioDoServidor(media.ha, maior), 0.01)
                assertEquals(m.nome, e["cor"].asString, "#%06x".format(escala.cor(media.kg) and 0xFFFFFF))
                assertEquals(m.nome, e["lat"].asDouble, m.lat, 1e-9)
                assertEquals(m.nome, e["lon"].asDouble, m.lon, 1e-9)
                conferidos++
            }
        }
        assertTrue("$conferidos municípios conferidos", conferidos >= 350)
    }

    @Test
    fun todoMunicipioDaBaseTemLimiteNoMapaEASedeCaiNele() {
        for (uf in ufs) {
            val g = limites(uf); val s = safras.getValue(uf)
            var longe = 0
            for (m in s.municipios) {
                val limite = g.porCodigo[m.cod]
                assertNotNull("$uf ${m.nome}", limite)
                assertEquals(m.nome, limite!!.nome)
                // A sede fica dentro do município ou, com o limite simplificado, encostada nele.
                if (g.municipioPerto(mapaX(m.lon), mapaY(m.lat))?.cod != m.cod) longe++
            }
            assertTrue("$uf: $longe sedes fora do município", longe <= s.municipios.size / 20)
        }
    }

    @Test
    fun limitesCobremOEstadoSemBuracoNemSobra() {
        assertEquals(listOf(144, 141, 217, 139, 52), ufs.map { limites(it).municipios.size })
        for (uf in ufs) {
            val g = limites(uf)
            for (m in g.municipios) for (a in m.aneis) {
                assertTrue("${m.nome} com anel curto", a.size >= 8)
                assertEquals("${m.nome} aberto", a[0], a[a.size - 2], 1e-6f)
                assertEquals("${m.nome} aberto", a[1], a[a.size - 1], 1e-6f)
            }
            // Um ponto do mapa nunca é de dois municípios.
            val c = g.caixa
            for (i in 1..40) for (j in 1..40) {
                val x = c.x0 + c.largura * i / 41.37f; val y = c.y0 + c.altura * j / 41.37f
                assertTrue("$uf $x $y", g.municipios.count { it.contem(x, y) } <= 1)
            }
            for (m in g.municipios) assertTrue(m.nome, m.caixa.tem(m.rotuloX, m.rotuloY))
        }
    }

    @Test
    fun achaOMunicipioDaPosicao() {
        val pa = limites("PA")
        assertEquals("Paragominas", pa.municipioPerto(mapaX(-47.35), mapaY(-3.0))?.nome)
        assertEquals("Belém", pa.municipioPerto(mapaX(-48.45), mapaY(-1.40))?.nome)
        assertNull("São Paulo não fica no Pará", pa.municipioPerto(mapaX(-46.63), mapaY(-23.55)))
        // O município cercado por outro é dele, e não do de fora: Mojuí dos Campos e Santarém são vizinhos sem sobra.
        assertEquals("Sorriso", limites("MT").municipioPerto(mapaX(-55.72), mapaY(-12.54))?.nome)
    }

    @Test
    fun projecaoVaiEVolta() {
        for (lat in listOf(-18.0, -7.3, 0.0, 2.5)) assertEquals(lat, latitudeDoMapa(mapaY(lat)), 1e-4)
        assertTrue("o norte fica em cima", mapaY(2.0) < mapaY(-5.0))
    }

    @Test
    fun aAreaMaisNovaERepeticaoDoAnoAnterior() {
        // O MapBiomas da última safra ainda não saiu: a base repete a máscara anterior,
        // e o mapa não a mostra como se fosse a área daquele ano.
        for (s in safras.values) {
            assertTrue(s.ultimaArea <= s.ultimaDaBase)
            if (s.ultimaDaBase == 2025 && s.municipios.all { s.haEm(it, 2024).isNaN() || s.haEm(it, 2025).isNaN() ||
                    kotlin.math.abs(s.haEm(it, 2024) - s.haEm(it, 2025)) < 0.5 }) assertEquals(2024, s.ultimaArea)
            assertEquals(s.ultimaArea, s.safrasDa(Camada.AREA).last)
            assertEquals(s.ultima, s.safrasDa(Camada.PRODUTIVIDADE).last)
        }
    }

    private fun serie(vararg kg: Double) = SafrasDoEstado("PA", 2016, 2025, 2025, 2025, listOf(
        SerieDoMunicipio(1500000, "Teste", -3.0, -48.0, kg.toList().toDoubleArray(), DoubleArray(10) { 10.0 })))

    @Test
    fun tendenciaSoQuandoEClara() {
        val sobe = serie(2000.0, 2110.0, 2190.0, 2310.0, 2400.0, 2490.0, 2610.0, 2700.0, 2790.0, 2900.0)
        val t = sobe.tendencia(sobe.municipios[0])!!
        assertTrue(t.clara); assertEquals(99.8, t.kgPorAno, 1.0); assertEquals(10, t.safras)
        // Só oscilou: a reta tem inclinação, mas ela não se separa do acaso.
        val oscila = serie(3000.0, 2400.0, 3300.0, 2500.0, 3200.0, 2600.0, 3400.0, 2500.0, 3300.0, 2900.0)
        assertFalse(oscila.tendencia(oscila.municipios[0])!!.clara)
        assertTrue(oscila.valores(VisaoDoMapa(Camada.TENDENCIA)).isEmpty())
        // O IBGE repetiu o mesmo valor: nem subiu, nem caiu.
        val igual = serie(*DoubleArray(10) { 3000.0 })
        assertFalse(igual.tendencia(igual.municipios[0])!!.clara)
        val n = Double.NaN
        val poucas = serie(n, n, n, n, 2400.0, 2490.0, 2610.0, 2700.0, 2790.0, 2900.0)
        assertNull("seis safras não dão tendência", poucas.tendencia(poucas.municipios[0]))
    }

    @Test
    fun tendenciasDeVerdade() {
        // Conferidas à parte, em Python, com a mesma reta e o mesmo intervalo de 95%.
        fun conta(uf: String): List<Int> {
            val s = safras.getValue(uf); val t = s.municipios.map { s.tendencia(it) }
            return listOf(t.count { it?.clara == true && it.kgPorAno > 0 }, t.count { it?.clara == true && it.kgPorAno < 0 },
                          t.count { it != null && !it.clara }, t.count { it == null })
        }
        if (safras.getValue("PA").ultima == 2025) {
            assertEquals(listOf(53, 0, 58, 7), conta("MT"))
            assertEquals(listOf(26, 0, 8, 7), conta("RO"))
        }
        for (uf in ufs) assertEquals(safras.getValue(uf).municipios.size, conta(uf).sum())
    }

    @Test
    fun escalaDasSafrasEUmaSoEDizQuandoPassa() {
        for (s in safras.values) {
            val e = s.escalaDasSafras()
            assertTrue(e.min < e.max && e.min % 100 == 0.0 && e.max % 100 == 0.0)
            assertEquals(e.cores.first(), e.cor(e.min - 500)); assertEquals(e.cores.last(), e.cor(e.max + 500))
            assertEquals(s.municipios.any { m -> m.kg.any { it < e.min } }, e.abaixo)
        }
    }

    @Test
    fun arquivoBaixadoSoEntraSeServir() {
        assertTrue(safrasServem(safras, safras))
        assertNull(leSafrasOuNada("")); assertNull(leSafrasOuNada("<html>404</html>")); assertNull(leSafrasOuNada("{}"))
        assertNull("formato novo", leSafrasOuNada(textoSafras.replaceFirst("\"formato\":1", "\"formato\":2")))
        assertNull("cortado", leSafrasOuNada(textoSafras.take(textoSafras.length / 2)))
        fun troca(de: String, para: String) = leSafrasOuNada(textoSafras.replaceFirst(de, para).also { assertTrue(de, it != textoSafras) })
        // Produtividade impossível, estado a menos e base mais velha ficam de fora.
        val linha = Regex("\"kg\":\"[^\"]*\"").find(textoSafras)!!.value
        assertFalse(safrasServem(troca(linha, linha.replace(Regex("\\d+\"$"), "99999\""))!!, safras))
        assertFalse(safrasServem(safras - "RO", safras))
        assertNull("série do tamanho errado", troca("\"ultima\":2025", "\"ultima\":2026"))
        val velha = safras.mapValues { (_, s) ->
            SafrasDoEstado(s.uf, s.primeira, s.ultima + 1, s.ultimaDaBase + 1, s.ultimaArea, s.municipios.map {
                SerieDoMunicipio(it.cod, it.nome, it.lat, it.lon, it.kg + 3000.0, it.ha + 10.0) })
        }
        assertTrue("safra nova entra", safrasServem(velha, safras))
        assertFalse("safra velha não volta", safrasServem(safras, velha))
    }

    @Test
    fun reguaENumerosRedondos() {
        assertEquals(200.0, kmRedondos(349.0), 0.0); assertEquals(50.0, kmRedondos(99.9), 1e-9); assertEquals(1.0, kmRedondos(1.0), 1e-9)
        assertEquals(40_000.0, arredondaBonito(43_187.0), 0.0)
        assertEquals("+128", comSinal(128.4)); assertEquals("−12", comSinal(-12.3)); assertEquals("0", comSinal(0.2))
    }
}
