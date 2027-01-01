package com.agrointeligencia.app

import com.google.gson.stream.JsonReader
import java.io.Reader
import java.io.StringReader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tan

// ── O MAPA, SEM A TELA ────────────────────────────────────────────────────
//
// Até a 2.12.0 o mapa era uma página do servidor aberta numa WebView, e sem
// internet a aba só avisava. Agora os dados vão dentro do aplicativo, em
// assets/mapa/ (gera_mapa_offline.py os monta a partir de pesquisa/dados):
// limites.json, a geometria, e safras.json, a produtividade do IBGE e a área de
// soja do MapBiomas por município e safra. Aqui ficam a leitura desses
// arquivos e as contas; o desenho e a tela estão em Mapa.kt.
//
// A média das cinco últimas safras, a cor e o tamanho do círculo são os mesmos
// que o servidor calcula em /api/mapa/render (MapaCalculoTest compara os 378
// municípios).

internal const val FORMATO_DO_MAPA = 1

/** Retângulo em coordenadas do mapa: x cresce para o leste e y, para o sul. */
data class Caixa(val x0: Float, val y0: Float, val x1: Float, val y1: Float) {
    val largura get() = x1 - x0
    val altura get() = y1 - y0
    val cx get() = (x0 + x1) / 2
    val cy get() = (y0 + y1) / 2
    fun tem(x: Float, y: Float) = x in x0..x1 && y in y0..y1
}

/** Longitude e latitude na projeção de Mercator, a dos mapas da web e a do mapa do servidor, em graus. */
fun mapaX(lon: Double): Float = lon.toFloat()
fun mapaY(lat: Double): Float = (-Math.toDegrees(ln(tan(PI / 4 + Math.toRadians(lat) / 2)))).toFloat()
fun latitudeDoMapa(y: Float): Double = 90 - 2 * Math.toDegrees(kotlin.math.atan(kotlin.math.exp(Math.toRadians(y.toDouble()))))

/** Os pontos de uma linha ou de um anel, x e y alternados. */
private fun caixaDe(linhas: List<FloatArray>): Caixa {
    var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
    for (l in linhas) for (i in l.indices step 2) {
        x0 = min(x0, l[i]); x1 = max(x1, l[i]); y0 = min(y0, l[i + 1]); y1 = max(y1, l[i + 1])
    }
    return Caixa(x0, y0, x1, y1)
}

/** Um município do estado, com ou sem soja na base: [aneis] fechados, de fora e de dentro (regra par ou ímpar). */
class MunicipioNoMapa(val cod: Long, val nome: String, val aneis: List<FloatArray>) {
    val caixa: Caixa = caixaDe(aneis)
    /** Onde escrever o nome: o centro do anel maior ou, se ele cair fora (município em forma de C), o da caixa. */
    val rotuloX: Float
    val rotuloY: Float

    init {
        var melhor = 0.0; var rx = caixa.cx; var ry = caixa.cy
        for (a in aneis) {
            var area = 0.0; var sx = 0.0; var sy = 0.0
            val x0 = a[0].toDouble(); val y0 = a[1].toDouble()
            for (i in 0 until a.size - 2 step 2) {
                val x1 = a[i] - x0; val y1 = a[i + 1] - y0; val x2 = a[i + 2] - x0; val y2 = a[i + 3] - y0
                val c = x1 * y2 - x2 * y1
                area += c; sx += (x1 + x2) * c; sy += (y1 + y2) * c
            }
            if (abs(area) > melhor) {
                melhor = abs(area)
                rx = (x0 + sx / (3 * area)).toFloat(); ry = (y0 + sy / (3 * area)).toFloat()
            }
        }
        if (!contem(rx, ry)) { rx = caixa.cx; ry = caixa.cy }
        rotuloX = rx; rotuloY = ry
    }

    fun contem(x: Float, y: Float): Boolean {
        if (!caixa.tem(x, y)) return false
        var d = false
        for (a in aneis) for (i in 0 until a.size - 2 step 2) {
            val y1 = a[i + 1]; val y2 = a[i + 3]
            if ((y1 > y) != (y2 > y) && x < (a[i + 2] - a[i]) * (y - y1) / (y2 - y1) + a[i]) d = !d
        }
        return d
    }
}

