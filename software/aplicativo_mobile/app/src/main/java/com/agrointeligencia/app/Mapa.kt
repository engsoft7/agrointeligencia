package com.agrointeligencia.app

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// A aba Mapa, desenhada no celular: sem WebView, sem servidor e sem internet.
// Os dados e as contas estão em MapaCalculo.kt.

/** O que a tela precisa de um estado. */
class DadosDoMapa(val geometria: GeometriaDoEstado, val safras: SafrasDoEstado)

/** Lê o estado dos arquivos do aplicativo; fora da thread principal (uns 30 KB por estado, ainda assim). */
fun carregaMapa(context: Context, uf: String): DadosDoMapa? = runCatching {
    val geometria = context.assets.open(ARQUIVO_LIMITES).reader().use { leLimites(it, uf) } ?: return null
    val safras = safrasDoCelular(context)[uf] ?: return null
    DadosDoMapa(geometria, safras)
}.getOrNull()

/** Um ponto na tela do mapa: onde o produtor está, lido uma vez e nunca guardado. */
data class PosicaoNoMapa(val lat: Double, val lon: Double)

private const val ZOOM_MAXIMO = 18f
/** Os botões ficam numa linha embaixo: em coluna, à direita, cobriam Paragominas e a divisa com o Maranhão. */
private val FAIXA_DOS_BOTOES = 56.dp
/** Zoom ao escolher um município: uns 1,5 grau em volta dele, como fazia o mapa do servidor. */
private const val GRAUS_DO_MUNICIPIO = 2.4f

/** O estado da tela: camada, safra, município em foco e o pedaço do mapa à vista. */
@Stable
class EstadoDoMapa {
    var visao by mutableStateOf(VisaoDoMapa())
    /** O município tocado; nulo, o escolhido no aplicativo. */
    var foco by mutableStateOf<Long?>(null)
    var emLista by mutableStateOf(false)
    var tocando by mutableStateOf(false)
    var posicao by mutableStateOf<PosicaoNoMapa?>(null)

    // A vista: centro em coordenadas do mapa e quantas vezes o enquadramento do estado.
    internal var cx by mutableFloatStateOf(0f)
    internal var cy by mutableFloatStateOf(0f)
    internal var zoom by mutableFloatStateOf(1f)
    internal var tamanho by mutableStateOf(IntSize.Zero)
    /** Há um dedo arrastando ou ampliando agora. */
    internal var mexendo by mutableStateOf(false)
    /** A faixa de baixo, dos botões e da régua, em pixels: o estado inteiro enquadra acima dela. */
    internal var faixa by mutableFloatStateOf(0f)
    private var caixa: Caixa? = null

    /** Um estado novo começa enquadrado inteiro. */
    internal fun mostra(c: Caixa) {
        if (caixa == c) return
        caixa = c
        foco = null
        posicao = null
        enquadra()
    }

    fun enquadra() {
        val c = caixa ?: return
        zoom = 1f; cx = c.cx; cy = c.cy
    }

    /** Pixels por grau com o estado inteiro na tela. */
    internal fun base(w: Float = tamanho.width.toFloat(), h: Float = tamanho.height.toFloat()): Float {
        val c = caixa ?: return 1f
        return min(w / c.largura, (h - faixa) / c.altura) * 0.95f
    }

    /** A altura na tela em que fica o centro da vista. */
    internal fun meio(h: Float = tamanho.height.toFloat()) = (h - faixa) / 2

    internal fun escala(w: Float, h: Float) = base(w, h) * zoom

    internal fun limita(w: Float = tamanho.width.toFloat(), h: Float = tamanho.height.toFloat()) {
        val c = caixa ?: return
        zoom = zoom.coerceIn(1f, ZOOM_MAXIMO)
        val e = escala(w, h)
        // O estado não some da tela: o centro para quando a borda dele chega ao meio do caminho.
        val folgaX = max(0f, c.largura / 2 - w / e / 2 + w / e * 0.15f)
        val folgaY = max(0f, c.altura / 2 - h / e / 2 + h / e * 0.15f)
        if (zoom <= 1f) { cx = c.cx; cy = c.cy } else {
            cx = cx.coerceIn(c.cx - folgaX, c.cx + folgaX)
            cy = cy.coerceIn(c.cy - folgaY, c.cy + folgaY)
        }
    }

    /** Aproxima ou afasta em torno de um ponto da tela (sem ponto, o centro). */
    fun aproxima(fator: Float, em: Offset? = null) {
        val w = tamanho.width.toFloat(); val h = tamanho.height.toFloat()
        if (w == 0f) { zoom = (zoom * fator).coerceIn(1f, ZOOM_MAXIMO); return }
        val p = em ?: Offset(w / 2, meio(h))
        val antes = escala(w, h)
        val mx = cx + (p.x - w / 2) / antes; val my = cy + (p.y - meio(h)) / antes
        zoom = (zoom * fator).coerceIn(1f, ZOOM_MAXIMO)
        val depois = escala(w, h)
        cx = mx - (p.x - w / 2) / depois; cy = my - (p.y - meio(h)) / depois
        limita()
    }

    internal fun arrasta(d: Offset) {
        val e = escala(tamanho.width.toFloat(), tamanho.height.toFloat())
        cx -= d.x / e; cy -= d.y / e
        limita()
    }

    fun vaiPara(x: Float, y: Float) {
        val c = caixa ?: return
        zoom = max(zoom, min(c.largura, c.altura) / GRAUS_DO_MUNICIPIO).coerceIn(1f, ZOOM_MAXIMO)
        cx = x; cy = y
        if (tamanho.width > 0) limita()
    }

    fun vaiPara(m: MunicipioNoMapa) = vaiPara(m.caixa.cx, m.caixa.cy)

    companion object {
        /** Girar o celular não perde a camada, a safra nem o lugar; a posição do produtor fica de fora de propósito. */
        val Guarda: Saver<EstadoDoMapa, Any> = listSaver(
            save = { e ->
                val c = e.caixa
                listOf(e.visao.camada.name, e.visao.safra ?: 0, e.foco ?: 0L, e.emLista, e.cx, e.cy, e.zoom) +
                    (if (c == null) emptyList() else listOf(c.x0, c.y0, c.x1, c.y1))
            },
            restore = { l ->
                EstadoDoMapa().apply {
                    visao = VisaoDoMapa(Camada.valueOf(l[0] as String), (l[1] as Int).takeIf { it > 0 })
                    foco = (l[2] as Long).takeIf { it > 0 }
                    emLista = l[3] as Boolean
                    cx = l[4] as Float; cy = l[5] as Float; zoom = l[6] as Float
                    if (l.size > 7) caixa = Caixa(l[7] as Float, l[8] as Float, l[9] as Float, l[10] as Float)
                }
            }
        )
    }
}

