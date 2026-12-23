# AgroInteligência

Aplicativo Android nativo, desenvolvido em Kotlin e Jetpack Compose, integrado à API REST FastAPI em `https://api.engsoft7.com.br`. As funções de campo, o caderno da safra e o contador de vagens mantêm recursos locais; as consultas agrícolas e os serviços online usam a API e suas fontes oficiais.

## Funcionalidades
- **Escolha do município:** o app reabre no último município escolhido; na primeira abertura pergunta qual é. A escolha é feita numa lista com busca (sem acento: "maraba" acha Marabá) ou pelo botão de localização, que acha a sede mais próxima entre os municípios da lista. Essa conta é feita no celular, e a posição não é guardada nem enviada (`Municipio.kt`, `Localizacao.kt`).
- **Resumo Agronômico:** Visualize as expectativas de rendimento por hectare e estimativas de performance (em sacas) para o município selecionado.
- **Simulador Climático:** Altere fatores de temperatura e precipitação para explorar cenários baseados nas associações observadas nos dados; os resultados não representam causalidade nem previsão meteorológica.
- **Viabilidade Financeira:** Projeções financeiras como margem de lucro por hectare e retorno sobre o custo com base em cotações e custos de produção. O preço da saca já vem preenchido, nesta ordem: o preço recebido pelo produtor que a CONAB publica toda semana para a região geográfica imediata mais perto (se a semana tem até 21 dias); senão, a média do mês no estado, também da CONAB (até dois meses); e só sem nenhum deles, o preço do levantamento de custo de produção. A tela diz qual dos três usou, e o número do produtor, quando ele digita um, vale sobre todos (`PrecoDeReferencia.kt`, com testes em `PrecoDeReferenciaTest`).
- **Estimativa no campo:** O produtor fotografa uma linha da lavoura e algumas plantas arrancadas, toca em cada planta e vagem para contar, e o app calcula a produtividade do talhão por componentes de rendimento (plantas/m² × vagens/planta × grãos/vagem × peso de mil grãos), em sacas e em reais. A área pode ser digitada ou medida marcando os cantos do talhão com o GPS. Na foto das vagens, o botão **Contar sozinho (teste)** roda no próprio celular, sem Internet, um contador treinado com a base YOLO POD (Xiang et al., 2023, *Plant Methods* 19:8, CC BY 4.0): um modelo dá o número de vagens e outro sugere as marcas, que o produtor confere tocando na foto. O contador foi treinado com fotos da China e ainda não foi conferido em lavouras do Pará, e a tela diz isso. As fotos e as marcas servem só à contagem: o app não guarda cópia delas. Até a 2.10.0, ele guardava cada foto marcada para o produtor exportar num .zip e ajudar a treinar o contador; a 2.10.1 tirou essa função, que servia mais a quem desenvolve o contador do que ao produtor, e apaga as fotos que tinham ficado guardadas. Os modelos ficam em `app/src/main/assets` e saem de `pesquisa/09_contagem_por_imagem/converte_para_celular.py`.
- **Tempo na lavoura:** No alto do Resumo, a temperatura de agora e se a hora é boa para pulverizar; o toque abre a tela completa, para a sede do município ou para a posição do GPS (arredondada a cerca de 1 km). Mostra o tempo agora (temperatura, sensação, umidade, vento e rajadas, índice UV pela escala da OMS, nascer e pôr do sol), os avisos meteorológicos do INMET que atingem o lugar, a janela de pulverização hora a hora nas próximas 24 h com a próxima janela boa, a previsão de 7 dias e a chuva dos últimos 7 dias contra a evapotranspiração de referência. A janela segue os critérios da Embrapa Soja (Adegas e Gazziero, 2020, *Tecnologias de produção de soja*, cap. 12): até 30 °C, umidade acima de 60%, vento de 3 a 8 km/h (até 10 km/h só com ponta antideriva) e sem chuva nas 2 horas seguintes, com o vento de 10 m reduzido a 2 m pelo perfil da FAO-56. A previsão vem direto do Open-Meteo (CC BY 4.0), sem depender da API acordar; os avisos passam pela API (`/api/avisos`), que reduz a lista do INMET do país inteiro aos do lugar. Sem rede, a tela mostra a última previsão baixada, com a hora. A previsão do tempo não entra na estimativa de produtividade, que usa o clima observado das safras. As contas estão em `TempoCalculo.kt`.
- **Janela de plantio:** No Resumo, um cartão diz até quando a semeadura é permitida e o risco do ZARC hoje; o toque abre a tela completa. O calendário de semeadura e o vazio sanitário vêm da portaria da SDA/MAPA em uso (em novembro de 2026, a nº 1.579/2026), na região do estado em que o município fica (no Pará e no Maranhão o estado se divide em regiões, pelas listas de municípios da portaria). O risco climático vem da tábua de risco do Zoneamento Agrícola de Risco Climático (ZARC), dado aberto do Ministério da Agricultura: para o grupo de cultivar (I, II ou III) e a classe de água disponível no solo (AD1 a AD6) que o produtor escolhe, as janelas de 20, 30 e 40% de risco, decêndio a decêndio, numa linha do tempo de julho a junho, com o que fica fora do calendário marcado. Fora do calendário, plantar soja é proibido; fora do ZARC, é permitido, mas sem o Proagro e sem boa parte do crédito rural, e a tela mostra as duas regras sem decidir pelo produtor. Os dados vêm da API (`/api/plantio`), que os lê de `pesquisa/dados/plantio/` (conferidos toda semana por `coleta_plantio.py`, que passa para a portaria e a tábua novas quando elas saem); a escolha do grupo e do solo fica no aparelho e vale sem rede. As contas estão em `PlantioCalculo.kt`; os textos, em `res/values/strings.xml`.
- **Caderno da safra:** no Resumo, o caderno onde o produtor anota o plantio (cultivar e área), os insumos e as operações com o custo, a colheita e as vendas, por safra. O resumo mostra o custo por hectare e por saca colhida, a produtividade colhida ao lado da estimativa do app para o município, o preço médio de venda, o que falta vender e o resultado (vendas menos custos lançados). Cada data de plantio é conferida com o calendário de semeadura da portaria e com o ZARC do grupo e do solo escolhidos na janela de plantio. Os lançamentos ficam só no celular (arquivo na pasta do app, sem backup) e saem apenas se o produtor exportar a planilha (.csv, com ponto e vírgula e vírgula decimal, que o Excel em português abre direto). As contas estão em `CadernoCalculo.kt`, com testes.
- **Resumo para compartilhar:** no Resumo, o botão de compartilhar gera uma página com a produtividade esperada e o último dado do IBGE, o preço de hoje (da CONAB) e o resultado estimado por hectare (com os números do produtor quando ele os informou), a janela de plantio e o caderno da safra, e a entrega ao compartilhamento do Android: como imagem de 1080 × 1350 (o WhatsApp a mostra inteira) ou como PDF de uma página A4. A mesma função desenha as duas (`Relatorio.kt`), com as fontes e a ressalva de apoio à decisão no rodapé; o arquivo fica no cache do app e só sai pelo compartilhamento.
- **Leitura em voz alta:** os botões "Ouvir o resumo" e "Ouvir o tempo" leem a tela com a voz do próprio Android (TextToSpeech), no idioma do aparelho, para quem está na lavoura com as mãos ocupadas ou lê com dificuldade. As frases trocam as abreviações (kg/ha, °C, 7h) por palavras; a leitura para ao trocar de tela, e o app avisa quando o aparelho não tem voz instalada. O texto não sai do celular pelo app. Está em `Fala.kt`, com testes.
- **Preço da soja (Mercado):** o preço que o produtor recebe, publicado pela CONAB (a semana por região imediata e a média do mês no estado), o dólar do Banco Central (PTAX) e dois botões, que abrem a cotação do dia na página da Agrolink e a soja em Chicago. Até a 2.11.2 o app copiava as duas cotações; os termos das fontes não permitem republicá-las.
- **Alertas no celular:** pelo sino no alto da tela, o produtor liga o que quer receber por notificação: os avisos do INMET para o lugar da previsão, a próxima janela boa de pulverização (no máximo uma por dia, de dia, com ao menos 2 horas boas pelos critérios da Embrapa Soja) e o preço semanal da CONAB numa região do estado, quando ele chega ao preço-alvo (avisa de novo só depois de o preço cair abaixo dele). O próprio Android (JobScheduler) chama a conferência a cada 3 horas, com internet, mesmo com o app fechado; com tudo desligado, nada é agendado. A conferência usa as mesmas fontes das telas Tempo e Mercado e manda só o lugar da previsão (arredondado a ~1 km quando é o GPS) e o estado. O toque na notificação abre a aba do assunto. As regras de quando notificar estão em `AlertasCalculo.kt`, com testes; a conferência ponta a ponta é testada com Robolectric (`AlertasTest`).
- **Idioma do aparelho:** o app segue o idioma do celular, em português (o padrão) ou em inglês, com números e datas no formato de cada um ("1.234,5" e "14/11"; "1,234.5" e "Nov 14"); do Android 13 em diante, também dá para escolher o idioma só do app, nas configurações do sistema. Num aparelho em outro idioma, o app abre em português, a menos que o inglês esteja na lista de idiomas do aparelho. As frases que a API monta (fonte e avisos do preço e do custo, observação do plantio, legenda do mapa) vêm no mesmo idioma, pelo cabeçalho `Accept-Language` (`api_backend/idioma.py`); os avisos do INMET e a nota de um modelo do contador baixado seguem como as fontes publicam, em português. Preço em reais por saca de 60 kg nos dois idiomas. Os textos estão em `res/values/strings.xml` (português) e `res/values-en/strings.xml` (inglês), e os testes rodam com o português fixo (`qualifiers = "pt-rBR"` no Robolectric), mais os de `TempoTextosTest` e três capturas em inglês.
- **Integração Real-Time:** Conexão direta com modelo preditivo em FastAPI hospedado no Render, com dados atualizados pelas fontes MapBiomas, CHIRPS e ERA5-Land.

