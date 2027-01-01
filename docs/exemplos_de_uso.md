# Exemplos de uso / Usage examples

Exemplos reais, do mais simples ao mais completo. Os comandos partem da raiz do
repositório. / Real-world examples, from simplest to most complete. Commands
run from the repository root.

## 1. Consultar a API pública / Query the public API

A documentação interativa (OpenAPI) de todos os endpoints está em
<https://api.engsoft7.com.br/docs>. / Interactive OpenAPI documentation of
every endpoint is at <https://api.engsoft7.com.br/docs>.

```bash
# Municípios do Pará disponíveis / Available municipalities in Pará
curl "https://api.engsoft7.com.br/api/municipios"

# Estados disponíveis / Available states
curl "https://api.engsoft7.com.br/api/estados"

# Histórico observado, estimativa e margem de erro de um município
# Observed history, estimate and error margin for one municipality
curl "https://api.engsoft7.com.br/api/previsao/Paragominas"

# Preços de referência da soja / Soybean reference prices
curl "https://api.engsoft7.com.br/api/mercado"
```

Na resposta de `/api/previsao/{municipio}`, cada safra traz `rendimento_real`
(IBGE/PAM, kg/ha), `rendimento_predito` e `margem_erro`: o erro medido na
validação é devolvido junto com a estimativa. / In the
`/api/previsao/{municipio}` response, each season carries `rendimento_real`
(official yield, kg/ha), `rendimento_predito` and `margem_erro`: the error
measured in validation is returned together with the estimate.

## 2. Rodar a API e o painel localmente / Run the API and dashboard locally

```bash
python3.11 -m venv .venv && source .venv/bin/activate
pip install -r requirements.txt -r software/api_backend/requirements.txt
cd software/api_backend && uvicorn api:app --reload
# outra janela / another terminal:
cd software/dashboard_frontend && npm install && VITE_API_URL=http://127.0.0.1:8000 npm run dev
```

## 3. Conferir que o software funciona / Check that the software works

```bash
pip install pytest pandas requests
python -m pytest software pesquisa/09_contagem_por_imagem/test_ciclo_retreino.py -q
```

Resultado esperado / Expected result: todos os testes aprovados, alguns
pulados por dependerem de rede ou do Streamlit / all tests pass, a few are
skipped because they need network access or Streamlit.

## 4. Reproduzir um resultado da pesquisa / Reproduce a research result

As análises do estudo de caso no Pará usam as bases versionadas em
`pesquisa/dados/`. / The Pará case-study analyses use the datasets versioned
in `pesquisa/dados/`.

```bash
python3.12 -m venv .venv-pesquisa && source .venv-pesquisa/bin/activate
pip install -r requirements.txt -r requirements-pesquisa.txt
cd pesquisa/04_analise_para
python 01_compara_mascara_controlada.py   # Tabela 5 e Figura 5 / Table 5 and Figure 5
python 02_desempenho_base_completa.py     # Tabela 6 / Table 6
```

Os resultados são gravados em `results/` e podem ser comparados com os JSON
versionados na mesma pasta. A versão do scikit-learn é fixada em
`requirements.txt` porque versões a partir da 1.9 mudam o resultado do Random
Forest. / Results are written to `results/` and can be compared with the JSON
files versioned in the same folder. scikit-learn is pinned in
`requirements.txt` because versions 1.9+ change the Random Forest results.

## 5. Aplicativo Android / Android app

Instale pelo [Google Play](https://play.google.com/store/apps/details?id=com.agrointeligencia.app&hl=pt)
ou compile com `cd software/aplicativo_mobile && ./gradlew assembleDebug`.
O aplicativo funciona sem internet depois da primeira consulta e não pede
cadastro. / Install from Google Play or build with the command above. The app
works offline after the first query and requires no account.