/**
 * A altura do mapa na janela: em pé, uns 40%, para caberem o valor do
 * município tocado, as safras e a legenda; deitada, quase tudo o que sobra, com uma beirada para rolar a página.
 */
fun alturaDoMapa(larguraDp: Int, alturaDp: Int): Dp =
    if (larguraDp > alturaDp) (alturaDp * 0.62f).coerceIn(220f, 640f).dp else (alturaDp * 0.4f).coerceIn(280f, 640f).dp

@Composable
fun rememberEstadoDoMapa(): EstadoDoMapa = rememberSaveable(saver = EstadoDoMapa.Guarda) { EstadoDoMapa() }

// ── cores da tela ─────────────────────────────────────────────────────────

private class CoresDoMapa(escuro: Boolean) {
    val fundo = if (escuro) Color(0xFF12151A) else Color(0xFFEEF1F4)  // as do mapa do servidor
    val semDado = if (escuro) Color(0xFF2A3546) else Color(0xFFD5DBE3)
    val divisa = if (escuro) Color(0xFF12151A) else Color(0xFFFFFFFF)
    val contorno = if (escuro) Color(0xFF94A3B8) else Color(0xFF475569)
    val rio = if (escuro) Color(0xFF7DB7F0) else Color(0xFF2F74C0)
    val circulo = if (escuro) Color(0xFF34D399) else Color(0xFF047857)
    val foco = if (escuro) Color(0xFFFF8A8A) else Color(0xFFB00020)
    val volta = if (escuro) Color(0xFF0B0E12) else Color(0xFFFFFFFF)
    val nome = if (escuro) Color(0xFFF1F5F9) else Color(0xFF0F172A)
    val posicao = Color(0xFF1A73E8)
}

// ── desenho ───────────────────────────────────────────────────────────────

/**
 * Leva as linhas do mapa para a tela, cortadas na borda dela. Sem o corte, um
 * contorno ampliado vinte vezes passa do tamanho de textura do Android 8 e
 * simplesmente não aparece. Os Path são guardados e reusados.
 */
private class Tracador {
    /** Um traçado pronto e a vista em que foi feito. */
    private class Feito { val path = Path(); var vista = 0 }
    private val poligonos = HashMap<Long, Feito>()
    private val tracos = java.util.IdentityHashMap<List<FloatArray>, Feito>()
    private var vista = 0
    private var a = FloatArray(4096)
    private var b = FloatArray(4096)
    var e = 1f; var dx = 0f; var dy = 0f
    var x0 = 0f; var y0 = 0f; var x1 = 0f; var y1 = 0f

    /**
     * Um grau tem [ne] pixels, e o ponto zero do mapa cai em ([nx], [ny]). Com
     * a mesma vista, os traçados valem como estão: trocar de safra ou de camada
     * só troca as cores. Outra vista refaz todos, sem criar objetos novos.
     */
    fun vista(ne: Float, nx: Float, ny: Float, w: Float, h: Float, margem: Float) {
        if (vista > 0 && ne == e && nx == dx && ny == dy && x1 == w + margem && y1 == h + margem) return
        vista++
        e = ne; dx = nx; dy = ny
        x0 = -margem; y0 = -margem; x1 = w + margem; y1 = h + margem
    }

    fun x(v: Float) = v * e + dx
    fun y(v: Float) = v * e + dy
    fun aVista(c: Caixa) = x(c.x1) >= x0 && x(c.x0) <= x1 && y(c.y1) >= y0 && y(c.y0) <= y1

    private fun cabe(n: Int) {
        if (a.size < n) a = a.copyOf(n * 2)
        if (b.size < n) b = b.copyOf(n * 2)
    }

    /** O anel cortado por uma das quatro bordas (Sutherland-Hodgman); devolve quantos números ficaram. */
    private fun corta(n: Int, eixo: Int, limite: Float, maior: Boolean): Int {
        cabe(n * 2 + 8)
        var m = 0
        var px = a[n - 2]; var py = a[n - 1]
        var pDentro = (if (eixo == 0) px else py).let { if (maior) it >= limite else it <= limite }
        for (i in 0 until n step 2) {
            val qx = a[i]; val qy = a[i + 1]
            val qDentro = (if (eixo == 0) qx else qy).let { if (maior) it >= limite else it <= limite }
            if (qDentro != pDentro) {
                val t = if (eixo == 0) (limite - px) / (qx - px) else (limite - py) / (qy - py)
                b[m++] = px + t * (qx - px); b[m++] = py + t * (qy - py)
            }
            if (qDentro) { b[m++] = qx; b[m++] = qy }
            px = qx; py = qy; pDentro = qDentro
        }
        val troca = a; a = b; b = troca
        return m
    }

    fun poligono(m: MunicipioNoMapa): Path {
        val feito = poligonos.getOrPut(m.cod) { Feito() }
        val path = feito.path
        if (feito.vista == vista) return path
        feito.vista = vista
        path.rewind(); path.fillType = PathFillType.EvenOdd
        val inteiro = x(m.caixa.x0) >= x0 && x(m.caixa.x1) <= x1 && y(m.caixa.y0) >= y0 && y(m.caixa.y1) <= y1
        for (anel in m.aneis) {
            cabe(anel.size + 8)
            var n = 0; var ux = Float.NaN; var uy = Float.NaN
            for (i in anel.indices step 2) {
                val px = x(anel[i]); val py = y(anel[i + 1])
                // Pontos a menos de meio pixel do anterior não mudam o desenho.
                if (i == 0 || i == anel.size - 2 || abs(px - ux) + abs(py - uy) > 0.5f) { a[n++] = px; a[n++] = py; ux = px; uy = py }
            }
            if (!inteiro) {
                n = corta(n, 0, x0, true); if (n > 0) n = corta(n, 0, x1, false)
                if (n > 0) n = corta(n, 1, y0, true); if (n > 0) n = corta(n, 1, y1, false)
            }
            if (n < 6) continue
            path.moveTo(a[0], a[1])
            for (i in 2 until n step 2) path.lineTo(a[i], a[i + 1])
            path.close()
        }
        return path
    }

