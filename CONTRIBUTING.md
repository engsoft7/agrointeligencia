# Como contribuir / How to contribute

*Português abaixo; English further down.*

## Português

Obrigado pelo interesse no AgroInteligência. Contribuições de pesquisadores,
técnicos, produtores e desenvolvedores são bem-vindas.

### Relatar um problema ou pedir ajuda

- Abra uma [issue](https://github.com/engsoft7/agrointeligencia/issues) com o
  que você fez, o que esperava e o que aconteceu. Diga a versão (por exemplo,
  `v2.8.0`) ou o endereço usado (painel, API ou aplicativo).
- Para dúvidas de uso, abra uma issue com o rótulo `question`.
- **Não** abra issue pública para falhas de segurança: siga o
  [SECURITY.md](SECURITY.md).

### Propor uma mudança

1. Faça um fork e crie um branch a partir de `main`.
2. Prepare o ambiente como no [README](README.md#executar-localmente).
3. Rode os testes antes de abrir o pull request:

   ```bash
   pip install pytest pandas requests
   python -m pytest software pesquisa/09_contagem_por_imagem/test_ciclo_retreino.py -q
   ```

   Para o aplicativo: `cd software/aplicativo_mobile && ./gradlew testDebugUnitTest`.
4. Abra o pull request descrevendo o que mudou e por quê. Os testes do GitHub
   Actions rodam automaticamente.

### Regras do repositório

- Não versione credenciais, tokens, chaves de assinatura (`*.jks`,
  `keystore.properties`) nem arquivos de ambiente.
- Não versione `**/data/data_cast.csv` (base de terceiros) nem a pasta `handoff/`.
- Números citados em artigos e na dissertação devem continuar reproduzíveis
  pelos scripts de `pesquisa/`; se uma mudança alterar um resultado, diga isso
  no pull request.
- Alguns arquivos fazem parte do registro de software no INPI e da versão
  depositada no Zenodo; mudanças neles são analisadas com mais cuidado pelo
  mantenedor.

## English

Thank you for your interest in AgroInteligência. Contributions from
researchers, extension technicians, farmers and developers are welcome.
Issues and pull requests may be written in English or Portuguese.

### Report a problem or seek support

- Open an [issue](https://github.com/engsoft7/agrointeligencia/issues)
  describing what you did, what you expected and what happened, including the
  version (e.g. `v2.8.0`) or the service used (dashboard, API or app).
- For usage questions, open an issue labelled `question`.
- Do **not** report security vulnerabilities in public issues; follow
  [SECURITY.md](SECURITY.md).

### Propose a change

1. Fork the repository and create a branch from `main`.
2. Set up the environment as described in the [README](README.md#executar-localmente).
3. Run the tests before opening a pull request (commands above).
4. Open a pull request explaining what changed and why. GitHub Actions runs the
   Python and Android test suites automatically.

### Repository rules

- Never commit credentials, tokens, signing keys or environment files.
- Do not commit third-party data excluded in `.gitignore`.
- Results quoted in papers must remain reproducible from the `pesquisa/`
  scripts; state in the pull request if a change alters any result.

## Conduta / Code of conduct

Seja respeitoso e objetivo. Comportamentos abusivos podem ser relatados ao
mantenedor de forma privada, pelo mesmo canal descrito no [SECURITY.md](SECURITY.md).
Be respectful and constructive. Abusive behaviour can be reported privately to
the maintainer through the channel described in [SECURITY.md](SECURITY.md).
