package com.agrointeligencia.app

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

// ── cotação diária das praças do Pará ─────────────────────────────────────
//
// A Agrolink publica a cotação diária da soja em algumas praças do Pará
// (Barcarena, Redenção, Paragominas em nov/2026). É o número real do dia, e o
// app o oferece antes da estimativa feita com Chicago e a base do mês.

/** Onde fica cada praça, para escolher a mais perto do município. */
val COORDENADAS_PRACAS: Map<String, Pair<Double, Double>> =
    SEDES_MUNICIPAIS.mapValues { it.value.lat to it.value.lon } + mapOf(
        "Barcarena" to (-1.5058 to -48.6258),
        "Belém" to (-1.4558 to -48.5039),
        "Belem" to (-1.4558 to -48.5039),
        "Parauapebas" to (-6.0678 to -49.9037),
    )

/** Uma cotação com mais dias que isto é tratada como parada. */
const val DIAS_COTACAO_EM_DIA = 7L

/** Dias desde a atualização ("AAAA-MM-DD"); nulo se a data não for lida. */
fun idadeEmDias(data: String, hoje: LocalDate = LocalDate.now()): Long? =
    runCatching { ChronoUnit.DAYS.between(LocalDate.parse(data), hoje) }.getOrNull()

fun cotacaoEmDia(p: PracaPara, hoje: LocalDate = LocalDate.now()): Boolean =
    idadeEmDias(p.data, hoje)?.let { it in 0..DIAS_COTACAO_EM_DIA } == true

/**
 * A praça que o app oferece: entre as atualizadas na última semana, a mais perto
 * da sede do município; sem município conhecido, a mais recente. Nula quando
 * nenhuma está em dia.
 */
fun pracaParaUsar(
    municipio: String?,
    pracas: List<PracaPara>,
    hoje: LocalDate = LocalDate.now(),
    // As sedes do estado escolhido (Estados.kt); as praças de outro estado se
    // acham pelas sedes dele, quando a praça é um dos municípios da base.
    sedes: Map<String, LugarTempo> = SEDES_MUNICIPAIS,
): PracaPara? {
    val emDia = pracas.filter { cotacaoEmDia(it, hoje) }
    if (emDia.isEmpty()) return null
    val sede = municipio?.let { sedes[it] } ?: return emDia.maxByOrNull { it.data }
    return emDia.minByOrNull { p ->
        (sedes[p.praca]?.let { it.lat to it.lon } ?: COORDENADAS_PRACAS[p.praca])
            ?.let { (lat, lon) -> distanciaKm(sede.lat, sede.lon, lat, lon) } ?: Double.MAX_VALUE
    }
}

/** "2026-11-05" -> "05/11" (em inglês, "Nov 5"), no formato que Formatos guardou do idioma. */
fun dataCurta(data: String): String =
    runCatching { LocalDate.parse(data).format(DateTimeFormatter.ofPattern(Formatos.diaMes, Formatos.locale)) }.getOrDefault(data)

// ── preço padrão da saca ───────────────────────────────────────────────────
//
// O preço que o app usa quando o produtor não informou o dele: na Viabilidade,
// no Histórico, na Estimativa no campo e no resumo para compartilhar. Até a
// 2.11.1 era a praça do dia e, sem ela, o levantamento de custos da CONAB, que
// pode ter meses. Em dezembro de 2026, sem cotação nova de Porto Velho desde o
// dia 1º, os 41 municípios de Rondônia abriam com R$ 103,90 (Sorriso, março),
// quando a CONAB semanal dava de R$ 121 a R$ 131 nas regiões do estado. A API
// já mandava esses números; só a tela Mercado os usava. A ordem agora:
//   1. a praça do dia (Agrolink), atualizada na última semana;
//   2. a CONAB semanal da região imediata mais perto, de até 21 dias;
//   3. a média do mês da CONAB no estado, de até dois meses antes;
//   4. nenhum: quem chama fica com o levantamento de custos (FinancaResponse).

enum class OrigemDoPreco { PRACA, CONAB_SEMANAL, CONAB_MENSAL }

/**
 * Um preço padrão e de onde ele vem. [lugar] é a praça, a região imediata da
 * CONAB (que leva o nome da sede) ou a sigla do estado; [data] é o dia da
 * praça ou o último dia da semana ("AAAA-MM-DD"), ou o mês ("AAAA-MM").
 */
