# App de release no Android 34 (sdk_gphone64_x86_64)

| Verificação | Resultado | Detalhe |
|---|---|---|
| abre na tela de boas-vindas | ok |  |
| acha Pau D'Arco na busca | ok |  |
| Resumo carrega a safra em curso | ok | Resumo Agronômico (safra 2027) |
| Resumo mostra a última safra do IBGE, 2025 | ok |  |
| abre a aba Mapa | ok |  |
| o Mapa mostra a legenda e o município | ok |  |
| o Mapa mostra Área de soja | ok |  |
| o Mapa mostra Tendência | ok |  |
| o Mapa passa as safras | ok |  |
| abre a aba Histórico | ok |  |
| abre a aba Mercado | ok |  |
| abre a aba Sobre | ok |  |
| fonte 200%: Resumo abre | ok |  |
| tela pequena: Resumo abre | ok |  |
| tela tablet: Resumo abre | ok |  |
| tela deitada: Resumo abre | **falha** |  |
| o emulador ficou sem internet | ok |  |
| sem internet: Resumo abre com os dados guardados | ok |  |
| sem internet: o app avisa | ok |  |
| sem internet: o Mapa abre | ok |  |
| sem internet: a Estimativa no campo abre | ok |  |
| a internet do emulador voltou | ok |  |
| monkey: sem falhas nem ANR | ok | 3000 eventos, 0 falhas, 0 ANR |
| o emulador ficou sem internet de novo | ok |  |
| primeira abertura sem internet: o Mapa abre | ok |  |
| primeira abertura sem internet: a lista do Mapa abre | ok |  |

## Medidas

```
{
 "api_level": 34,
 "aparelho": "sdk_gphone64_x86_64",
 "largura_px": 1080,
 "altura_px": 2400,
 "densidade_dpi": 420,
 "apk_mb": 28.1,
 "apk_bytes": 29513348,
 "partida_fria_primeira_ms": 4531,
 "partida_fria_sem_municipio_ms": 4228.0,
 "dados_do_municipio_s": 8.5,
 "memoria_resumo_kb": 37945,
 "rolagem_resumo": {
  "quadros": 111.0,
  "lentos_pct": 100.0,
  "p50_ms": 300.0,
  "p90_ms": 450.0,
  "p99_ms": 550.0
 },
 "mapa_passando_safras": {
  "quadros": 15.0,
  "lentos_pct": 100.0,
  "p50_ms": 109.0,
  "p90_ms": 400.0,
  "p99_ms": 400.0
 },
 "rolagem_historico": {
  "quadros": 92.0,
  "lentos_pct": 100.0,
  "p50_ms": 250.0,
  "p90_ms": 350.0,
  "p99_ms": 450.0
 },
 "memoria_depois_das_abas_kb": 56298,
 "partida_fria_com_municipio_ms": 1926,
 "monkey": {
  "eventos": 3000,
  "falhas": 0,
  "anrs": 0
 }
}
```

## Acessibilidade pela árvore do uiautomator

- **r04_resumo_1**: alvos < 48 dp: 115,80 (166×43 dp), 53,8 (166×43 dp); sem rótulo: nenhum
- **r04_resumo_2**: alvos < 48 dp: View (154×27 dp), View (167×27 dp); sem rótulo: View em (42,65), View em (502,65)
- **r08_sobre**: alvos < 48 dp: View (339×46 dp); sem rótulo: nenhum
- **r09_estimativa_no_campo**: alvos < 48 dp: View (347×11 dp); sem rótulo: View em (84,2097)
- **r18_sem_internet**: alvos < 48 dp: View (379×28 dp); sem rótulo: nenhum
