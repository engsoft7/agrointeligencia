# Preparação para a JOSS (Journal of Open Source Software)

Conferido em 13/12/2026 contra a documentação atual da JOSS
(<https://joss.readthedocs.io>): requisitos de submissão, formato do artigo,
critérios e lista de verificação da revisão e política de uso de IA.

## Quando submeter

A JOSS exige que o repositório esteja público há **mais de seis meses**, com
desenvolvimento ativo no período. O repositório ficou público em 09/07/2026;
submeter **a partir de 10/01/2027** evita qualquer dúvida sobre o "mais de".

## Artigo

- `paper/paper.md` e `paper/paper.bib`, em inglês, com as seções exigidas:
  Summary, Statement of need, State of the field, Software design, Research
  impact statement, AI usage disclosure, Acknowledgements e References.
- 1.196 palavras (limite da JOSS: 750 a 1.750).
- Cita o artigo do V Simpósio Internacional do NDAE (Santos; Moreira, 2026) e
  o depósito no Zenodo (10.5281/zenodo.21285918).
- Os DOIs do `paper.bib` foram conferidos no Crossref e no DataCite.
- O PDF de rascunho é gerado pelo workflow `artigo-joss.yml` (artefato da
  execução).

## Lista de verificação da revisão

| Item da JOSS | Situação |
|---|---|
| Licença OSI em arquivo de texto | OK: `LICENSE` (MIT) |
| Histórico público de mais de 6 meses, versões, issues e PRs | OK a partir de 10/01/2027; tags até v2.8.0 e PRs públicos |
| Instruções de instalação com dependências | OK no README; **ver pendência 1** |
| Exemplos de uso | OK: `docs/exemplos_de_uso.md` (novo) |
| Documentação da funcionalidade (API) | OK: OpenAPI em <https://api.engsoft7.com.br/docs> |
| Testes automatizados | OK: 259 testes Python + testes Android no GitHub Actions (`testes.yml`) |
| Guia de contribuição, relato de problemas e suporte | OK: `CONTRIBUTING.md` (novo) |
| Declaração de uso de IA no artigo | OK: seção "AI usage disclosure" |

## Pendências (decisão do autor)

1. **Empacotamento.** Os critérios da JOSS pedem instalação automatizada
   ("pip install" para Python). Hoje a API se instala por `requirements.txt`.
   Avaliar um `pyproject.toml` para a API ou um `Dockerfile`/`docker compose`
   que suba API e painel com um comando.
2. **Documentação em inglês.** A JOSS não exige inglês na documentação, mas os
   avaliadores precisam instalar e testar o software. O README está em
   português; um resumo em inglês no início ajudaria.
3. **Autoria.** O artigo do NDAE tem o orientador (Caio Carvalho Moreira) como
   coautor. Na JOSS, a autoria deve refletir quem contribuiu para o software;
   decidir se ele entra.
4. **Financiamento.** O artigo diz que não houve financiamento específico.
   Confirmar se houve bolsa (CAPES, FAPESPA ou outra) a declarar.
5. **Escala do uso de IA.** Dos 1.271 commits até 13/12/2026, 482 têm o Claude
   como autor e muitos outros trazem `Co-authored-by: Claude`. A declaração do
   artigo é completa, mas a JOSS pede que o artigo mostre as contribuições
   humanas (problema, desenho, decisões); revisar se a seção "Software design"
   deixa isso claro.
6. **Impacto.** A JOSS exige evidência de uso. Se houver números de instalação
   do aplicativo (Google Play Console) ou de acessos à API, acrescentá-los ao
   "Research impact statement".

## O que não muda

Este preparo não altera `api.py`, `EstimativaCampo.kt`, o DOI-conceito do
Zenodo (10.5281/zenodo.21285918) nem os arquivos do depósito no INPI.
