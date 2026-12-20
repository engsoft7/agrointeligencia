# Auditoria dos números: API × fontes (20/12/2026 13:38, horário de Belém)

API conferida: https://api.engsoft7.com.br

| Grupo | Item | Situação | App | Fonte | Nota |
|---|---|---|---|---|---|
| Municípios | lista da API × sedes do app | ok | 38 | 38 |  |
| API | respostas dos 38 municípios | ok |  |  |  |
| Produtividade (IBGE) | 543 safras município a município | ok |  |  |  |
| Praças do Pará (Agrolink) | Barcarena | ok | R$ 155.00 em 2026-12-18 | R$ 155.00 em 2026-12-18 |  |
| Praças do Pará (Agrolink) | Paragominas | ok | R$ 143.93 em 2026-12-15 | R$ 143.93 em 2026-12-15 |  |
| Praças do Pará (Agrolink) | Redenção | ok | R$ 155.00 em 2026-12-18 | R$ 155.00 em 2026-12-18 |  |
| Chicago (CBOT) | R$/saca | ok | R$ 158.45 | R$ 158.86 | diferença -0.26% (as duas leituras têm minutos de distância) |
| Chicago (CBOT) | conversão da própria API | divergente | R$ 158.45 | R$ 158.86 | US$/bushel × 2,2046 bushels/saca × câmbio |
| Média do Pará estimada | Chicago + base | ok | R$ 151.63 | R$ 151.63 | base de 2026-12: R$ -6.82 |
| Custo e preço (CONAB) | custo_ha | ok | 5277.12 | 5277.12 | levantamento MAR-2026 de Pedro Afonso (TO) |
| Custo e preço (CONAB) | soja_preco_saca | ok | 105.09 | 105.09 | levantamento MAR-2026 de Pedro Afonso (TO) |
| Custo e preço (CONAB) | custo_area_ha | ok | 5042.88 | 5042.88 | levantamento MAR-2026 de Pedro Afonso (TO) |
| Custo e preço (CONAB) | custo_transporte_saca | ok | 3.3 | 3.3 | levantamento MAR-2026 de Pedro Afonso (TO) |
| Custo e preço (CONAB) | taxa_cessr | ok | 0.015 | 0.015 | levantamento MAR-2026 de Pedro Afonso (TO) |
| Custo e preço (CONAB) | levantamento × série do portal | ok | R$ 105.09/sc; R$ 5277.12/ha | R$ 105.09/sc; (24.91 + 85.03) × 48 sc |  |
| Custo e preço (CONAB) | componentes somam o custo da CONAB (48 sc/ha) | ok | R$ 5276.94 | R$ 5277.12 |  |
| Custo e preço (CONAB) | mesmo levantamento nos 38 municípios | ok |  |  | 1 combinação(ões) de custo e preço |
| Custo e preço (CONAB) | idade do levantamento | ok | 9 | MAR-2026 | meses desde o levantamento; o app avisa o produtor |
| Avisos (INMET) | Paragominas | ok | 0 | 0 |  |
| Avisos (INMET) | Redenção | ok | 1 | 1 |  |
| Avisos (INMET) | Santarém | ok | 0 | 0 |  |
| Avisos (INMET) | Dom Eliseu | ok | 1 | 1 |  |
| Avisos (INMET) | Novo Progresso | ok | 0 | 0 |  |
| Avisos (INMET) | Altamira | ok | 1 | 1 |  |