/** A geometria de um estado: municípios, contorno (divisa com ninguém), divisas entre municípios e rios. */
class GeometriaDoEstado(
    val uf: String,
    val municipios: List<MunicipioNoMapa>,
    val contorno: List<FloatArray>,
    val divisas: List<FloatArray>,
    val rios: List<FloatArray>,
) {
    val caixa: Caixa = caixaDe(contorno)
    val porCodigo: Map<Long, MunicipioNoMapa> = municipios.associateBy { it.cod }
    fun municipioEm(x: Float, y: Float): MunicipioNoMapa? = municipios.firstOrNull { it.contem(x, y) }

    /**
     * O município da posição do celular. Os limites são simplificados e passam a
     * um ou dois quilômetros dos de verdade: na beira do rio ou da divisa, o
     * ponto pode cair fora do estado, e aí vale o município a até uns 3 km.
     */
    fun municipioPerto(x: Float, y: Float): MunicipioNoMapa? {
        municipioEm(x, y)?.let { return it }
        for (raio in listOf(0.01f, 0.02f, 0.03f)) for (k in 0 until 8) {
            val a = k * PI / 4
            municipioEm(x + raio * cos(a).toFloat(), y + raio * kotlin.math.sin(a).toFloat())?.let { return it }
        }
        return null
    }
}

/** Um município da base: a sede e, da safra [SafrasDoEstado.primeira] em diante, kg/ha e hectares (NaN sem dado). */
class SerieDoMunicipio(val cod: Long, val nome: String, val lat: Double, val lon: Double,
                       val kg: DoubleArray, val ha: DoubleArray)

class SafrasDoEstado(
    val uf: String,
    val primeira: Int,
    /** A última safra que o IBGE publicou. */
    val ultima: Int,
    /** A última da base do modelo, de onde o servidor conta as cinco da média. */
    val ultimaDaBase: Int,
    /** A última com área própria: a mais nova repete a do MapBiomas do ano anterior. */
    val ultimaArea: Int,
    val municipios: List<SerieDoMunicipio>,
) {
    val porCodigo: Map<Long, SerieDoMunicipio> = municipios.associateBy { it.cod }
    fun porNome(nome: String?): SerieDoMunicipio? = municipios.firstOrNull { it.nome == nome }
    /** O intervalo da média das cinco últimas safras. */
    val janela: IntRange get() = (ultimaDaBase - 4)..ultimaDaBase
}

// ── leitura dos arquivos ──────────────────────────────────────────────────

/** O "encoded polyline" do Google com três casas, já na projeção do mapa. */
internal fun lePolilinha(s: String): FloatArray {
    val saida = FloatArray(s.length + 2)
    var n = 0; var i = 0; var lat = 0; var lon = 0
    fun proximo(): Int {
        var v = 0; var desloca = 0
        while (true) {
            val b = s[i++].code - 63
            v = v or ((b and 0x1F) shl desloca)
            if (b < 0x20) break
            desloca += 5
        }
        return if (v and 1 != 0) (v shr 1).inv() else v shr 1
    }
    while (i < s.length) {
        lat += proximo(); lon += proximo()
        saida[n++] = mapaX(lon / 1000.0); saida[n++] = mapaY(lat / 1000.0)
    }
    return saida.copyOf(n)
}

private fun JsonReader.textos(): List<String> = buildList { beginArray(); while (hasNext()) add(nextString()); endArray() }

/** Percorre {"formato":1,"estados":{"PA":{…}}} e entrega cada estado a [le], que consome o objeto dele. */
private fun percorreEstados(leitor: Reader, uf: String?, le: (JsonReader, String) -> Unit) {
    JsonReader(leitor).use { j ->
        j.beginObject()
        var formato = 0
        while (j.hasNext()) when (j.nextName()) {
            "formato" -> { formato = j.nextInt(); require(formato == FORMATO_DO_MAPA) { "formato $formato" } }
            "estados" -> {
                require(formato == FORMATO_DO_MAPA) { "sem formato" }
                j.beginObject()
                while (j.hasNext()) { val sigla = j.nextName(); if (uf == null || sigla == uf) le(j, sigla) else j.skipValue() }
                j.endObject()
            }
            else -> j.skipValue()
        }
        j.endObject()
    }
}