    /** As linhas à vista num traço só, com cada segmento cortado na borda (Liang-Barsky). */
    fun linhas(l: List<FloatArray>): Path {
        val feito = tracos.getOrPut(l) { Feito() }
        val path = feito.path
        if (feito.vista == vista) return path
        feito.vista = vista
        path.rewind(); path.fillType = PathFillType.NonZero
        for (linha in l) {
            var ax = x(linha[0]); var ay = y(linha[1])
            var caneta = false
            for (i in 2 until linha.size step 2) {
                val bx = x(linha[i]); val by = y(linha[i + 1])
                if (abs(bx - ax) + abs(by - ay) < 0.5f && i < linha.size - 2) continue
                if (ax in x0..x1 && ay in y0..y1 && bx in x0..x1 && by in y0..y1) {
                    if (!caneta) path.moveTo(ax, ay)
                    path.lineTo(bx, by); caneta = true
                } else {
                    var t0 = 0f; var t1 = 1f; val vx = bx - ax; val vy = by - ay
                    fun aceita(p: Float, q: Float): Boolean {
                        if (p == 0f) return q >= 0
                        val r = q / p
                        if (p < 0) { if (r > t1) return false; if (r > t0) t0 = r } else { if (r < t0) return false; if (r < t1) t1 = r }
                        return true
                    }
                    if (aceita(-vx, ax - x0) && aceita(vx, x1 - ax) && aceita(-vy, ay - y0) && aceita(vy, y1 - ay)) {
                        if (!caneta || t0 > 0f) path.moveTo(ax + t0 * vx, ay + t0 * vy)
                        path.lineTo(ax + t1 * vx, ay + t1 * vy)
                        caneta = t1 == 1f
                    } else caneta = false
                }
                ax = bx; ay = by
            }
        }
        return path
    }
}

/**
 * O mapa pintado numa figura, com os nomes, que a tela só mostra. Desenhar mais
 * de cem municípios recortados e os nomes com borda a cada quadro pesa à toa num
 * celular fraco: a página do servidor, antes, já era desenhada assim
 * (LAYER_TYPE_SOFTWARE). No emulador do Android 14, a mediana por quadro, ao
 * passar as safras, caiu de uns 150 a 200 ms para uns 60 ms.
 *
 * Arrastar e ampliar movem a figura, que tem uma sobra em volta; ela só é
 * pintada de novo quando a sobra acaba, quando a ampliação muda muito ou
 * quando o dedo sai da tela.
 */
private class Figura {
    // Duas, em revezamento: a placa de vídeo pode ainda estar lendo a anterior.
    private val folhas = arrayOfNulls<ImageBitmap>(2)
    private var vez = 0
    private var feita: Any? = null
    private var e = 1f; private var dx = 0f; private var dy = 0f
    private var sobra = Offset.Zero
    private val pincel = CanvasDrawScope()

    fun DrawScope.mostra(chave: Any, tela: Tracador, ampliado: Boolean, mexendo: Boolean,
                         pinta: DrawScope.(e: Float, dx: Float, dy: Float, sobra: Offset) -> Unit) {
        val escala = tela.e / e
        val parado = !mexendo && (tela.dx + sobra.x != dx || tela.dy + sobra.y != dy)
        val atual = folhas[vez]
        val esquerda = tela.dx - dx * escala; val topo = tela.dy - dy * escala
        val cobre = atual != null && esquerda <= 0.5f && topo <= 0.5f &&
            esquerda + atual.width * escala >= size.width - 0.5f && topo + atual.height * escala >= size.height - 0.5f
        if (!cobre || parado || feita != chave || !(escala == 1f || (mexendo && escala in 0.7f..1.6f))) {
            val sobraX = if (ampliado) (size.width / 8).roundToInt() else 0
            val sobraY = if (ampliado) (size.height / 8).roundToInt() else 0
            val w = ceil(size.width).toInt() + 2 * sobraX; val h = ceil(size.height).toInt() + 2 * sobraY
            vez = 1 - vez
            val folha = folhas[vez]?.takeIf { it.width == w && it.height == h } ?: ImageBitmap(w, h).also { folhas[vez] = it }
            sobra = Offset(sobraX.toFloat(), sobraY.toFloat())
            e = tela.e; dx = tela.dx + sobra.x; dy = tela.dy + sobra.y; feita = chave
            pincel.draw(this, layoutDirection, Canvas(folha), Size(w.toFloat(), h.toFloat())) { pinta(e, dx, dy, sobra) }
        }
        val f = tela.e / e
        // Do mesmo tamanho, em pixels inteiros: meio pixel de diferença borrava as linhas.
        val x = (tela.dx - dx * f).let { if (f == 1f) it.roundToInt().toFloat() else it }
        val y = (tela.dy - dy * f).let { if (f == 1f) it.roundToInt().toFloat() else it }
        withTransform({ translate(x, y); scale(f, f, Offset.Zero) }) { drawImage(folhas[vez]!!) }
    }
}

/** Os nomes já medidos, para não medir de novo a cada quadro. */
private class Nomes(private val medidor: TextMeasurer, private val estilo: TextStyle) {
    private val prontos = HashMap<String, TextLayoutResult>()
    fun de(nome: String) = prontos.getOrPut(nome) { medidor.measure(nome, estilo, maxLines = 1, softWrap = false) }
}

/**
 * O mapa. Com o estado inteiro na tela, um dedo rola a página, como em qualquer
 * cartão; ampliado, um dedo arrasta o mapa. Dois dedos ampliam sempre.
 */
