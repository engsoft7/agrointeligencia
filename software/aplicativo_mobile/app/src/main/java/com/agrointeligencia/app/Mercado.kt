package com.agrointeligencia.app

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.google.gson.Gson

// Mercado: o preço que o produtor recebe, publicado pela CONAB (a semana por
// região e a média do mês no estado), o dólar do Banco Central e os botões que
// abrem a cotação do dia na Agrolink e a soja em Chicago.
//
// Até a 2.11.2 a tela copiava a cotação diária da Agrolink e desenhava as velas
// de Chicago lidas no Yahoo Finance. Os termos das duas fontes não permitem
// republicar os números, e por isso eles ficam na página de quem publica.

/**
 * A cotação do dia da soja em cada praça, na página da Agrolink; o estado e a
 * cidade se escolhem lá. A página do histórico por estado só tem a média do mês.
 */
const val PAGINA_AGROLINK = "https://www.agrolink.com.br/cotacoes/soja-em-grao-sc-60kg"

/** Os contratos da soja em Chicago, com os fechamentos, numa página em português. */
const val PAGINA_CHICAGO = "https://www.noticiasagricolas.com.br/cotacoes/soja/soja-bolsa-de-chicago-cme-group"

/** De quanto em quanto tempo a tela aberta pede os dados de novo: eles mudam no máximo uma vez por dia. */
private const val ESPERA_MS = 10 * 60_000L

/**
 * Busca os preços e entrega à tela; a tela em si é MercadoConteudo.
 *
 * Abre na hora com a última leitura guardada (a data de cada número fica na
 * tela) e troca pela nova quando chega. Atualiza só com o app aberto na frente.
 */
@Composable
fun MercadoCard(recarga: Int = 0, uf: String = "PA", aoReceber: (MercadoResponse) -> Unit = {}) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("AgroAppCache", Context.MODE_PRIVATE) }
    val gson = remember { Gson() }
    // Com a chave: trocar de estado não pode mostrar os preços do outro.
    var mercado by remember(uf) { mutableStateOf<MercadoResponse?>(null) }
    var carregando by remember { mutableStateOf(true) }
    var falhou by remember { mutableStateOf(false) }
    val receber by rememberUpdatedState(aoReceber)
    val ciclo = (context as? ComponentActivity)?.lifecycle

    LaunchedEffect(recarga, uf) {
        if (mercado == null) {
            mercado = prefs.getString(chaveDoEstado("mercado_1d", uf), null)
                ?.let { runCatching { gson.fromJson(it, MercadoResponse::class.java) }.getOrNull() }
        }
        carregando = true
        suspend fun atualizaSempre() {
            while (true) {
                try {
                    val m = RetrofitClient.getInstance().getMercado("1d", ufParaApi(uf))
                    // A API antiga responde pelo Pará: fora dele, só vale a resposta do estado.
                    if (!respostaDoEstado(uf, m.uf)) throw IllegalStateException("estado não atendido")
                    mercado = m
                    falhou = false
                    receber(m)
                    prefs.edit().putString(chaveDoEstado("mercado_1d", uf), gson.toJson(m)).apply()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // mantém a última leitura; a data de cada número continua visível
                    falhou = true
                }
                carregando = false
                kotlinx.coroutines.delay(ESPERA_MS)
            }
        }
        if (ciclo != null) ciclo.repeatOnLifecycle(Lifecycle.State.STARTED) { atualizaSempre() }
        else atualizaSempre()
    }
    MercadoConteudo(mercado, carregando, uf, falhou)
}

/**
 * A tela Mercado sem rede: recebe os dados prontos. Separada de MercadoCard
 * para poder ser desenhada nas capturas de tela automáticas.
 */
@Composable
fun MercadoConteudo(
    mercado: MercadoResponse?,
    carregando: Boolean,
    uf: String = "PA",
    falhou: Boolean = false,
) {
    val isDark = isSystemInDarkTheme()
    val secundaria = MaterialTheme.colorScheme.onSurfaceVariant
    Card(
        modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Sem conexão, a tela mostra a última leitura; a data dela está em
            // cada número, e esta linha diz por que não mudou.
            if (falhou && mercado != null) {
                Text(stringResource(R.string.mercado_sem_conexao), fontSize = 12.sp,
                     color = corAtencao(isDark), fontWeight = FontWeight.SemiBold,
                     modifier = Modifier.padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite })
            }
            // O preço que o produtor recebe vem primeiro.
            PrecosDaConab(mercado, uf)
            if (mercado == null) {
                if (carregando) {
                    CircularProgressIndicator(
                        modifier = Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally))
                } else {
                    Text(stringResource(R.string.mercado_indisponivel), fontSize = 13.sp, color = secundaria)
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
            CotacoesDoDia(mercado?.dolar)

            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.mercado_aviso),
                 fontSize = 12.sp, color = secundaria, lineHeight = 16.sp, fontStyle = FontStyle.Italic)
        }
    }
}