/** A geometria do estado em limites.json; nula se o arquivo não o tiver. */
fun leLimites(leitor: Reader, uf: String): GeometriaDoEstado? {
    var saida: GeometriaDoEstado? = null
    percorreEstados(leitor, uf) { j, _ ->
        var arcos = emptyList<FloatArray>()
        var rios = emptyList<FloatArray>()
        val refs = mutableListOf<Triple<Long, String, List<IntArray>>>()
        j.beginObject()
        while (j.hasNext()) when (j.nextName()) {
            "arcos" -> arcos = j.textos().map(::lePolilinha)
            "rios" -> rios = j.textos().map(::lePolilinha)
            "municipios" -> {
                j.beginArray()
                while (j.hasNext()) {
                    var cod = 0L; var nome = ""; val aneis = mutableListOf<IntArray>()
                    j.beginObject()
                    while (j.hasNext()) when (j.nextName()) {
                        "c" -> cod = j.nextLong()
                        "n" -> nome = j.nextString()
                        "a" -> {
                            j.beginArray()
                            while (j.hasNext()) {
                                val r = mutableListOf<Int>()
                                j.beginArray(); while (j.hasNext()) r += j.nextInt(); j.endArray()
                                aneis += r.toIntArray()
                            }
                            j.endArray()
                        }
                        else -> j.skipValue()
                    }
                    j.endObject()
                    refs += Triple(cod, nome, aneis)
                }
                j.endArray()
            }
            else -> j.skipValue()
        }
        j.endObject()
        val usos = IntArray(arcos.size)
        val municipios = refs.map { (cod, nome, aneis) ->
            MunicipioNoMapa(cod, nome, aneis.map { arcosDoAnel ->
                arcosDoAnel.forEach { usos[if (it >= 0) it else it.inv()]++ }
                juntaArcos(arcosDoAnel, arcos)
            })
        }
        saida = GeometriaDoEstado(uf, municipios, arcos.filterIndexed { i, _ -> usos[i] == 1 },
                                  arcos.filterIndexed { i, _ -> usos[i] > 1 }, rios)
    }
    return saida
}

/** O anel a partir dos arcos: n é o arco n; ~n, o mesmo arco ao contrário. O ponto do encontro entra uma vez. */
private fun juntaArcos(refs: IntArray, arcos: List<FloatArray>): FloatArray {
    val saida = FloatArray(refs.sumOf { arcos[if (it >= 0) it else it.inv()].size })
    var n = 0
    for (r in refs) {
        val a = arcos[if (r >= 0) r else r.inv()]
        val pontos = a.size / 2
        for (k in (if (n == 0) 0 else 1) until pontos) {
            val i = (if (r >= 0) k else pontos - 1 - k) * 2
            saida[n++] = a[i]; saida[n++] = a[i + 1]
        }
    }
    return saida.copyOf(n)
}

private fun leSerie(s: String, n: Int): DoubleArray {
    val partes = s.split(' ')
    require(partes.size == n) { "série com ${partes.size} safras em vez de $n" }
    return DoubleArray(n) { if (partes[it] == "-") Double.NaN else partes[it].toDouble() }
}