## Organização do código

Em `app/src/main/java/com/agrointeligencia/app/`, um arquivo por tela ou assunto:

| Arquivo | O que tem |
|---|---|
| `MainActivity.kt` | a atividade, o tema e o painel (`AgroDashboard`): abas, carga dos dados, cache, puxar para atualizar |
| `Resumo.kt` | atalho da Estimativa no campo, produtividade esperada da safra e simulador climático |
| `Viabilidade.kt` | receita, custo e margem com os números do produtor; resultado pelos dois rateios do custo |
| `Historico.kt` | gráfico da série do IBGE com a projeção e cartão por safra |
| `Mercado.kt` | preço da CONAB por região e no mês, dólar do Banco Central e os botões das cotações do dia |
| `Estados.kt` | os cinco estados do produto: o Pará como sempre, e `?uf=` para os outros |
| `Sobre.kt` | aviso de não afiliação, fontes, preço e custo, métricas da validação |
| `Tempo.kt`, `TempoCalculo.kt` | tela Tempo na lavoura e as contas da janela de pulverização |
| `Caderno.kt`, `CadernoCalculo.kt` | caderno da safra: lançamentos, resumo, conferência do plantio e planilha |
| `Fala.kt` | leitura em voz alta: a voz do Android e as frases faladas do resumo e do tempo |
| `Relatorio.kt` | resumo para compartilhar: texto, desenho da página, PDF e imagem |
| `Alertas.kt`, `AlertasCalculo.kt` | alertas no celular: tela, agenda, conferência em segundo plano e notificações |
| `Plantio.kt`, `PlantioCalculo.kt` | janela de plantio: calendário da portaria, ZARC e as contas das janelas |
| `EstimativaCampo.kt`, `CampoCalculo.kt`, `ContadorVagens.kt`, `AmostrasTreino.kt`, `AtualizaContador.kt` | Estimativa no campo e contador de vagens |
| `Municipio.kt`, `Localizacao.kt` | escolha do município (lista e GPS) e leitura da posição |
| `Safra.kt`, `PrecoDeReferencia.kt` | qual safra mostrar e qual preço oferecer: a CONAB semanal da região mais perto ou a média mensal do estado |
| `Comum.kt`, `FontesOficiais.kt`, `ApiService.kt` | formatos e peças comuns, fontes com link, cliente da API |

