# App de release no Android 34 (sdk_gphone64_x86_64)

| Verificação | Resultado | Detalhe |
|---|---|---|
| abre na tela de boas-vindas | ok |  |
| acha Pau D'Arco na busca | ok |  |
| Resumo carrega a safra em curso | ok | Resumo Agronômico (safra 2027) |
| Resumo mostra a última safra do IBGE, 2025 | ok |  |
| abre a aba Mapa | ok |  |
| o Mapa mostra a legenda e o município | **falha** |  |
| o Mapa mostra Área de soja | **falha** |  |
| o Mapa mostra Tendência | **falha** |  |
| o Mapa passa as safras | **falha** |  |
| abre a aba Histórico | ok |  |
| abre a aba Mercado | ok |  |
| abre a aba Sobre | ok |  |
| fonte 200%: Resumo abre | ok |  |
| tela pequena: Resumo abre | ok |  |
| tela tablet: Resumo abre | ok |  |
| tela deitada: Resumo abre | ok |  |
| o emulador ficou sem internet | ok |  |
| sem internet: Resumo abre com os dados guardados | ok |  |
| sem internet: o app avisa | ok |  |
| sem internet: o Mapa abre | **falha** |  |
| sem internet: a Estimativa no campo abre | ok |  |
| a internet do emulador voltou | ok |  |
| monkey: sem falhas nem ANR | ok | 3000 eventos, 0 falhas, 0 ANR |
| o emulador ficou sem internet de novo | ok |  |
| primeira abertura sem internet: o Mapa abre | **falha** |  |
| primeira abertura sem internet: a lista do Mapa abre | **falha** |  |

## Medidas

```
{
 "api_level": 34,
 "aparelho": "sdk_gphone64_x86_64",
 "largura_px": 1080,
 "altura_px": 2400,
 "densidade_dpi": 420,
 "apk_mb": 27.9,
 "apk_bytes": 29304379,
 "partida_fria_primeira_ms": 1704,
 "partida_fria_sem_municipio_ms": 1401.0,
 "dados_do_municipio_s": 5.5,
 "memoria_resumo_kb": 40713,
 "rolagem_resumo": {
  "quadros": 195.0,
  "lentos_pct": 85.64,
  "p50_ms": 57.0,
  "p90_ms": 105.0,
  "p99_ms": 150.0
 },
 "mapa_passando_safras": {
  "quadros": 0.0,
  "lentos_pct": 0.0,
  "p50_ms": 4950.0,
  "p90_ms": 4950.0,
  "p99_ms": 4950.0
 },
 "rolagem_historico": {
  "quadros": 136.0,
  "lentos_pct": 83.82,
  "p50_ms": 65.0,
  "p90_ms": 101.0,
  "p99_ms": 121.0
 },
 "memoria_depois_das_abas_kb": 85538,
 "partida_fria_com_municipio_ms": 923,
 "monkey": {
  "eventos": 3000,
  "falhas": 0,
  "anrs": 0
 }
}
```

## Acessibilidade pela árvore do uiautomator

- **r04_resumo_1**: alvos < 48 dp: 5277,12 (166×34 dp); sem rótulo: nenhum
- **r05_mapa**: alvos < 48 dp: nenhum; sem rótulo: WebView em (45,530)
- **r05_mapa_area**: alvos < 48 dp:  Leaflet (70×20 dp), View (80×23 dp), Zoom in (31×31 dp), Zoom out (31×31 dp); sem rótulo: Image em (0,530)
- **r05_mapa_tendencia**: alvos < 48 dp:  Leaflet (70×20 dp), View (80×23 dp), Zoom in (31×31 dp), Zoom out (31×31 dp); sem rótulo: Image em (0,530)
- **r05_mapa_safras**: alvos < 48 dp:  Leaflet (70×20 dp), View (80×23 dp), Zoom in (31×31 dp), Zoom out (31×31 dp); sem rótulo: Image em (0,530)
- **r08_sobre**: alvos < 48 dp: View (339×46 dp); sem rótulo: nenhum
- **r09_estimativa_no_campo**: alvos < 48 dp: View (347×11 dp); sem rótulo: View em (84,2097)
- **r10_tempo**: alvos < 48 dp: View (102×13 dp); sem rótulo: View em (123,2094)
- **r12_fonte_200_rolado**: alvos < 48 dp: View (227×47 dp); sem rótulo: nenhum
- **r16_tela_tablet**: alvos < 48 dp: 5277,12 (360×30 dp); sem rótulo: nenhum
- **r18_sem_internet**: alvos < 48 dp: View (379×4 dp); sem rótulo: View em (42,2116)