/** As safras de cada estado em safras.json (ou só do estado [uf]). Arquivo fora do esperado lança exceção. */
fun leSafras(leitor: Reader, uf: String? = null): Map<String, SafrasDoEstado> {
    val saida = linkedMapOf<String, SafrasDoEstado>()
    percorreEstados(leitor, uf) { j, sigla ->
        var primeira = 0; var ultima = 0; var base = 0; var area = 0
        val municipios = mutableListOf<SerieDoMunicipio>()
        j.beginObject()
        while (j.hasNext()) when (j.nextName()) {
            "primeira" -> primeira = j.nextInt()
            "ultima" -> ultima = j.nextInt()
            "ultima_da_base" -> base = j.nextInt()
            "ultima_area" -> area = j.nextInt()
            "municipios" -> {
                require(primeira in 1970..ultima && base in primeira..ultima && area in primeira..base) { "safras de $sigla" }
                val n = ultima - primeira + 1
                j.beginArray()
                while (j.hasNext()) {
                    var cod = 0L; var nome = ""; var lat = 0.0; var lon = 0.0; var kg = ""; var ha = ""
                    j.beginObject()
                    while (j.hasNext()) when (j.nextName()) {
                        "c" -> cod = j.nextLong()
                        "n" -> nome = j.nextString()
                        "lat" -> lat = j.nextDouble()
                        "lon" -> lon = j.nextDouble()
                        "kg" -> kg = j.nextString()
                        "ha" -> ha = j.nextString()
                        else -> j.skipValue()
                    }
                    j.endObject()
                    municipios += SerieDoMunicipio(cod, nome, lat, lon, leSerie(kg, n), leSerie(ha, n))
                }
                j.endArray()
            }
            else -> j.skipValue()
        }
        j.endObject()
        saida[sigla] = SafrasDoEstado(sigla, primeira, ultima, base, area, municipios)
    }
    return saida
}

/**
 * Se o safras.json baixado (AtualizaMapa.kt) pode ficar no lugar do que veio no
 * aplicativo: os mesmos estados, nenhum atrás no tempo, só municípios que o
 * mapa conhece, quase todos os que já havia e números possíveis.
 */
fun safrasServem(novas: Map<String, SafrasDoEstado>, embutidas: Map<String, SafrasDoEstado>): Boolean =
    novas.keys == embutidas.keys && embutidas.all { (uf, e) ->
        val n = novas.getValue(uf)
        n.ultima >= e.ultima && n.ultima <= e.ultima + 30 && n.primeira == e.primeira && n.ultimaDaBase >= e.ultimaDaBase &&
            n.municipios.size >= e.municipios.size * 0.9 && n.municipios.size <= 300 &&
            n.municipios.all { m ->
                m.cod / 100_000 == e.municipios.first().cod / 100_000 && m.nome.length in 2..60 &&
                    m.lat in -35.0..6.0 && m.lon in -75.0..-34.0 &&
                    m.kg.all { it.isNaN() || it in 50.0..12_000.0 } && m.ha.all { it.isNaN() || it in 0.0..3_000_000.0 }
            }
    }

fun leSafrasOuNada(texto: String): Map<String, SafrasDoEstado>? =
    runCatching { leSafras(StringReader(texto)) }.getOrNull()?.takeIf { it.isNotEmpty() }

// ── as contas ─────────────────────────────────────────────────────────────

fun SafrasDoEstado.kgEm(m: SerieDoMunicipio, ano: Int): Double = m.kg.getOrElse(ano - primeira) { Double.NaN }
fun SafrasDoEstado.haEm(m: SerieDoMunicipio, ano: Int): Double = m.ha.getOrElse(ano - primeira) { Double.NaN }

/** A última safra com produtividade publicada, ou nula. */
fun SafrasDoEstado.ultimaCom(m: SerieDoMunicipio): Int? = (ultima downTo primeira).firstOrNull { !kgEm(m, it).isNaN() }

data class MediaRecente(val kg: Double, val ha: Double, val safras: Int)

/**
 * A média das cinco últimas safras como o servidor a faz: só entram as que
 * estão na base do modelo, que são as que têm área; nula se não houver nenhuma.
 */
fun SafrasDoEstado.media(m: SerieDoMunicipio): MediaRecente? {
    var kg = 0.0; var ha = 0.0; var n = 0
    for (ano in janela) {
        val a = haEm(m, ano)
        if (a.isNaN()) continue
        kg += kgEm(m, ano); ha += a; n++
    }
    return if (n == 0) null else MediaRecente(kg / n, ha / n, n)
}

