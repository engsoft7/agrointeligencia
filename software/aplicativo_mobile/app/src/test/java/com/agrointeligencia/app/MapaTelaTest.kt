package com.agrointeligencia.app

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** A aba Mapa em uso: tocar, ampliar, trocar de camada e de safra, e abrir a previsão. Sem rede nenhuma. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "pt-rBR-w411dp-h891dp-xhdpi")
class MapaTelaTest {
    @get:Rule
    val compose = createComposeRule()

    private val contexto: Application get() = RuntimeEnvironment.getApplication()
    private val estado = EstadoDoMapa()
    private var aberta: String? = null
    private lateinit var dados: DadosDoMapa

    private fun abre(uf: String = "MT", municipio: String? = "Sorriso") {
        dados = carregaMapa(contexto, uf)!!
        estado.mostra(dados.geometria.caixa)
        compose.setContent {
            MaterialTheme {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    itensDoMapa(dados, estado, estadoDoApp(uf), municipio, false, 380.dp, false, {}, {}, { aberta = it })
                }
            }
        }
    }

    private fun mapa(): SemanticsNodeInteraction = compose.onNodeWithContentDescription("Mapa.", substring = true)

    private fun tocaEm(nome: String) {
        val m = dados.geometria.municipios.first { it.nome == nome }
        mapa().performTouchInput {
            val e = estado.escala(width.toFloat(), height.toFloat())
            click(Offset(width / 2f + (m.rotuloX - estado.cx) * e, estado.meio(height.toFloat()) + (m.rotuloY - estado.cy) * e))
        }
        compose.mainClock.advanceTimeBy(600)  // o toque espera para ver se é duplo
        compose.waitForIdle()
    }

    @Test
    fun abreNoMunicipioEscolhidoETocarMostraOutro() {
        abre()
        compose.onNodeWithText("Município escolhido no aplicativo", substring = true).assertExists()
        mapa().assertExists()
        tocaEm("Querência")
        assertEquals(dados.safras.porNome("Querência")!!.cod, estado.foco)
        // O valor aparece colado ao mapa, sem descer a página.
        val s = dados.safras
        compose.onAllNodesWithText("Querência").onFirst().assertIsDisplayed()
            .assertTextContains("${milhar(s.media(s.porNome("Querência")!!)!!.kg)} kg/ha")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Escolher e ver a previsão"))
        compose.onNodeWithText("Escolher e ver a previsão").performClick()
        assertEquals("Querência", aberta)
    }

    @Test
    fun municipioSemSojaDizQueNaoTem() {
        abre("PA", "Paragominas")
        val semSoja = dados.geometria.municipios.first { it.nome == "Oriximiná" }
        assertFalse(semSoja.cod in dados.safras.porCodigo)
        tocaEm("Oriximiná")
        assertEquals(semSoja.cod, estado.foco)
        compose.onNodeWithText("Este município não tem soja na base do aplicativo.", substring = true).assertExists()
    }

    /**
     * Em 2025, Pau D'Arco (PA) e Porto Estrela (MT): há safra do IBGE, mas
     * nenhuma área de soja no satélite, e a média do servidor os deixa de fora.
     * A tela diz o motivo, em vez de um "sem dado" que a safra a safra desmente.
     */
    @Test
    fun semAreaNoSateliteDizPorQueNaoTemMedia() {
        val (uf, m) = ESTADOS_DO_APP.firstNotNullOfOrNull { e ->
            val s = carregaMapa(contexto, e.uf)!!.safras
            s.municipios.firstOrNull { m -> s.media(m) == null && s.janela.any { !s.kgEm(m, it).isNaN() } }?.let { e.uf to it }
        } ?: return
        abre(uf, m.nome)
        compose.onAllNodesWithText("sem área no satélite").onFirst().assertIsDisplayed()
        val safra = dados.safras.janela.last { !dados.safras.kgEm(m, it).isNaN() }
        estado.visao = estado.visao.copy(safra = safra)
        compose.onAllNodesWithText("${milhar(dados.safras.kgEm(m, safra))} kg/ha").onFirst().assertIsDisplayed()
    }

    @Test
    fun aproximarAfastarEEnquadrar() {
        abre()
        compose.onNodeWithContentDescription("Afastar o mapa").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Mostrar o estado inteiro").assertIsNotEnabled()
        repeat(2) { compose.onNodeWithContentDescription("Aproximar o mapa").performClick() }
        assertTrue(estado.zoom > 2.5f)
        // Ampliado, um dedo arrasta o mapa, e o estado não some da tela.
        val antes = estado.cx
        mapa().performTouchInput { swipeLeft() }
        assertTrue("arrastou", estado.cx > antes)
        repeat(8) { mapa().performTouchInput { swipeLeft() } }
        assertTrue(estado.cx <= dados.geometria.caixa.x1)
        compose.onNodeWithContentDescription("Mostrar o estado inteiro").assertIsEnabled().performClick()
        assertEquals(1f, estado.zoom, 0f)
        assertEquals(dados.geometria.caixa.cx, estado.cx, 1e-4f)
    }

    @Test
    fun doisDedosAmpliam() {
        abre()
        mapa().performTouchInput {
            val c = center
            pinch(c - Offset(20f, 0f), c - Offset(160f, 0f), c + Offset(20f, 0f), c + Offset(160f, 0f))
        }
        assertTrue("zoom ${estado.zoom}", estado.zoom > 2f)
    }

    @Test
    fun camadasESafras() {
        abre()
        compose.onNodeWithText("Produtividade").assertIsSelected()
        compose.onNodeWithText("média das cinco últimas safras", substring = true).assertExists()
        compose.onNodeWithText("Safra a safra").performClick()
        assertEquals(dados.safras.ultima, estado.visao.safra)
        // Na área, a régua dos anos para na última safra que o MapBiomas mapeou.
        compose.onNodeWithText("Área de soja").performClick()
        compose.waitForIdle()
        assertEquals(dados.safras.ultimaArea, estado.visao.safra)
        compose.onNodeWithText("Tendência").performClick()
        compose.onNodeWithText("Mudança da produtividade por ano", substring = true).assertExists()
        compose.onNodeWithText("Safra a safra").assertDoesNotExist()
    }

    @Test
    fun oBotaoPassaAsSafrasEParaNaUltima() {
        abre()
        compose.onNodeWithText("Safra a safra").performClick()
        estado.visao = estado.visao.copy(safra = dados.safras.ultima - 2)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        // O relógio parado não recompõe sozinho: a cada passo, a tela recebe o que mudou.
        fun passa(ms: Int) = repeat(ms / 100) { compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
        compose.onNodeWithContentDescription("Passar as safras").performClick()
        compose.waitForIdle()
        passa(500)
        assertTrue(estado.tocando)
        assertEquals(dados.safras.ultima - 1, estado.visao.safra)
        passa(3_000)
        assertEquals(dados.safras.ultima, estado.visao.safra)
        assertFalse(estado.tocando)
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun aListaTemTodosOsMunicipiosDoMaiorParaOMenor() {
        abre("RO", "Vilhena")
        val lista = compose.onNode(hasScrollToIndexAction())
        lista.performScrollToNode(hasText("Ver os municípios em lista"))
        compose.onNodeWithText("Ver os municípios em lista").performClick()
        val s = dados.safras
        val valores = s.valores(estado.visao)
        val maior = s.porCodigo.getValue(valores.maxBy { it.value }.key).nome
        lista.performScrollToNode(hasText(maior))
        for (m in s.municipios) lista.performScrollToNode(hasText(m.nome))
        lista.performScrollToNode(hasText("Cerejeiras"))
        compose.onAllNodesWithText("Cerejeiras").onFirst().performClick()
        assertEquals(s.porNome("Cerejeiras")!!.cod, estado.foco)
        assertTrue("o mapa foi até ele", estado.zoom > 1f)
    }

    /** O pincel do texto guarda o traço da borda: sem o Fill, o nome sai como um borrão (ver comContorno). */
    @Test
    fun oNomeNoMapaTemLetraInteiraEBordaEmVolta() {
        val densidade = Density(2f)
        val medidor = TextMeasurer(createFontFamilyResolver(contexto), densidade, LayoutDirection.Ltr)
        val figura = ImageBitmap(400, 120)
        CanvasDrawScope().draw(densidade, LayoutDirection.Ltr, Canvas(figura), Size(400f, 120f)) {
            drawRect(Color.Green)
            comContorno(medidor.measure("Paragominas", TextStyle(fontSize = 20.sp)), Offset(20f, 20f), Color.Black, Color.White)
        }
        val p = figura.toPixelMap()
        var letra = 0
        var borda = 0
        for (x in 0 until p.width) for (y in 0 until p.height) when (p[x, y]) { Color.Black -> letra++; Color.White -> borda++ }
        assertTrue("letra $letra", letra > 200)
        assertTrue("borda $borda, letra $letra", borda > letra / 2)
    }

    @Config(qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
    @Test
    fun emIngles() {
        abre()
        compose.onNodeWithText("Yield").assertIsDisplayed()
        compose.onNodeWithText("average of the last five seasons", substring = true).assertExists()
        compose.onNodeWithContentDescription("municipalities of Mato Grosso", substring = true).assertExists()
    }

    @Test
    fun girarOCelularGuardaACamadaEOLugarMasNaoAPosicao() {
        abre()
        estado.visao = VisaoDoMapa(Camada.AREA, 2012)
        estado.foco = 5107925; estado.posicao = PosicaoNoMapa(-12.5, -55.7)
        estado.aproxima(4f)
        val guardado = with(EstadoDoMapa.Guarda) { androidx.compose.runtime.saveable.SaverScope { true }.save(estado) }!!
        val volta = EstadoDoMapa.Guarda.restore(guardado)!!
        volta.mostra(dados.geometria.caixa)  // o mesmo estado: não enquadra de novo
        assertEquals(estado.visao, volta.visao); assertEquals(estado.foco, volta.foco)
        assertEquals(estado.zoom, volta.zoom, 0f); assertEquals(estado.cx, volta.cx, 0f)
        assertEquals(null, volta.posicao)
        assertFalse("a posição não vai para o que se guarda", guardado.toString().contains("-12.5"))
    }

    // ── os números novos sem versão nova do aplicativo (AtualizaMapa.kt) ─────

    private fun embutido() = contexto.assets.open(ARQUIVO_SAFRAS).reader().use { it.readText() }

    @Test
    fun safraBaixadaSoValeSeServirEParaEstaVersao() {
        val original = safrasDoCelular(contexto).getValue("PA")
        assertFalse("o mesmo arquivo não é novidade", guardaSafras(contexto, embutido()))
        assertFalse(guardaSafras(contexto, "<html>erro</html>"))
        // O IBGE revisou uma safra: muda um número, e o mapa passa a usá-lo.
        val m = original.porNome("Paragominas")!!
        val linha = embutido().lines().first { it.contains("\"n\":\"Paragominas\"") }
        val velho = milharSemPonto(original.kgEm(m, original.ultima))
        val novaLinha = linha.replace(Regex("(\"kg\":\"[^\"]* )$velho\"")) { it.groupValues[1] + "3456\"" }
        assertTrue(linha != novaLinha)
        assertTrue(guardaSafras(contexto, embutido().replace(linha, novaLinha)))
        val usada = safrasDoCelular(contexto).getValue("PA")
        assertEquals(3456.0, usada.kgEm(usada.porNome("Paragominas")!!, usada.ultima), 0.0)
        // Depois de atualizar o aplicativo, vale o que veio na versão nova.
        contexto.getSharedPreferences("AgroAppCache", Context.MODE_PRIVATE).edit().putInt("mapa_baixado_na_versao", 1).commit()
        assertEquals(original.kgEm(m, original.ultima), safrasDoCelular(contexto).getValue("PA").let { it.kgEm(it.porNome("Paragominas")!!, it.ultima) }, 0.0)
        // E um arquivo estragado no celular não derruba o mapa.
        contexto.getSharedPreferences("AgroAppCache", Context.MODE_PRIVATE).edit().putInt("mapa_baixado_na_versao", BuildConfig.VERSION_CODE).commit()
        File(contexto.filesDir, "mapa/safras.json").writeText("{\"formato\":1,\"estados\":{\"PA\":{")
        assertNotNull(carregaMapa(contexto, "PA"))
    }

    private fun milharSemPonto(v: Double) = v.toInt().toString()
}