data class PrecoDeReferencia(
    val valor: Double,
    val origem: OrigemDoPreco,
    val lugar: String,
    val data: String,
)

/** Uma semana da CONAB com mais dias que isto (contados do fim dela) é tratada como parada. */
const val DIAS_CONAB_SEMANAL_EM_DIA = 21L

/** A média do mês vale até dois meses antes do atual: em dezembro, a de outubro ou a de novembro. */
const val MESES_CONAB_MENSAL_EM_DIA = 2L

fun PracaPara.comoReferencia() = PrecoDeReferencia(valor, OrigemDoPreco.PRACA, praca, data)

/**
 * A sede da região: a que a API manda e, com a API anterior à 2.11.2, a do
 * município de mesmo nome entre as sedes do estado ou as praças conhecidas.
 */
private fun sedeDaRegiao(r: PrecoConabRegional, sedes: Map<String, LugarTempo>): Pair<Double, Double>? {
    val lat = r.latitude
    val lon = r.longitude
    if (lat != null && lon != null) return lat to lon
    val chave = semAcento(r.regiao_imediata)
    sedes.entries.firstOrNull { semAcento(it.key) == chave }?.let { return it.value.lat to it.value.lon }
    return COORDENADAS_PRACAS.entries.firstOrNull { semAcento(it.key) == chave }?.value
}

/**
 * A região da CONAB semanal mais perto da sede do município, entre as de
 * semana em dia. Nula sem município conhecido: sem ele não há "mais perto", e
 * o preço de uma região qualquer do estado não serve de padrão.
 */
fun conabSemanalParaUsar(
    municipio: String?,
    regioes: List<PrecoConabRegional>,
    hoje: LocalDate = LocalDate.now(),
    sedes: Map<String, LugarTempo> = SEDES_MUNICIPAIS,
): PrecoConabRegional? {
    val sede = municipio?.let { sedes[it] } ?: return null
    return regioes
        .filter { r -> idadeEmDias(r.fim, hoje)?.let { it in 0..DIAS_CONAB_SEMANAL_EM_DIA } == true }
        .mapNotNull { r -> sedeDaRegiao(r, sedes)?.let { (lat, lon) -> r to distanciaKm(sede.lat, sede.lon, lat, lon) } }
        .minByOrNull { it.second }
        ?.first
}

/** Se a média do mês é de até [MESES_CONAB_MENSAL_EM_DIA] meses antes do atual. */
fun conabMensalEmDia(m: PrecoConabMensal, hoje: LocalDate = LocalDate.now()): Boolean =
    runCatching { ChronoUnit.MONTHS.between(YearMonth.parse(m.mes), YearMonth.from(hoje)) }
        .getOrNull()?.let { it in 0..MESES_CONAB_MENSAL_EM_DIA } == true

/** O preço padrão, na ordem do comentário acima; nulo quando nenhuma das três fontes está em dia. */
fun precoDeReferencia(
    municipio: String?,
    pracas: List<PracaPara>,
    conabSemanal: List<PrecoConabRegional>,
    conabMensal: PrecoConabMensal?,
    hoje: LocalDate = LocalDate.now(),
    sedes: Map<String, LugarTempo> = SEDES_MUNICIPAIS,
): PrecoDeReferencia? =
    pracaParaUsar(municipio, pracas, hoje, sedes)?.comoReferencia()
        ?: conabSemanalParaUsar(municipio, conabSemanal, hoje, sedes)?.let {
            PrecoDeReferencia(it.preco_saca, OrigemDoPreco.CONAB_SEMANAL, it.regiao_imediata, it.fim)
        }
        ?: conabMensal?.takeIf { conabMensalEmDia(it, hoje) }?.let {
            PrecoDeReferencia(it.preco_saca, OrigemDoPreco.CONAB_MENSAL, it.uf, it.mes)
        }

/** "2026-11" -> "novembro" (em inglês, "November"); o texto como veio, se não for um mês. */
fun nomeDoMes(mes: String): String =
    runCatching { YearMonth.parse(mes).format(DateTimeFormatter.ofPattern("MMMM", Formatos.locale)) }.getOrDefault(mes)
