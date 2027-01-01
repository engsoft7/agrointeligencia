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
| o Mapa passa as safras | **falha** |  |
| abre a aba Histórico | **falha** |  |
| abre a aba Mercado | **falha** |  |
| abre a aba Sobre | **falha** |  |
| fonte 200%: Resumo abre | **falha** |  |
| tela pequena: Resumo abre | **falha** |  |
| tela tablet: Resumo abre | **falha** |  |
| tela deitada: Resumo abre | **falha** |  |
| o emulador ficou sem internet | ok |  |
| sem internet: Resumo abre com os dados guardados | **falha** |  |
| sem internet: o app avisa | **falha** |  |
| sem internet: o Mapa abre | **falha** |  |
| sem internet: a Estimativa no campo abre | **falha** |  |
| a internet do emulador voltou | **falha** |  |
| roteiro completo | **falha** | TimeoutExpired: Command '['adb', 'logcat', '-c']' timed out after 120 seconds |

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
 "partida_fria_primeira_ms": 2096,
 "partida_fria_sem_municipio_ms": 1871.0,
 "dados_do_municipio_s": 5.9,
 "memoria_resumo_kb": 43184,
 "rolagem_resumo": {
  "quadros": 192.0,
  "lentos_pct": 91.15,
  "p50_ms": 61.0,
  "p90_ms": 113.0,
  "p99_ms": 200.0
 },
 "mapa_passando_safras": {
  "quadros": null,
  "lentos_pct": null,
  "p50_ms": null,
  "p90_ms": null,
  "p99_ms": null
 },
 "rolagem_historico": {
  "quadros": null,
  "lentos_pct": null,
  "p50_ms": null,
  "p90_ms": null,
  "p99_ms": null
 },
 "memoria_depois_das_abas_kb": null,
 "partida_fria_com_municipio_ms": null
}
```

## Acessibilidade pela árvore do uiautomator

