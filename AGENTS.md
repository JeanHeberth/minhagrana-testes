# Automação de testes

- Este repositório guarda os testes caixa-preta do MinhaGrana (cards `[QA-API]` e `[QA-MOB]` do Jira, projeto MG). Testes unitários e de integração do backend ficam em `src/test` do minhagrana-api.
- Page Objects são obrigatórios em testes automatizados de interface web, mobile e API. Para APIs, use objetos por recurso que encapsulem rotas, métodos HTTP e cabeçalhos, em `src/test/java/com/br/minhagrana/pages`. Mantenha a preparação de dados e as asserções nos testes ou em fixtures. Os testes acessam a API exclusivamente por esses objetos.
- Uma classe por card de teste, com o ID no `@DisplayName` (`MG-n / TS-nnn ...`). Preserve os IDs de cenário e do Jira ao refatorar.
- Evidências (prints) vão direto no card do Jira, nunca no repositório.