/** A semana da CONAB em cada região, a média do mês no estado e o preço do levantamento de custos. */
@Composable
private fun PrecosDaConab(mercado: MercadoResponse?, uf: String) {
    val secundaria = MaterialTheme.colorScheme.onSurfaceVariant
    val estado = estadoDoApp(mercado?.uf ?: uf)
    Text(stringResource(R.string.mercado_conab_titulo, estado.no, estado.nome), fontWeight = FontWeight.Bold,
         fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.semantics { heading() })
    // A série é regional: exibe o nome da região e a semana, sem associar o
    // preço a um município específico.
    mercado?.conab_semanal_regional?.takeIf { it.isNotEmpty() }?.let { regioes ->
        Text(stringResource(R.string.mercado_conab_regional_nota), fontSize = 12.sp,
             color = secundaria, lineHeight = 16.sp)
        regioes.take(8).forEach { r ->
            val variacao = r.variacao_saca?.let { v ->
                when {
                    kotlin.math.abs(v) < 0.005 -> stringResource(R.string.mercado_conab_regional_estavel)
                    v > 0 -> stringResource(R.string.mercado_conab_regional_subiu, reais(v))
                    else -> stringResource(R.string.mercado_conab_regional_caiu, reais(-v))
                }
            }.orEmpty()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).semantics(mergeDescendants = true) {}
            ) {
                Column(Modifier.weight(1f)) {
                    Text(r.regiao_imediata, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                    Text(stringResource(R.string.mercado_conab_regional_semana, dataCurta(r.inicio), dataCurta(r.fim)) +
                         variacao, fontSize = 12.sp, color = secundaria, lineHeight = 16.sp)
                }
                Spacer(Modifier.width(8.dp))
                Text("R$ ${reais(r.preco_saca)}", fontSize = 16.sp, fontWeight = FontWeight.Bold,
                     color = MaterialTheme.colorScheme.onSurface)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    mercado?.conab_mensal?.let { c ->
        val e = estadoDoApp(c.uf)
        Text(stringResource(R.string.mercado_conab_mensal, e.no, e.nome, mesCurto(c.mes, anoCompleto = true),
                            reais(c.preco_saca)),
             fontSize = 13.sp, color = secundaria, lineHeight = 18.sp)
    }
    mercado?.conab_saca?.let {
        Text(stringResource(R.string.mercado_porteira, mercado.conab_fonte ?: "CONAB", reais(it)),
             fontSize = 13.sp, color = secundaria, lineHeight = 18.sp)
    }
}

/** O dólar, com a data do boletim, e os botões que abrem as páginas das cotações. */
@Composable
private fun CotacoesDoDia(dolar: DolarPtax?) {
    val secundaria = MaterialTheme.colorScheme.onSurfaceVariant
    Text(stringResource(R.string.mercado_dia_titulo), fontWeight = FontWeight.Bold, fontSize = 16.sp,
         color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.semantics { heading() })
    dolar?.let {
        Text(stringResource(R.string.mercado_dolar, String.format(LOCAL_NUMEROS, "%.4f", it.valor), dataCurta(it.data)),
             fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 4.dp))
        Text(stringResource(R.string.mercado_dolar_fonte), fontSize = 12.sp, color = secundaria, lineHeight = 16.sp)
    }
    Text(stringResource(R.string.mercado_dia_texto), fontSize = 12.sp, color = secundaria, lineHeight = 16.sp,
         modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
    BotaoDePagina(stringResource(R.string.mercado_abrir_agrolink), PAGINA_AGROLINK)
    BotaoDePagina(stringResource(R.string.mercado_abrir_chicago), PAGINA_CHICAGO)
}

@Composable
private fun BotaoDePagina(texto: String, url: String) {
    val abre = LocalUriHandler.current
    OutlinedButton(
        onClick = { runCatching { abre.openUri(url) } },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 4.dp)
    ) {
        Text(texto, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
    }
}
