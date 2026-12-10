# minhagrana-testes-api: testes caixa-preta do MinhaGrana

Repositório: [JeanHeberth/minhagrana-testes-api](https://github.com/JeanHeberth/minhagrana-testes-api).
Os testes web ficam no projeto [minha-grana-web-teste](https://github.com/JeanHeberth/minha-grana-web-teste).

Testes de API (e, a partir da sprint 5, mobile) dos cards `[QA-API]`/`[QA-MOB]` do Jira (projeto MG),
no mesmo padrão do apiTestadoCodex: JUnit 6, `java.net.http.HttpClient` e Jackson, com objetos por
recurso em `src/test/java/com/br/minhagrana/pages`.

Requer Java 25 e a API no ar. Por padrão os testes usam a API local em `http://localhost:8089`, então
rodam direto pela IDE ou com `./gradlew test`. Para outro ambiente, defina `API_BASE_URL` com a raiz da
API, incluindo o context path quando houver. Os objetos de API acrescentam `/api/v1` às rotas de negócio.

```sh
./gradlew test
API_BASE_URL=http://100.83.72.100:9999/minhagrana-api ./gradlew test --tests '*SmokeApiTest'
```

O TS-002 compara `/v3/api-docs` com o contrato `minhagrana-openapi.yaml` do minhagrana-api. Ele usa
`API_CONTRACT_PATH` quando definida; senão procura `../minhagrana-api/` (repositórios lado a lado, como em
`~/Development/projetoMinhaGrana/`) e `../../api/minhagrana-api/` (`projetosDeTestes/minhagrana-testes-api`
e `api/minhagrana-api` sob a mesma pasta).
Sem o contrato, o TS-002 de contrato é ignorado com o motivo no relatório.

Os IDs dos cenários e as chaves do Jira aparecem nos nomes dos testes e no relatório em
`build/reports/tests/test/index.html`. Cenários bloqueados ficam com `@Disabled` e o motivo, até a
funcionalidade existir.

## Agentes e skills do Claude

Os agentes (`.claude/agents`) e as skills (`.claude/skills`) vêm do kit
[AgentesParaDesenvolvimento](https://github.com/JeanHeberth/AgentesParaDesenvolvimento)
e não são versionados aqui, assim como o `.env`.

### Contas

`ContasApiTest` (MG-111) automatiza os cenários TS-001 a TS-006, OBR-01 e OBR-02 do MG-50, com os objetos
`ContasPage`, `CategoriasPage` e `LancamentosPage` e a massa de `ContasFixture`. Cada teste cria usuários
sintéticos e os remove ao final. O cenário de token expirado usa a variável `MG46_TOKEN_EXPIRADO`, descrita
abaixo, e é ignorado quando ela não está definida.

```bash
./gradlew test --tests '*ContasApiTest'
```

### Categorias

`CategoriasApiTest` (MG-112) automatiza os cenários TS-001 a TS-009 do MG-54, com o objeto `CategoriasPage` e a
massa de `CategoriasFixture` (reaproveitável pelos testes de lançamentos). Cada teste cria usuários sintéticos e
os remove ao final.

```bash
./gradlew test --tests '*CategoriasApiTest'
```

### Criação de lançamento

`LancamentosCriacaoApiTest` (MG-113) automatiza os cenários TS-001 a TS-011 e OBR-01 a OBR-03 do MG-58 (`POST
/lancamentos` e `PATCH /lancamentos/{id}/pagar`), com o objeto `LancamentosPage` e a massa de `LancamentosFixture`.
A parte do TS-011 que esperava 422 para parcelas 2 e 48 está `@Disabled`: o MG-73 passou a criar o parcelamento,
testado pelos cenários do MG-74. Cada teste cria usuários sintéticos e os remove ao final. O cenário de token
expirado usa a variável `MG46_TOKEN_EXPIRADO`, como acima.

```bash
./gradlew test --tests '*LancamentosCriacaoApiTest'
```

### Listagem de lançamentos

`LancamentosListaApiTest` (MG-114) automatiza os cenários TS-001 a TS-010 e OBR-01 a OBR-03 do MG-62
(`GET /lancamentos`: filtros combinados, paginação, ordenação, totais e busca), com o objeto `LancamentosPage` e a
massa de `LancamentosFixture`. O teste de carga da RNF04 fica de fora. Cada teste cria usuários sintéticos e os
remove ao final. O cenário de token expirado usa a variável `MG46_TOKEN_EXPIRADO`, como acima.

```bash
./gradlew test --tests '*LancamentosListaApiTest'
```

### Edição e exclusão de lançamento

`LancamentosEdicaoApiTest` (MG-115) automatiza os cenários TS-001 a TS-012 e OBR-01 a OBR-03 do MG-66
(`GET`, `PUT` e `DELETE /lancamentos/{id}`), com o objeto `LancamentosPage` e a massa de `LancamentosFixture` e
`ContasFixture`. As transferências dos TS-007 e TS-012 são criadas por `POST /transferencias`, sem acesso ao banco.
Os escopos de parcelas ficam com os cenários do MG-74. Cada teste cria usuários sintéticos e os remove ao final.
O cenário de token expirado usa a variável `MG46_TOKEN_EXPIRADO`, como acima.

```bash
./gradlew test --tests '*LancamentosEdicaoApiTest'
```

### Transferências

`TransferenciasApiTest` (MG-116) automatiza os cenários TS-001 a TS-012 e OBR-01 a OBR-04 do MG-70 (`POST` e
`DELETE /transferencias`), com o objeto `TransferenciasPage` e a massa de `ContasFixture`. No TS-005, os totais do
`GET /lancamentos` são verificados; a parte de dashboard e relatórios está `@Disabled` até o MG-86 e o MG-90. Cada
teste cria usuários sintéticos e os remove ao final. O cenário de token expirado usa a variável
`MG46_TOKEN_EXPIRADO`, como acima.

```bash
./gradlew test --tests '*TransferenciasApiTest'
```

### Parcelamento

`ParcelamentoApiTest` (MG-117) automatiza os cenários TS-001 a TS-014 e OBR-01 a OBR-04 do MG-74 (`POST
/lancamentos` com `parcelas`, `DELETE /lancamentos/{id}?escopo=`, `PUT` e `PATCH /pagar` de uma parcela), com o
objeto `LancamentosPage` e a massa de `LancamentosFixture`, `ContasFixture` e `CategoriasFixture`. Cada teste cria
usuários sintéticos e os remove ao final. O cenário de token expirado usa a variável `MG46_TOKEN_EXPIRADO`, como
acima.

```bash
./gradlew test --tests '*ParcelamentoApiTest'
```

### Recuperação de senha

`RecuperacaoSenhaApiTest` (MG-118) automatiza os cenários TS-001 a TS-005 do MG-42 (`POST /auth/recuperar-senha` e
`POST /auth/redefinir-senha`), com os objetos `AuthPage` e `MailpitPage`. Cada teste cria usuários sintéticos, apaga
os e-mails que gerou e remove as contas ao final. Tokens e senhas não aparecem no relatório.

Os cenários precisam do Mailpit que recebe os e-mails da API (`MAILPIT_URL`, padrão `http://localhost:8025`); sem
ele, são ignorados com o motivo no relatório. Nunca aponte a API de teste para um SMTP real.

O TS-004 de link com mais de 30 minutos envelhece o link do usuário sintético direto no banco, em vez de esperar.
Ele só roda com `MG118_MONGO_URI` e `MG118_MONGO_DATABASE` (banco descartável da API de teste, com escrita) e com
`mongosh` no PATH; sem elas, é ignorado.

```bash
./gradlew test --tests '*RecuperacaoSenhaApiTest'
```

### Smoke, autenticação e perfil

```bash
./gradlew test --tests '*SmokeApiTest' --tests '*AuthApiTest' --tests '*PerfilApiTest'
```

Use uma API de teste com banco descartável. As suítes criam contas sintéticas e as removem após os testes.
Defina `API_CONTRACT_PATH` se o contrato do backend não estiver no caminho padrão.
Para executar os cenários de expiração de MG-38 e MG-46, injete um JWT já expirado e assinado
pela API alvo em `MG46_TOKEN_EXPIRADO`. Para consultar o MongoDB durante o teste de exclusão,
defina `MG46_MONGO_URI` e `MG46_MONGO_DATABASE` com acesso de leitura ao banco da API de teste.
O teste de consulta ao banco requer `mongosh` no PATH.