@Composable
fun MapaDesenhado(dados: DadosDoMapa, estado: EstadoDoMapa, foco: Long?, descricao: String, escuro: Boolean,
                  modifier: Modifier = Modifier, aoTocar: (MunicipioNoMapa?) -> Unit) {
    val cores = remember(escuro) { CoresDoMapa(escuro) }
    val geo = dados.geometria
    val tracador = remember(geo) { Tracador() }
    val tela = remember(geo) { Tracador() }
    val figura = remember(geo) { Figura() }
    val safras = dados.safras
    val visao = estado.visao
    val valores = remember(safras, visao) { safras.valores(visao) }
    val escala = remember(safras, visao.camada, visao.safra == null) { safras.escala(visao) }
    val maiorArea = remember(safras, visao.safra == null) { safras.maiorArea(visao.safra) }
    // Quem tem mais soja ganha o nome primeiro.
    val porArea = remember(safras) { safras.municipios.sortedByDescending { safras.media(it)?.ha ?: 0.0 }.map { it.cod } }
    val letra = LocalDensity.current.fontScale
    val medidor = rememberTextMeasurer()
    val faixa = with(LocalDensity.current) { FAIXA_DOS_BOTOES.toPx() }
    SideEffect { estado.faixa = faixa }
    // A letra dos nomes cresce com a do sistema só até 1,4 vez: maior que isso, um nome cobre três municípios.
    val tamanhoNome = (11f * min(letra, 1.4f) / letra).sp
    val nomes = remember(medidor, tamanhoNome, escuro) { Nomes(medidor, TextStyle(fontSize = tamanhoNome, fontWeight = FontWeight.Medium)) }
    val nomesFortes = remember(medidor, tamanhoNome, escuro) { Nomes(medidor, TextStyle(fontSize = tamanhoNome * 1.15f, fontWeight = FontWeight.Bold)) }

    val densidade = LocalDensity.current.density
    val chave = remember(safras, visao, foco, escuro, densidade, letra) { Any() }

    Canvas(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { estado.tamanho = it }
            .semantics { contentDescription = descricao; role = Role.Image }
            .pointerInput(geo) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var andou = Offset.Zero
                    var arrastando = false
                    try {
                        do {
                            val ev = awaitPointerEvent()
                            val dedos = ev.changes.count { it.pressed }
                            if (ev.changes.any { it.isConsumed }) { if (dedos < 2) break }
                            if (dedos >= 2) {
                                val z = ev.calculateZoom(); val pan = ev.calculatePan()
                                if (z != 1f) estado.aproxima(z, ev.calculateCentroid(useCurrent = false))
                                if (pan != Offset.Zero) estado.arrasta(pan)
                                ev.changes.forEach { if (it.positionChanged()) it.consume() }
                                arrastando = true; estado.mexendo = true
                            } else if (dedos == 1 && estado.zoom > 1.01f) {
                                val pan = ev.calculatePan()
                                andou += pan
                                if (!arrastando && andou.getDistance() > viewConfiguration.touchSlop) arrastando = true
                                if (arrastando) {
                                    estado.mexendo = true
                                    estado.arrasta(pan)
                                    ev.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            }
                        } while (ev.changes.any { it.pressed })
                    } finally { estado.mexendo = false }
                }
            }
            .pointerInput(geo) {
                detectTapGestures(
                    onDoubleTap = { estado.aproxima(2f, it) },
                    onTap = { p ->
                        val e = estado.escala(size.width.toFloat(), size.height.toFloat())
                        aoTocar(geo.municipioEm(estado.cx + (p.x - size.width / 2f) / e, estado.cy + (p.y - estado.meio(size.height.toFloat())) / e))
                    }
                )
            }
    ) {
        val e = estado.escala(size.width, size.height)
        tela.vista(e, size.width / 2 - estado.cx * e, estado.meio(size.height) - estado.cy * e, size.width, size.height, 8.dp.toPx())
        val quadro = size
        with(figura) { mostra(chave, tela, estado.zoom > 1.01f, estado.mexendo) { e, dx, dy, sobra ->
            drawRect(cores.fundo)
            tracador.vista(e, dx, dy, size.width, size.height, 8.dp.toPx())
            val areas = visao.camada == Camada.AREA

            // 1. Os municípios, cada um na cor do seu valor; sem dado, neutro.
            for (m in geo.municipios) {
                if (!tracador.aVista(m.caixa)) continue
                val v = if (areas) null else valores[m.cod]
                drawPath(tracador.poligono(m), if (v != null && escala != null) Color(escala.cor(v)) else cores.semDado)
            }
            // 2. Divisas, rios e o contorno do estado.
            val fino = (0.6f + 0.25f * min(4f, estado.zoom)).dp.toPx()
            drawPath(tracador.linhas(geo.divisas), cores.divisa, style = Stroke(fino, join = StrokeJoin.Round))
            drawPath(tracador.linhas(geo.rios), cores.rio, alpha = if (areas) 0.75f else 0.6f,
                     style = Stroke(1.3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(tracador.linhas(geo.contorno), cores.contorno, style = Stroke(1.4.dp.toPx(), join = StrokeJoin.Round))
            // 3. Na área de soja, o círculo na sede: a superfície dele é proporcional aos hectares.
            if (areas) {
                val cresce = (1f + 0.35f * (min(estado.zoom, 6f) - 1f))
                for (cod in porArea) {
                    val s = safras.porCodigo.getValue(cod)
                    val ha = valores[cod] ?: continue
                    val c = Offset(tracador.x(mapaX(s.lon)), tracador.y(mapaY(s.lat)))
                    val r = (raioDoServidor(ha, maiorArea) * 1.35).toFloat().dp.toPx() * cresce
                    drawCircle(cores.circulo.copy(alpha = 0.72f), r, c)
                    drawCircle(cores.volta, r, c, style = Stroke(1.dp.toPx()))
                }
            }
            // 4. O município em foco, com uma borda clara por fora para aparecer sobre qualquer cor.
            geo.porCodigo[foco]?.let { m ->
                val p = tracador.poligono(m)
                drawPath(p, cores.volta, style = Stroke(5.5.dp.toPx(), join = StrokeJoin.Round))
                drawPath(p, cores.foco, style = Stroke(3.dp.toPx(), join = StrokeJoin.Round))
            }
            translate(sobra.x, sobra.y) { nomes(quadro, geo, porArea, foco, tela, nomes, nomesFortes, cores) }
        } }
        estado.posicao?.let { p ->
            val c = Offset(tela.x(mapaX(p.lon)), tela.y(mapaY(p.lat)))
            drawCircle(cores.posicao.copy(alpha = 0.25f), 16.dp.toPx(), c)
            drawCircle(Color.White, 8.dp.toPx(), c)
            drawCircle(cores.posicao, 6.dp.toPx(), c)
        }
        regua(estado, tela, medidor, tamanhoNome, cores)
    }
}

/** Os nomes que cabem no quadro sem um cobrir o outro: o do foco primeiro, depois os de mais soja. */
private fun DrawScope.nomes(size: Size, geo: GeometriaDoEstado, porArea: List<Long>, foco: Long?, t: Tracador,
                            nomes: Nomes, fortes: Nomes, cores: CoresDoMapa) {
    // A régua e os botões, embaixo, já ocupam o lugar deles.
    val ocupados = mutableListOf(
        Rect(0f, size.height - 44.dp.toPx(), 116.dp.toPx(), size.height),
        Rect(size.width - 204.dp.toPx(), size.height - FAIXA_DOS_BOTOES.toPx(), size.width, size.height))
    val folga = 3.dp.toPx()
    fun escreve(m: MunicipioNoMapa, forte: Boolean) {
        val x = t.x(m.rotuloX); val y = t.y(m.rotuloY)
        if (x < 0 || y < 0 || x > size.width || y > size.height) return
        val texto = (if (forte) fortes else nomes).de(m.nome)
        val w = texto.size.width.toFloat(); val h = texto.size.height.toFloat()
        // O nome precisa de um município mais ou menos do tamanho dele; o do foco, se não couber, vai em cima.
        val cabe = m.caixa.largura * t.e >= w * 0.95f
        if (!forte && !cabe) return
        val topo = if (cabe) y - h / 2 else t.y(m.caixa.y0) - h - 4.dp.toPx()
        val canto = Offset((x - w / 2).coerceIn(2f, max(2f, size.width - w - 2f)), topo.coerceIn(2f, max(2f, size.height - h - 2f)))
        val r = Rect(canto, Size(w, h))
        if (ocupados.any { it.overlaps(r.inflate(folga)) }) return
        ocupados += r
        comContorno(texto, canto, cores.nome, cores.volta)
    }
    geo.porCodigo[foco]?.let { escreve(it, true) }
    for (cod in porArea) if (cod != foco) geo.porCodigo[cod]?.let { escreve(it, false) }
}

/** A régua de distância, no canto de baixo, para a latitude do meio da tela. */
private fun DrawScope.regua(s: EstadoDoMapa, t: Tracador, medidor: TextMeasurer, letra: androidx.compose.ui.unit.TextUnit, cores: CoresDoMapa) {
    val porKm = t.e / kmPorGrau(latitudeDoMapa(s.cy)).toFloat()
    val km = kmRedondos((min(100.dp.toPx(), size.width - 230.dp.toPx()) / porKm).toDouble())
    if (km <= 0) return
    val w = (km * porKm).toFloat()
    val x = 10.dp.toPx(); val y = size.height - 12.dp.toPx(); val d = 4.dp.toPx()
    val texto = medidor.measure(milhar(km) + " km", TextStyle(fontSize = letra))
    // Um fundo no lugar da borda: a régua muda a cada quadro, e assim é leve de desenhar.
    val folga = 4.dp.toPx()
    drawRoundRect(cores.volta.copy(alpha = 0.8f), Offset(x - folga, y - d - texto.size.height - folga / 2),
                  Size(max(w, texto.size.width + folga) + 2 * folga, d + texto.size.height + 1.5f * folga), CornerRadius(folga))
    val traco = 1.5.dp.toPx()
    drawLine(cores.nome, Offset(x, y), Offset(x + w, y), traco, StrokeCap.Square)
    drawLine(cores.nome, Offset(x, y - d), Offset(x, y), traco, StrokeCap.Square)
    drawLine(cores.nome, Offset(x + w, y - d), Offset(x + w, y), traco, StrokeCap.Square)
    drawText(texto, cores.nome, Offset(x + folga, y - d - texto.size.height))
}

/**
 * O texto com uma borda em volta, para ler sobre qualquer cor do mapa. O Fill
 * vai escrito: no Android, sem ele, a letra sai com o traço grosso da borda,
 * que ficou no pincel do texto, e o nome vira um borrão.
 */
internal fun DrawScope.comContorno(texto: TextLayoutResult, canto: Offset, letra: Color, borda: Color) {
    drawText(texto, borda, canto, alpha = 1f, drawStyle = Stroke(3.dp.toPx(), join = StrokeJoin.Round))
    drawText(texto, letra, canto, alpha = 1f, drawStyle = Fill)
}

// ── a tela ────────────────────────────────────────────────────────────────

/** O título da visão: "média das cinco últimas safras (2021 a 2025)" ou "safra 2019". */
@Composable
private fun periodo(s: SafrasDoEstado, v: VisaoDoMapa): String = when {
    v.camada == Camada.TENDENCIA -> stringResource(R.string.mapa_periodo_tendencia, s.ultima - SAFRAS_DA_TENDENCIA + 1, s.ultima)
    v.safra == null -> stringResource(R.string.mapa_periodo_media, s.janela.first, s.janela.last)
    else -> stringResource(R.string.mapa_periodo_safra, v.safra)
}

@Composable
private fun tituloDaCamada(c: Camada): String = stringResource(when (c) {
    Camada.PRODUTIVIDADE -> R.string.mapa_titulo_produtividade
    Camada.AREA -> R.string.mapa_titulo_area
    Camada.TENDENCIA -> R.string.mapa_titulo_tendencia
})

/** O valor com a unidade da camada; a tendência, com o sinal. */
@Composable
private fun comUnidade(c: Camada, v: Double): String = when (c) {
    Camada.PRODUTIVIDADE -> stringResource(R.string.mapa_kg_ha, milhar(v))
    Camada.AREA -> stringResource(R.string.mapa_ha, hectares(v))
    Camada.TENDENCIA -> stringResource(R.string.mapa_kg_ano, comSinal(v))
}

internal fun comSinal(v: Double): String = (if (v.roundToInt() > 0) "+" else if (v.roundToInt() < 0) "−" else "") + milhar(abs(v))

/** Hectares inteiros; abaixo de 1, "menos de 1". */
private fun hectares(v: Double): String = if (v < 0.5) "<1" else milhar(v)

/**
 * As peças da aba, uma por item da lista da tela: camadas, mapa com a legenda,
 * município em foco, safras, evolução e a lista de municípios.
 */
fun LazyListScope.itensDoMapa(
    dados: DadosDoMapa?,
    estado: EstadoDoMapa,
    estadoDoApp: EstadoDoApp,
    escolhido: String?,
    escuro: Boolean,
    altura: Dp,
    procurandoPosicao: Boolean,
    aoPedirPosicao: () -> Unit,
    aoVerNoMapa: () -> Unit,
    aoAbrirPrevisao: (String) -> Unit,
) {
    if (dados == null) {
        item { Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        return
    }
    val safras = dados.safras
    val doApp = safras.porNome(escolhido)?.cod
    val foco = estado.foco ?: doApp

    item(key = "mapa") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SeletorDeCamada(estado)
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(Modifier.fillMaxWidth().height(altura)) {
                    MapaDesenhado(dados, estado, foco, descricaoDoMapa(dados, estado, estadoDoApp, foco), escuro, Modifier.fillMaxSize()) { m ->
                        if (m != null) estado.foco = m.cod
                    }
                    BotoesDoMapa(estado, procurandoPosicao, aoPedirPosicao, Modifier.align(Alignment.BottomEnd).padding(4.dp))
                }
                LinhaDoFoco(dados, estado, foco)
                // As safras logo embaixo do mapa: quem passa os anos olha para ele, não para a legenda.
                if (estado.visao.camada != Camada.TENDENCIA) SafrasDoMapa(safras, estado, Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp))
                LegendaDoMapa(safras, estado.visao, escuro)
            }
        }
    }
    if (foco != null) item(key = "foco") { MunicipioEmFoco(dados, estado, foco, doApp, aoAbrirPrevisao) }
    foco?.let { cod -> safras.porCodigo[cod] }?.let { m ->
        item(key = "evolucao") { EvolucaoDoMunicipio(safras, m, estado.visao.safra) }
    }
    item(key = "lista") {
        OutlinedButton(onClick = { estado.emLista = !estado.emLista }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Icon(if (estado.emLista) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(if (estado.emLista) R.string.mapa_esconder_lista else R.string.mapa_ver_lista))
        }
    }
    if (estado.emLista) listaDoMapa(dados, estado, foco, aoVerNoMapa)
    item(key = "fontes") {
        Text(stringResource(R.string.mapa_fontes, safras.ultimaArea), fontSize = 12.sp, lineHeight = 16.sp,
             color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SeletorDeCamada(estado: EstadoDoMapa) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        listOf(Camada.PRODUTIVIDADE to R.string.mapa_camada_produtividade, Camada.AREA to R.string.mapa_camada_area,
               Camada.TENDENCIA to R.string.mapa_camada_tendencia).forEach { (c, rotulo) ->
            FilterChip(
                selected = estado.visao.camada == c,
                onClick = {
                    estado.tocando = false
                    estado.visao = VisaoDoMapa(c, estado.visao.safra.takeIf { c != Camada.TENDENCIA })
                },
                label = { Text(stringResource(rotulo), maxLines = 1) },
                modifier = Modifier.heightIn(min = 48.dp)
            )
        }
    }
}