const val SAFRAS_DA_TENDENCIA = 10
private const val MINIMO_DA_TENDENCIA = 7
// t de Student bicaudal a 95%, para 5 a 8 graus de liberdade (7 a 10 safras).
private val T_95 = doubleArrayOf(2.571, 2.447, 2.365, 2.306)

/** Quanto a produtividade mudou por ano; [clara] se o IC de 95% da reta não inclui o zero. */
data class Tendencia(val kgPorAno: Double, val clara: Boolean, val safras: Int)

/**
 * A reta das dez últimas safras publicadas. Com menos de sete, nula. O IBGE
 * repete muitos valores de um ano para outro e a soja oscila com a chuva: sem
 * a conferência do intervalo de confiança, o mapa pintaria de alta ou de queda
 * município que só oscilou.
 */
fun SafrasDoEstado.tendencia(m: SerieDoMunicipio): Tendencia? {
    val anos = ((ultima - SAFRAS_DA_TENDENCIA + 1)..ultima).filter { !kgEm(m, it).isNaN() }
    if (anos.size < MINIMO_DA_TENDENCIA) return null
    val mx = anos.average(); val my = anos.map { kgEm(m, it) }.average()
    val sxx = anos.sumOf { (it - mx) * (it - mx) }
    val b = anos.sumOf { (it - mx) * (kgEm(m, it) - my) } / sxx
    val residuo = anos.sumOf { val r = kgEm(m, it) - my - b * (it - mx); r * r }
    val erro = sqrt(residuo / (anos.size - 2) / sxx)
    return Tendencia(b, abs(b) > 1e-6 && abs(b) > T_95[anos.size - MINIMO_DA_TENDENCIA] * erro, anos.size)
}

enum class Camada { PRODUTIVIDADE, AREA, TENDENCIA }

/** O que o mapa mostra: a camada e a safra, ou a média das cinco últimas ([safra] nula). */
data class VisaoDoMapa(val camada: Camada = Camada.PRODUTIVIDADE, val safra: Int? = null)

/** As safras que a camada tem para mostrar uma a uma. */
fun SafrasDoEstado.safrasDa(camada: Camada): IntRange = primeira..(if (camada == Camada.AREA) ultimaArea else ultima)

/** O valor de cada município na visão; fora do mapa quem não tem dado (ou, na tendência, não tem tendência clara). */
fun SafrasDoEstado.valores(v: VisaoDoMapa): Map<Long, Double> = buildMap {
    for (m in municipios) {
        val valor = when (v.camada) {
            Camada.PRODUTIVIDADE -> if (v.safra == null) media(m)?.kg else kgEm(m, v.safra)
            Camada.AREA -> if (v.safra == null) media(m)?.ha else haEm(m, v.safra)
            Camada.TENDENCIA -> tendencia(m)?.takeIf { it.clara }?.kgPorAno
        }
        if (valor != null && !valor.isNaN()) put(m.cod, valor)
    }
}

// ── cores ─────────────────────────────────────────────────────────────────

/** Uma escala de cores com paradas igualmente espaçadas entre [min] e [max]; fora delas, a cor da ponta. */
class EscalaDeCor(val min: Double, val max: Double, val cores: List<Int>,
                  /** Se há valor abaixo do mínimo ou acima do máximo: a legenda diz "até" e "ou mais". */
                  val abaixo: Boolean = false, val acima: Boolean = false) {
    /** A mesma conta do branca.LinearColormap do servidor, até no arredondamento. */
    fun cor(v: Double): Int {
        val n = cores.size - 1
        fun indice(i: Int) = min + (max - min) * i / n
        if (v <= indice(0)) return cores[0]
        if (v >= indice(n)) return cores[n]
        val i = (1..n).first { indice(it) > v }
        val p = (v - indice(i - 1)) / (indice(i) - indice(i - 1))
        fun canal(desloca: Int): Int {
            val a = ((cores[i - 1] shr desloca) and 0xFF) / 255.0
            val b = ((cores[i] shr desloca) and 0xFF) / 255.0
            return (((1 - p) * a + p * b) * 255.9999).toInt()
        }
        return (0xFF shl 24) or (canal(16) shl 16) or (canal(8) shl 8) or canal(0)
    }
}

