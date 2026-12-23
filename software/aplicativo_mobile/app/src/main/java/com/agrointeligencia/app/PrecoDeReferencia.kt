package com.agrointeligencia.app

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Dias desde a atualização ("AAAA-MM-DD"); nulo se a data não for lida. */
fun idadeEmDias(data: String, hoje: LocalDate = LocalDate.now()): Long? =
    runCatching { ChronoUnit.DAYS.between(LocalDate.parse(data), hoje) }.getOrNull()

/** "2026-11-05" -> "05/11" (em inglês, "Nov 5"), no formato que Formatos guardou do idioma. */
fun dataCurta(data: String): String =
    runCatching { LocalDate.parse(data).format(DateTimeFormatter.ofPattern(Formatos.diaMes, Formatos.locale)) }.getOrDefault(data)

// ── preço padrão da saca ───────────────────────────────────────────────────
//
// O preço que o app usa quando o produtor não informou o dele: na Viabilidade,
// no Histórico, na Estimativa no campo e no resumo para compartilhar. A ordem:
//   1. a CONAB semanal da região imediata mais perto, de até 21 dias;
//   2. a média do mês da CONAB no estado, de até dois meses antes;
//   3. nenhum: quem chama fica com o levantamento de custos (FinancaResponse).
// Até a 2.11.2 a cotação do dia da Agrolink vinha antes das duas. Ela saiu: os
// termos da fonte não permitem republicar, e o Mercado abre a página dela.

enum class OrigemDoPreco { CONAB_SEMANAL, CONAB_MENSAL }

/**
 * Um preço padrão e de onde ele vem. [lugar] é a região imediata da CONAB (que
 * leva o nome da sede) ou a sigla do estado; [data] é o último dia da semana
 * ("AAAA-MM-DD") ou o mês ("AAAA-MM").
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

/**
 * A sede da região: a que a API manda e, com a API anterior à 2.11.2, a do
 * município de mesmo nome entre as sedes do estado.
 */
private fun sedeDaRegiao(r: PrecoConabRegional, sedes: Map<String, LugarTempo>): Pair<Double, Double>? {
    val lat = r.latitude
    val lon = r.longitude
    if (lat != null && lon != null) return lat to lon
    val chave = semAcento(r.regiao_imediata)
    return sedes.entries.firstOrNull { semAcento(it.key) == chave }?.let { it.value.lat to it.value.lon }
}

/** Se a semana da região terminou há no máximo [DIAS_CONAB_SEMANAL_EM_DIA] dias. */
fun conabSemanalEmDia(r: PrecoConabRegional, hoje: LocalDate = LocalDate.now()): Boolean =
    idadeEmDias(r.fim, hoje)?.let { it in 0..DIAS_CONAB_SEMANAL_EM_DIA } == true

/** A região mais perto de um ponto, entre as de semana em dia; nula quando não há nenhuma. */
fun regiaoMaisPerto(
    lat: Double,
    lon: Double,
    regioes: List<PrecoConabRegional>,
    hoje: LocalDate = LocalDate.now(),
    sedes: Map<String, LugarTempo> = SEDES_MUNICIPAIS,
): PrecoConabRegional? = regioes
    .filter { conabSemanalEmDia(it, hoje) }
    .mapNotNull { r -> sedeDaRegiao(r, sedes)?.let { (la, lo) -> r to distanciaKm(lat, lon, la, lo) } }
    .minByOrNull { it.second }
    ?.first

/**
 * A região da CONAB semanal mais perto da sede do município. Nula sem
 * município conhecido: sem ele não há "mais perto", e o preço de uma região
 * qualquer do estado não serve de padrão.
 */
fun conabSemanalParaUsar(
    municipio: String?,
    regioes: List<PrecoConabRegional>,
    hoje: LocalDate = LocalDate.now(),
    sedes: Map<String, LugarTempo> = SEDES_MUNICIPAIS,
): PrecoConabRegional? =
    municipio?.let { sedes[it] }?.let { regiaoMaisPerto(it.lat, it.lon, regioes, hoje, sedes) }

/** Se a média do mês é de até [MESES_CONAB_MENSAL_EM_DIA] meses antes do atual. */
fun conabMensalEmDia(m: PrecoConabMensal, hoje: LocalDate = LocalDate.now()): Boolean =
    runCatching { ChronoUnit.MONTHS.between(YearMonth.parse(m.mes), YearMonth.from(hoje)) }
        .getOrNull()?.let { it in 0..MESES_CONAB_MENSAL_EM_DIA } == true

/** O preço padrão, na ordem do comentário acima; nulo quando nenhuma das duas fontes está em dia. */
fun precoDeReferencia(
    municipio: String?,
    conabSemanal: List<PrecoConabRegional>,
    conabMensal: PrecoConabMensal?,
    hoje: LocalDate = LocalDate.now(),
    sedes: Map<String, LugarTempo> = SEDES_MUNICIPAIS,
): PrecoDeReferencia? =
    conabSemanalParaUsar(municipio, conabSemanal, hoje, sedes)?.let {
        PrecoDeReferencia(it.preco_saca, OrigemDoPreco.CONAB_SEMANAL, it.regiao_imediata, it.fim)
    }
        ?: conabMensal?.takeIf { conabMensalEmDia(it, hoje) }?.let {
            PrecoDeReferencia(it.preco_saca, OrigemDoPreco.CONAB_MENSAL, it.uf, it.mes)
        }

/** "2026-11" -> "novembro" (em inglês, "November"); o texto como veio, se não for um mês. */
fun nomeDoMes(mes: String): String =
    runCatching { YearMonth.parse(mes).format(DateTimeFormatter.ofPattern("MMMM", Formatos.locale)) }.getOrDefault(mes)