## Requisitos
- Android 8.0 (API 26) ou superior.
- Conexão de Internet (a Estimativa no campo funciona sem ela).
- Localização só para medir a área com o GPS e, se o produtor pedir, para a previsão do tempo no lugar dele, com a tela aberta; a câmera é a do próprio celular, sem permissão de câmera. Para a previsão, a posição sai do celular arredondada a cerca de 1 km, para o Open-Meteo e para a API do produto (avisos do INMET); a política de privacidade está publicada em [agrointeligencia/politica-de-privacidade](https://engsoft7.com.br/agrointeligencia/politica-de-privacidade/), e seu texto-fonte é [`loja/politica_de_privacidade.md`](loja/politica_de_privacidade.md).

## Publicação na Play Store

A publicação é feita pelos workflows do repositório, e não à mão no Android Studio:

1. Sobe-se `versionCode` e `versionName` em `app/build.gradle.kts`, num PR. O merge na `main` dispara `publica-versao.yml`, que cria a etiqueta e o Release da versão nova; o Zenodo arquiva o Release e dá a ele um DOI próprio.
2. `publica-apk.yml` compila o `.aab` e o `.apk` de release, assina os dois com a chave guardada nos segredos do repositório, anexa-os ao Release e envia o mesmo `.aab` à Google Play pela API oficial (`software/automacao_github/envia_play.py`), na faixa da variável `PLAY_FAIXA` ou, sem ela, na mais alta em que o app já tem versão. Sem o segredo da conta de serviço, o `.aab` fica no Release para o envio manual.
3. `envia-play.yml` reenvia o `.aab` de um Release já publicado (outra faixa, ou um envio que a loja recusou) e mantém a ficha da loja igual a [`loja/textos_da_loja.txt`](loja/textos_da_loja.txt): o merge na `main` que muda esse arquivo atualiza a ficha.

O ícone de 512 × 512 px que a loja pede está em `loja/icone_512.png`, desenhado com as mesmas camadas do ícone adaptativo (`res/drawable/ic_launcher_*.xml`); as capturas de tela atuais ficam na branch `capturas-de-tela`, geradas pelo workflow `capturas.yml`. O formulário de segurança dos dados e a classificação indicativa continuam sendo preenchidos no Play Console.

## Compilação

1. Abra a pasta `software/aplicativo_mobile` (a raiz do Gradle) no Android Studio, ou rode `./gradlew testDebugUnitTest assembleDebug` nela.
2. A compilação de release não precisa de nada no computador de quem a faz: a chave de assinatura fica só nos segredos do repositório e é usada por `publica-apk.yml`. Nem a chave (`*.jks`) nem `keystore.properties` entram no repositório.

## Licença

Código sob a licença MIT, como o resto do repositório: veja [`LICENSE`](../../LICENSE).

## Arquivos de manutenção

Os scripts `patch_offline_flag.py`, `patch_system_bars.py` e `patch_theme.py`,
nesta pasta, e os de `ferramentas/` são edições pontuais em `MainActivity.kt` que
já foram aplicadas; não fazem parte da compilação e não devem ser rodados de
novo. Os três `patch_*.py` ficam aqui, e não em `ferramentas/`, porque constam
da tabela de hashes do depósito no INPI. O que cada um fez está em
[`ferramentas/README.md`](ferramentas/README.md).