private fun opaca(rgb: Int) = rgb or (0xFF shl 24)

/** Viridis, a escala do servidor e do painel: clara para quem não distingue cores. */
val VIRIDIS: List<Int> = listOf(0x440154, 0x3B528B, 0x21918C, 0x5EC962, 0xFDE725).map(::opaca)

/** Queda em marrom, alta em verde-azulado e cinza no meio (BrBG, de ColorBrewer), também segura para daltônicos. */
val QUEDA_E_ALTA: List<Int> = listOf(0x8C510A, 0xD8B365, 0xD9DDE3, 0x5AB4AC, 0x01665E).map(::opaca)

/** O mínimo e o máximo da média das cinco últimas safras no estado, como no servidor. */
fun SafrasDoEstado.escalaDaMedia(): EscalaDeCor {
    val v = municipios.mapNotNull { media(it)?.kg }
    return EscalaDeCor(v.min(), v.max(), VIRIDIS)
}

/**
 * Uma escala só para todas as safras do estado, para a cor de 2005 valer o
 * mesmo que a de 2025 e a evolução aparecer. Vai do percentil 5 ao 95, em
 * centenas de quilos: um ano muito ruim ou muito bom não achata os outros.
 */
fun SafrasDoEstado.escalaDasSafras(): EscalaDeCor {
    val v = municipios.flatMap { it.kg.filter { k -> !k.isNaN() } }.sorted()
    val min = floor(v[(v.size * 0.05).toInt()] / 100) * 100
    val max = kotlin.math.ceil(v[min(v.size - 1, (v.size * 0.95).toInt())] / 100) * 100
    return EscalaDeCor(min, max, VIRIDIS, abaixo = v.first() < min, acima = v.last() > max)
}

/** Simétrica em volta do zero, para a força da cor dizer o tamanho da mudança dos dois lados. */
fun SafrasDoEstado.escalaDaTendencia(): EscalaDeCor {
    val m = valores(VisaoDoMapa(Camada.TENDENCIA)).values.maxOfOrNull { abs(it) } ?: 50.0
    val limite = max(50.0, kotlin.math.ceil(m / 50) * 50)
    return EscalaDeCor(-limite, limite, QUEDA_E_ALTA)
}

fun SafrasDoEstado.escala(v: VisaoDoMapa): EscalaDeCor? = when (v.camada) {
    Camada.PRODUTIVIDADE -> if (v.safra == null) escalaDaMedia() else escalaDasSafras()
    Camada.TENDENCIA -> escalaDaTendencia()
    Camada.AREA -> null
}

/** O raio do círculo do servidor, em dp: a área do círculo cresce com a área de soja. */
fun raioDoServidor(ha: Double, maiorHa: Double): Double = 3 + 10 * sqrt(ha / maiorHa)

/** A maior área do estado: da média ou, safra a safra, a de todas, para o círculo crescer com os anos. */
fun SafrasDoEstado.maiorArea(safra: Int?): Double =
    if (safra == null) municipios.mapNotNull { media(it)?.ha }.max()
    else municipios.maxOf { m -> m.ha.filter { !it.isNaN() }.maxOrNull() ?: 0.0 }

// ── a régua de distância ──────────────────────────────────────────────────

/** O maior número redondo (1, 2 ou 5 vezes uma potência de dez) de km que cabe na largura dada. */
fun kmRedondos(kmQueCabem: Double): Double {
    if (kmQueCabem <= 0) return 0.0
    val base = 10.0.pow(floor(log10(kmQueCabem)))
    return listOf(5.0, 2.0, 1.0).first { it * base <= kmQueCabem * 1.0001 } * base
}

/** Quilômetros por grau de longitude na latitude. */
fun kmPorGrau(lat: Double): Double = 111.32 * cos(Math.toRadians(lat))