@Composable
private fun BotoesDoMapa(estado: EstadoDoMapa, procurando: Boolean, aoPedirPosicao: () -> Unit, modifier: Modifier) {
    // Derivados: o dedo que amplia muda o zoom a cada quadro, e os botões só mudam nas pontas.
    val ampliado by remember(estado) { derivedStateOf { estado.zoom > 1.01f } }
    val noMaximo by remember(estado) { derivedStateOf { estado.zoom > ZOOM_MAXIMO * 0.99f } }
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp, modifier = modifier) {
        Row {
            BotaoDoMapa(Icons.Filled.Add, R.string.mapa_aproximar, !noMaximo) { estado.aproxima(1.7f) }
            BotaoDoMapa(Icons.Filled.Remove, R.string.mapa_afastar, ampliado) { estado.aproxima(1 / 1.7f) }
            BotaoDoMapa(Icons.Filled.ZoomOutMap, R.string.mapa_enquadrar, ampliado) { estado.enquadra() }
            if (procurando) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else BotaoDoMapa(Icons.Filled.MyLocation, R.string.mapa_onde_estou, true, aoPedirPosicao)
        }
    }
}

@Composable
private fun BotaoDoMapa(icone: ImageVector, rotulo: Int, ligado: Boolean, aoTocar: () -> Unit) {
    IconButton(onClick = aoTocar, enabled = ligado, modifier = Modifier.size(48.dp)) {
        Icon(icone, contentDescription = stringResource(rotulo), modifier = Modifier.size(22.dp))
    }
}

