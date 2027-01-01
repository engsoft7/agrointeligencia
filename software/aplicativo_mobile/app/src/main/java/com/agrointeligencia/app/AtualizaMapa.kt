package com.agrointeligencia.app

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

// NÚMEROS DO MAPA SEM VERSÃO NOVA DO APLICATIVO.
//
// O mapa abre sempre do que está no celular. O IBGE publica uma safra por ano,
// e a atualização mensal do repositório (atualiza-dados.yml) refaz safras.json
// junto com a base: quem instala a versão seguinte já recebe os números novos.
// Para quem demora a atualizar o aplicativo, o Resumo mostraria a safra nova,
// que vem da API, e o mapa, a antiga. Por isso, com internet e no máximo uma
// vez por semana, o aplicativo lê o safras.json da branch principal e só o
// adota se ele servir (safrasServem, em MapaCalculo.kt). É o mesmo repositório
// de onde vem o modelo do contador (AtualizaContador.kt). Nada é enviado, e
// qualquer falha deixa o mapa como estava.

internal const val ARQUIVO_LIMITES = "mapa/limites.json"
internal const val ARQUIVO_SAFRAS = "mapa/safras.json"
internal const val ENDERECO_SAFRAS = "https://raw.githubusercontent.com/engsoft7/agrointeligencia/main/" +
    "software/aplicativo_mobile/app/src/main/assets/mapa/safras.json"

private const val INTERVALO_MAPA_MS = 7L * 24 * 60 * 60 * 1000
private const val MAIOR_ARQUIVO = 2_000_000L

private fun baixado(context: Context) = File(File(context.filesDir, "mapa"), "safras.json")

private fun safrasEmbutidas(context: Context): Map<String, SafrasDoEstado> =
    context.assets.open(ARQUIVO_SAFRAS).reader().use { leSafras(it) }

/**
 * As safras em uso: as baixadas, se servirem, ou as do aplicativo. O arquivo
 * baixado por uma versão anterior do aplicativo não vale: o que veio na nova
 * pode ser mais recente, e a próxima consulta baixa de novo se for o caso.
 */
internal fun safrasDoCelular(context: Context): Map<String, SafrasDoEstado> {
    val embutidas = safrasEmbutidas(context)
    val prefs = context.getSharedPreferences("AgroAppCache", Context.MODE_PRIVATE)
    if (prefs.getInt("mapa_baixado_na_versao", 0) != BuildConfig.VERSION_CODE) return embutidas
    val novas = runCatching { baixado(context).takeIf { it.exists() }?.readText() }.getOrNull()?.let(::leSafrasOuNada)
    return if (novas != null && safrasServem(novas, embutidas)) novas else embutidas
}

/**
 * Consulta e, se houver safras novas que sirvam, guarda. Chame fora da thread
 * principal. Devolve true se os números do mapa mudaram.
 */
internal fun atualizaMapa(context: Context, agora: Long = System.currentTimeMillis()): Boolean {
    val prefs = context.getSharedPreferences("AgroAppCache", Context.MODE_PRIVATE)
    val mesmaVersao = prefs.getInt("mapa_consultado_na_versao", 0) == BuildConfig.VERSION_CODE
    if (mesmaVersao && agora - prefs.getLong("mapa_consultado_em", 0L) in 0 until INTERVALO_MAPA_MS) return false
    return try {
        val cliente = OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
        val texto = cliente.newCall(Request.Builder().url(ENDERECO_SAFRAS).build()).execute().use { r ->
            if (!r.isSuccessful) return false
            val corpo = r.body ?: return false
            if (corpo.contentLength() > MAIOR_ARQUIVO) return false
            corpo.string()
        }
        prefs.edit().putLong("mapa_consultado_em", agora).putInt("mapa_consultado_na_versao", BuildConfig.VERSION_CODE).apply()
        guardaSafras(context, texto)
    } catch (_: Exception) {
        false
    }
}

/** Confere e guarda; separado da rede para o teste. */
internal fun guardaSafras(context: Context, texto: String): Boolean {
    if (texto.length > MAIOR_ARQUIVO) return false
    val novas = leSafrasOuNada(texto) ?: return false
    if (!safrasServem(novas, safrasEmbutidas(context))) return false
    val destino = baixado(context)
    if (texto == context.assets.open(ARQUIVO_SAFRAS).reader().use { it.readText() }) return false
    if (destino.exists() && destino.readText() == texto) return false
    destino.parentFile?.mkdirs()
    val tmp = File(destino.parentFile, "safras.novo")
    tmp.writeText(texto)
    if (!tmp.renameTo(destino)) { tmp.delete(); return false }
    context.getSharedPreferences("AgroAppCache", Context.MODE_PRIVATE).edit()
        .putInt("mapa_baixado_na_versao", BuildConfig.VERSION_CODE).apply()
    return true
}

