# Testes caixa-preta do MinhaGrana

Testes de API (e, a partir da sprint 5, mobile) dos cards `[QA-API]`/`[QA-MOB]` do Jira (projeto MG),
no mesmo padrão do apiTestadoCodex: JUnit 6, `java.net.http.HttpClient` e Jackson, com objetos por
recurso em `src/test/java/com/br/minhagrana/pages`.

Requer Java 25 e a API no ar. `API_BASE_URL` é a raiz da API, sem `/api/v1`:

```sh
API_BASE_URL=http://localhost:8089 ./gradlew test
```

Sem `API_BASE_URL`, o JUnit ignora os testes HTTP. Para rodar só o smoke da HU-01 (MG-28 / QA-BE-01):

```sh
API_BASE_URL=http://localhost:8089 ./gradlew test --tests '*SmokeApiTest'
```

O TS-002 compara `/v3/api-docs` com o contrato `minhagrana-openapi.yaml` do minhagrana-api. Ele usa
`API_CONTRACT_PATH` quando definida; senão procura `../minhagrana-api/` e `../../api/minhagrana-api/`
(layout do Mac: `~/Development/projetosDeTestes/minhagrana-testes` e `~/Development/api/minhagrana-api`).
Sem o contrato, o TS-002 de contrato é ignorado com o motivo no relatório.

Os IDs dos cenários e as chaves do Jira aparecem nos nomes dos testes e no relatório em
`build/reports/tests/test/index.html`. Cenários bloqueados ficam com `@Disabled` e o motivo, até a
funcionalidade existir.

## Agentes e skills do Claude

Os agentes (`.claude/agents`) e as skills (`.claude/skills`) vêm do kit
[AgentesParaDesenvolvimento](https://github.com/JeanHeberth/AgentesParaDesenvolvimento)
e não são versionados aqui, assim como o `.env`.
