# Automação de testes

- Este repositório, `minhagrana-testes-api`, guarda os testes caixa-preta do MinhaGrana (cards `[QA-API]` e `[QA-MOB]` do Jira, projeto MG). Testes unitários e de integração do backend ficam em `src/test` do minhagrana-api; os testes web ficam no projeto `minha-grana-web-teste`.
- Page Objects são obrigatórios em testes automatizados de interface web, mobile e API. Para APIs, use objetos por recurso que encapsulem rotas, métodos HTTP e cabeçalhos, em `src/test/java/com/br/minhagrana/pages`. Mantenha a preparação de dados e as asserções nos testes ou em fixtures. Os testes acessam a API exclusivamente por esses objetos.
- Uma classe por card de teste, com o ID no `@DisplayName` (`MG-n / TS-nnn ...`). Preserve os IDs de cenário e do Jira ao refatorar.
- Evidências (prints) vão direto no card do Jira, nunca no repositório.
- Ao abrir bugs ou alterar cards no Jira, abra antes o navegador visível para o usuário acompanhar em tempo real.

# Entrega para o desenvolvimento

Ao terminar uma implementação ou validação de teste, avise o agente `desenvolvedor-fullstack` como último passo, sem esperar o usuário repassar:

- **Passou:** informe o card de teste e o card de desenvolvimento vinculado (`[BE]`/`[FE]`). O fullstack finaliza o card de desenvolvimento.
- **Teve bug:** informe o número do card do bug (`MG-n`), o card de desenvolvimento vinculado e a branch ou o commit onde o bug foi encontrado. O fullstack faz a correção.
- **Reteste:** quando o fullstack terminar a correção, reteste o bug na branch dele, com evidências no card. Se passar, o bug segue para Concluído; se falhar, devolva ao fullstack com o que ainda falha. Nos dois casos, avise o fullstack do resultado do reteste.