/** A legenda da camada: a barra de cores, ou os círculos da área, com o período. */
@Composable
fun LegendaDoMapa(safras: SafrasDoEstado, visao: VisaoDoMapa, escuro: Boolean) {
    val cores = remember(escuro) { CoresDoMapa(escuro) }
    val escala = remember(safras, visao.camada, visao.safra == null) { safras.escala(visao) }
    val titulo = tituloDaCamada(visao.camada)
    val quando = periodo(safras, visao)
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp).semantics(mergeDescendants = true) {},
           verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(titulo, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Text(quando, fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (escala != null) {
            Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))
                    .background(Brush.horizontalGradient(escala.cores.map { Color(it) })))
            val tendencia = visao.camada == Camada.TENDENCIA
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                // Inteiros cortados, e não arredondados, como na legenda do servidor.
                val meio = (escala.min + escala.max) / 2
                listOf(escala.min, meio, escala.max).forEachIndexed { i, v ->
                    val n = if (tendencia) comSinal(v) else milhar(v.toInt().toDouble())
                    Text(when {
                        i == 0 && escala.abaixo -> "≤ $n"
                        i == 2 && escala.acima -> "≥ $n"
                        else -> n
                    }, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        } else {
            val maior = safras.maiorArea(visao.safra)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())) {
                listOf(0.04, 0.3, 1.0).map { arredondaBonito(maior * it) }.distinct().forEach { ha ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val r = (raioDoServidor(ha, maior) * 1.35).dp
                        Canvas(Modifier.size(r * 2)) { drawCircle(cores.circulo.copy(alpha = 0.72f)) }
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.mapa_ha, milhar(ha)), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        Row {
            Box(Modifier.padding(top = 2.dp).size(12.dp).clip(RoundedCornerShape(3.dp)).background(cores.semDado))
            Spacer(Modifier.width(6.dp))
            Text(if (visao.camada == Camada.TENDENCIA) resumoDaTendencia(safras) else stringResource(R.string.mapa_sem_dado),
                 fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** 43.187 vira 40.000: um número fácil para a legenda do círculo. */
internal fun arredondaBonito(v: Double): Double {
    if (v <= 0) return 0.0
    val base = Math.pow(10.0, kotlin.math.floor(kotlin.math.log10(v)))
    return kotlin.math.floor(v / base) * base
}

@Composable
private fun resumoDaTendencia(s: SafrasDoEstado): String {
    val t = remember(s) { s.municipios.map { s.tendencia(it) } }
    return stringResource(R.string.mapa_tendencia_resumo, t.count { it?.clara == true && it.kgPorAno > 0 },
                          t.count { it?.clara == true && it.kgPorAno < 0 }, t.count { it != null && !it.clara }, t.count { it == null })
}

/** O que o leitor de tela diz do desenho; os números de cada município estão na lista, abaixo. */
@Composable
private fun descricaoDoMapa(dados: DadosDoMapa, estado: EstadoDoMapa, app: EstadoDoApp, foco: Long?): String {
    val s = dados.safras; val v = estado.visao
    val valores = remember(s, v) { s.valores(v) }
    val base = stringResource(R.string.mapa_descricao, tituloDaCamada(v.camada), periodo(s, v), app.de, app.nome)
    val destaque = dados.geometria.porCodigo[foco]?.let { m ->
        " " + stringResource(R.string.mapa_destaque, m.nome, valorOuMotivo(s, v, s.porCodigo[m.cod], valores[m.cod]))
    }.orEmpty()
    val extremos = if (valores.size < 2) "" else {
        val maior = valores.maxBy { it.value }; val menor = valores.minBy { it.value }
        " " + stringResource(R.string.mapa_extremos, s.porCodigo.getValue(maior.key).nome, comUnidade(v.camada, maior.value),
                             s.porCodigo.getValue(menor.key).nome, comUnidade(v.camada, menor.value))
    }
    return base + destaque + extremos
}

/**
 * Por que um município não tem a média. Em dois deles (Pau D'Arco e Porto
 * Estrela) o IBGE tem safras na janela, mas o satélite não viu área de soja,
 * e a média, a mesma do servidor, só usa as safras com área.
 */
@Composable
private fun semMedia(s: SafrasDoEstado, m: SerieDoMunicipio): String =
    stringResource(if (s.janela.any { !s.kgEm(m, it).isNaN() }) R.string.mapa_sem_area else R.string.mapa_sem_valor)

/** O valor com a unidade ou, sem ele, o motivo. */
@Composable
private fun valorOuMotivo(s: SafrasDoEstado, v: VisaoDoMapa, m: SerieDoMunicipio?, valor: Double?): String = when {
    valor != null -> comUnidade(v.camada, valor)
    m == null -> stringResource(R.string.mapa_sem_valor)
    v.camada != Camada.TENDENCIA -> if (v.safra == null) semMedia(s, m) else stringResource(R.string.mapa_sem_valor)
    s.tendencia(m) == null -> stringResource(R.string.mapa_tendencia_poucas)
    else -> stringResource(R.string.mapa_tendencia_incerta)
}

/** Colado ao mapa: quem toca num município vê o valor dele na hora, sem descer a página até o quadro. */
@Composable
private fun LinhaDoFoco(dados: DadosDoMapa, estado: EstadoDoMapa, foco: Long?) {
    val s = dados.safras; val v = estado.visao
    val valores = remember(s, v) { s.valores(v) }
    val noMapa = dados.geometria.porCodigo[foco]
    val m = s.porCodigo[foco]
    // Passando as safras sozinho, o leitor de tela falaria um número por segundo.
    val anuncia = !estado.tocando
    val fundo = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 4.dp)
        .semantics(mergeDescendants = true) { if (anuncia) liveRegion = LiveRegionMode.Polite }
    if (noMapa == null) {
        Text(stringResource(R.string.mapa_toque), fontSize = 14.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = fundo)
        return
    }
    val valor = valorOuMotivo(s, v, m, valores[noMapa.cod])
    @Composable fun nome(modifier: Modifier) = Text(m?.nome ?: noMapa.nome, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface, modifier = modifier)
    @Composable fun numero(lado: TextAlign) = Text(valor, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold,
                                                   textAlign = lado, color = MaterialTheme.colorScheme.onSurface)
    // Com a letra grande, um embaixo do outro: lado a lado quebravam no meio da palavra.
    if (LocalDensity.current.fontScale > 1.3f) Column(fundo) { nome(Modifier); numero(TextAlign.Start) }
    else Row(fundo) { nome(Modifier.weight(1f)); Spacer(Modifier.width(8.dp)); numero(TextAlign.End) }
}

/** O município tocado (ou o escolhido no aplicativo), com os números das três camadas. */
@Composable
fun MunicipioEmFoco(dados: DadosDoMapa, estado: EstadoDoMapa, foco: Long, doApp: Long?, aoAbrirPrevisao: (String) -> Unit) {
    val s = dados.safras
    val noMapa = dados.geometria.porCodigo[foco] ?: return
    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
         modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val m = s.porCodigo[foco]
            Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(m?.nome ?: noMapa.nome, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                     color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.semantics { heading() })
                if (foco == doApp) Text(stringResource(R.string.mapa_seu_municipio), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                if (m == null) {
                    Text(stringResource(R.string.mapa_fora_da_base), fontSize = 14.sp, lineHeight = 20.sp,
                         color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else LinhasDoMunicipio(s, m, estado.visao.safra)
            }
            if (m != null) Button(onClick = { aoAbrirPrevisao(m.nome) }, modifier = Modifier.padding(top = 6.dp).heightIn(min = 48.dp)) {
                Icon(Icons.Filled.BarChart, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(if (foco == doApp) R.string.mapa_ver_previsao else R.string.mapa_escolher_previsao))
            }
        }
    }
}

@Composable
private fun LinhasDoMunicipio(s: SafrasDoEstado, m: SerieDoMunicipio, safra: Int?) {
    // Com a letra grande, lado a lado os dois quebravam no meio da palavra.
    val empilha = LocalDensity.current.fontScale > 1.3f
    @Composable fun linha(rotulo: String, valor: String) = if (empilha) Column(Modifier.padding(top = 4.dp)) {
        Text(rotulo, fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(valor, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
    } else Row(Modifier.fillMaxWidth()) {
        Text(rotulo, fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.8f))
        Spacer(Modifier.width(8.dp))
        Text(valor, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End,
             color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1.2f))
    }
    val nada = stringResource(R.string.mapa_sem_valor)
    @Composable fun kg(v: Double) = stringResource(R.string.mapa_kg_sacas, milhar(v), String.format(LOCAL_NUMEROS, "%.1f", v / 60))
    if (safra != null) {
        linha(stringResource(R.string.mapa_linha_safra, safra), s.kgEm(m, safra).let { if (it.isNaN()) nada else kg(it) })
        if (safra <= s.ultimaArea) linha(stringResource(R.string.mapa_linha_area, safra),
                                         s.haEm(m, safra).let { if (it.isNaN()) nada else stringResource(R.string.mapa_ha, hectares(it)) })
        return
    }
    val media = s.media(m)
    linha(stringResource(R.string.mapa_linha_media), media?.let { kg(it.kg) } ?: semMedia(s, m))
    s.ultimaCom(m)?.let { linha(stringResource(R.string.mapa_linha_ultima, it), kg(s.kgEm(m, it))) }
    linha(stringResource(R.string.mapa_linha_area_media), media?.let { stringResource(R.string.mapa_ha, hectares(it.ha)) } ?: semMedia(s, m))
    val t = s.tendencia(m)
    linha(stringResource(R.string.mapa_linha_tendencia), when {
        t == null -> stringResource(R.string.mapa_tendencia_poucas)
        t.clara -> stringResource(R.string.mapa_kg_ano, comSinal(t.kgPorAno))
        else -> stringResource(R.string.mapa_tendencia_incerta)
    })
}

/** A média das cinco últimas ou uma safra de cada vez, com a régua dos anos e o botão que os passa sozinho. */
@Composable
fun SafrasDoMapa(s: SafrasDoEstado, estado: EstadoDoMapa, modifier: Modifier = Modifier) {
    val anos = s.safrasDa(estado.visao.camada)
    val safra = estado.visao.safra?.coerceIn(anos)
    LaunchedEffect(estado.visao.camada) { if (safra != estado.visao.safra) estado.visao = estado.visao.copy(safra = safra) }
    LaunchedEffect(estado.tocando) {
        if (!estado.tocando) return@LaunchedEffect
        var ano = estado.visao.safra?.takeIf { it < anos.last } ?: (anos.first - 1)
        while (ano < anos.last) {
            ano++
            estado.visao = estado.visao.copy(safra = ano)
            kotlinx.coroutines.delay(900)
        }
        estado.tocando = false
    }
    Column(modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            FilterChip(selected = safra == null, onClick = { estado.tocando = false; estado.visao = estado.visao.copy(safra = null) },
                       label = { Text(stringResource(R.string.mapa_media_cinco), maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp))
            FilterChip(selected = safra != null, onClick = { if (safra == null) estado.visao = estado.visao.copy(safra = anos.last) },
                       label = { Text(stringResource(R.string.mapa_safra_a_safra), maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp))
        }
        if (safra != null) Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { estado.tocando = !estado.tocando }, modifier = Modifier.size(48.dp)) {
                Icon(if (estado.tocando) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                     contentDescription = stringResource(if (estado.tocando) R.string.mapa_parar else R.string.mapa_passar_anos))
            }
            val dita = stringResource(R.string.mapa_periodo_safra, safra)
            val rotulo = stringResource(R.string.mapa_escolher_safra)
            Slider(
                value = safra.toFloat(),
                onValueChange = { estado.tocando = false; estado.visao = estado.visao.copy(safra = it.roundToInt()) },
                valueRange = anos.first.toFloat()..anos.last.toFloat(),
                steps = anos.last - anos.first - 1,
                modifier = Modifier.weight(1f).semantics { stateDescription = dita; contentDescription = rotulo }
            )
            Spacer(Modifier.width(8.dp))
            Text("$safra", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** A produtividade do município safra a safra, do IBGE; os anos sem dado ficam em branco. */
@Composable
fun EvolucaoDoMunicipio(s: SafrasDoEstado, m: SerieDoMunicipio, safra: Int?) {
    val pontos = remember(s, m) { (s.primeira..s.ultima).mapNotNull { a -> s.kgEm(m, a).takeIf { !it.isNaN() }?.let { a to it } } }
    if (pontos.isEmpty()) return
    val cor = MaterialTheme.colorScheme.primary
    val grade = MaterialTheme.colorScheme.outlineVariant
    val texto = MaterialTheme.colorScheme.onSurfaceVariant
    val forte = MaterialTheme.colorScheme.onSurface
    val fundo = MaterialTheme.colorScheme.surface
    val medidor = rememberTextMeasurer()
    val (anoMenor, menor) = pontos.minBy { it.second }; val (anoMaior, maior) = pontos.maxBy { it.second }
    val descricao = stringResource(R.string.mapa_evolucao_descricao, m.nome, pontos.first().first, pontos.last().first,
                                   milhar(menor), anoMenor, milhar(maior), anoMaior, milhar(pontos.last().second), pontos.last().first)
    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = fundo), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text(stringResource(R.string.mapa_evolucao_titulo, m.nome), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                 color = forte, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.mapa_evolucao_nota), fontSize = 12.sp, color = texto)
            val alturaTexto = with(LocalDensity.current) { 12.sp.toDp() }
            Canvas(Modifier.fillMaxWidth().padding(top = 10.dp).height(110.dp + alturaTexto * 2).semantics { contentDescription = descricao }) {
                val estilo = TextStyle(fontSize = 11.sp, color = texto)
                val passo = if (maior - menor > 2000) 1000.0 else 500.0
                val baixo = kotlin.math.floor(menor / passo) * passo
                val alto = max(baixo + passo, kotlin.math.ceil(maior / passo) * passo)
                val eixo = medidor.measure(milhar(alto), estilo)
                val esquerda = eixo.size.width + 8.dp.toPx()
                val base = size.height - eixo.size.height - 4.dp.toPx(); val topo = eixo.size.height / 2f
                val direita = size.width - 8.dp.toPx()
                fun x(ano: Int) = esquerda + 6.dp.toPx() + (direita - esquerda - 6.dp.toPx()) * (ano - s.primeira) / (s.ultima - s.primeira)
                fun y(v: Double) = (base - (base - topo) * (v - baixo) / (alto - baixo)).toFloat()
                var g = baixo
                while (g <= alto + 1) {
                    drawLine(grade, Offset(esquerda, y(g)), Offset(size.width, y(g)), 1.dp.toPx())
                    val t = medidor.measure(milhar(g), estilo)
                    drawText(t, topLeft = Offset(eixo.size.width - t.size.width.toFloat(), y(g) - t.size.height / 2f))
                    g += passo
                }
                listOf(s.primeira, (s.primeira + s.ultima) / 2, s.ultima).forEach { a ->
                    val t = medidor.measure("$a", estilo)
                    drawText(t, topLeft = Offset((x(a) - t.size.width / 2f).coerceAtMost(size.width - t.size.width), base + 4.dp.toPx()))
                }
                // A linha só liga safras seguidas: um buraco na série fica sendo um buraco.
                pontos.zipWithNext { (a1, v1), (a2, v2) ->
                    if (a2 == a1 + 1) drawLine(cor, Offset(x(a1), y(v1)), Offset(x(a2), y(v2)), 2.dp.toPx(), StrokeCap.Round)
                }
                pontos.forEach { (a, v) ->
                    val escolhido = a == safra || (safra == null && a == pontos.last().first)
                    drawCircle(fundo, (if (escolhido) 7 else 4).dp.toPx(), Offset(x(a), y(v)))
                    drawCircle(cor, (if (escolhido) 5.5f else 2.5f).dp.toPx(), Offset(x(a), y(v)))
                }
            }
        }
    }
}

/** Os municípios da camada, do maior para o menor; quem não tem dado vem no fim. Toca e o mapa vai até ele. */
private fun LazyListScope.listaDoMapa(dados: DadosDoMapa, estado: EstadoDoMapa, foco: Long?, aoVerNoMapa: () -> Unit) {
    val s = dados.safras
    val v = estado.visao
    val valores = s.valores(v)
    val (com, sem) = s.municipios.partition { it.cod in valores }
    val ordem = com.sortedByDescending { valores.getValue(it.cod) } + sem.sortedBy { semAcento(it.nome) }
    item(key = "titulo_lista") {
        Text("${tituloDaCamada(v.camada)}: ${periodo(s, v)}", fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold,
             color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.semantics { heading() })
    }
    items(ordem, key = { it.cod }) { m ->
        val valor = valores[m.cod]
        val escala = remember(s, v.camada, v.safra == null) { s.escala(v) }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                .background(if (m.cod == foco) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.mapa_ver_no_mapa)) {
                    estado.foco = m.cod
                    dados.geometria.porCodigo[m.cod]?.let { estado.vaiPara(it) }
                    aoVerNoMapa()
                }
                .heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(m.nome, fontSize = 15.sp, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f),
                 fontWeight = if (m.cod == foco) FontWeight.Bold else FontWeight.Normal)
            Spacer(Modifier.width(8.dp))
            Text(valorOuMotivo(s, v, m, valor), fontSize = 14.sp, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (valor != null && escala != null) {
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(14.dp).clip(CircleShape).background(Color(escala.cor(valor))))
            }
        }
    }
}
