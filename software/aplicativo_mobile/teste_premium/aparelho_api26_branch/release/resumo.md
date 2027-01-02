# App de release no Android 26 (Android SDK built for x86_64)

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
| tela deitada: Resumo abre | ok |  |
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
 "api_level": 26,
 "aparelho": "Android SDK built for x86_64",
 "largura_px": 1080,
 "altura_px": 2400,
 "densidade_dpi": 420,
 "apk_mb": 28.1,
 "apk_bytes": 29513348,
 "partida_fria_primeira_ms": 1165,
 "partida_fria_sem_municipio_ms": 814.0,
 "dados_do_municipio_s": 3.6,
 "memoria_resumo_kb": 36521,
 "rolagem_resumo": {
  "quadros": 441.0,
  "lentos_pct": 95.69,
  "p50_ms": 48.0,
  "p90_ms": 65.0,
  "p99_ms": 73.0
 },
 "mapa_passando_safras": {
  "quadros": 13.0,
  "lentos_pct": 100.0,
  "p50_ms": 36.0,
  "p90_ms": 46.0,
  "p99_ms": 57.0
 },
 "rolagem_historico": {
  "quadros": 425.0,
  "lentos_pct": 98.12,
  "p50_ms": 48.0,
  "p90_ms": 65.0,
  "p99_ms": 81.0
 },
 "memoria_depois_das_abas_kb": 42308,
 "partida_fria_com_municipio_ms": 862,
 "monkey": {
  "eventos": 3000,
  "falhas": 0,
  "anrs": 0
 }
}
```

## Acessibilidade pela árvore do uiautomator

- **r04_resumo_1**: alvos < 48 dp: 5277,12 (166×42 dp); sem rótulo: nenhum
- **r09_estimativa_no_campo**: alvos < 48 dp: View (347×12 dp); sem rótulo: View em (84,2032)
- **r12_fonte_200_rolado**: alvos < 48 dp: 5277,12 (166×10 dp); sem rótulo: nenhum
- **r18_sem_internet**: alvos < 48 dp: View (379×29 dp); sem rótulo: nenhum
