package com.br.minhagrana;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.br.minhagrana.ContasFixture.corpoConta;
import static com.br.minhagrana.ContasFixture.criarConta;
import static com.br.minhagrana.ContasFixture.dinheiro;
import static com.br.minhagrana.ContasFixture.json;
import static com.br.minhagrana.ContasFixture.lancar;
import static com.br.minhagrana.ContasFixture.transferir;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@DisplayName("MG-111 / MG-50 QA-BE-06 Contas")
class ContasApiTest extends ApiTestSupport {
    private static final String CARD = "mg111";
    private static final List<String> TIPOS = List.of("CORRENTE", "POUPANCA", "CARTEIRA", "CARTAO_CREDITO",
            "INVESTIMENTO");

    @Test
    @DisplayName("MG-50 / TS-001 cria conta com saldo atual igual ao saldo inicial, em todos os tipos")
    void criaConta() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            for (String tipo : TIPOS) {
                var corpo = corpoConta("Conta " + tipo, tipo, new BigDecimal("1500.50"));
                corpo.put("cor", "#12805C");
                var resposta = expect(201, pages.contas.criar(token, json(corpo)));
                var conta = resposta.json();
                assertFalse(conta.path("id").asText().isBlank(), "id gerado");
                assertTrue(resposta.header("Location").endsWith("/contas/" + conta.path("id").asText()), "Location");
                assertEquals("Conta " + tipo, conta.path("nome").asText());
                assertEquals(tipo, conta.path("tipo").asText());
                assertEquals("#12805C", conta.path("cor").asText());
                assertFalse(conta.path("arquivada").asBoolean());
                assertEquals(0, new BigDecimal("1500.50").compareTo(dinheiro(conta.path("saldoInicial"))));
                assertEquals(0, new BigDecimal("1500.50").compareTo(dinheiro(conta.path("saldoAtual"))));
                assertNotNull(conta.path("criadoEm").textValue());
            }
        }
    }

    @Test
    @DisplayName("MG-50 / TS-001 aceita saldo inicial negativo e zero")
    void criaContaComSaldoNegativoEZero() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            var cartao = criarConta(pages, token, "Cartão", "CARTAO_CREDITO", "-250.75");
            var zerada = criarConta(pages, token, "Zerada", "CARTEIRA", "0");
            assertEquals(0, new BigDecimal("-250.75").compareTo(dinheiro(cartao.path("saldoAtual"))));
            assertEquals(0, BigDecimal.ZERO.compareTo(dinheiro(zerada.path("saldoAtual"))));
        }
    }

    @Test
    @DisplayName("MG-50 / TS-001 consulta, lista e edita a conta persistindo as mudanças")
    void consultaListaEEdita() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            var criada = criarConta(pages, token, "Original", "CORRENTE", "100.00");
            String id = criada.path("id").asText();
            assertEquals(criada, expect(200, pages.contas.detalhar(token, id)).json());
            assertEquals(List.of(id), ids(expect(200, pages.contas.listar(token, false)).json()));

            var corpo = corpoConta("Editada", "POUPANCA", new BigDecimal("100.00"));
            corpo.put("cor", "#AABBCC");
            var editada = expect(200, pages.contas.editar(token, id, json(corpo))).json();
            assertEquals("Editada", editada.path("nome").asText());
            assertEquals("POUPANCA", editada.path("tipo").asText());
            assertEquals("#AABBCC", editada.path("cor").asText());
            var consultada = expect(200, pages.contas.detalhar(token, id)).json();
            assertEquals("Editada", consultada.path("nome").asText());
            assertEquals("POUPANCA", consultada.path("tipo").asText());
        }
    }

    @Test
    @DisplayName("MG-50 / TS-002 saldo atual segue a RN04: pagos entram, pendentes e arquivamento não alteram")
    void saldoSegueRn04() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            String origem = criarConta(pages, token, "Origem", "CORRENTE", "1000.00").path("id").asText();
            String destino = criarConta(pages, token, "Destino", "POUPANCA", "-50.25").path("id").asText();

            expect(201, lancar(pages, token, origem, "RECEITA", "200.10", true));
            expect(201, lancar(pages, token, origem, "DESPESA", "50.05", true));
            expect(201, lancar(pages, token, origem, "DESPESA", "999.00", false));
            expect(201, lancar(pages, token, origem, "RECEITA", "888.00", false));
            expect(201, transferir(pages, token, origem, destino, "100.00"));

            // 1000,00 + 200,10 - 50,05 - 100,00 (transferência de saída); pendentes ficam de fora.
            verificarSaldo(token, origem, "1050.05");
            // -50,25 + 100,00 (transferência de entrada).
            verificarSaldo(token, destino, "49.75");

            expect(204, pages.contas.arquivar(token, origem));
            verificarSaldo(token, origem, "1050.05");
        }
    }

    @Test
    @DisplayName("MG-50 / TS-003 conta com lançamentos não é excluída (409); arquivar remove da lista padrão")
    void excluirComLancamentosEArquivar() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            String id = criarConta(pages, token, "Com lançamentos", "CORRENTE", "10.00").path("id").asText();
            expect(201, lancar(pages, token, id, "RECEITA", "5.00", true));

            assertProblem(expect(409, pages.contas.excluir(token, id)), 409, "conflito", "Conflito",
                    "/api/v1/contas/" + id);
            expect(200, pages.contas.detalhar(token, id));

            expect(204, pages.contas.arquivar(token, id));
            assertEquals(List.of(), ids(expect(200, pages.contas.listar(token, false)).json()));
            var todas = expect(200, pages.contas.listar(token, true)).json();
            assertEquals(List.of(id), ids(todas));
            assertTrue(todas.get(0).path("arquivada").asBoolean());
            assertTrue(expect(200, pages.contas.detalhar(token, id)).json().path("arquivada").asBoolean());

            expect(204, pages.contas.desarquivar(token, id));
            assertEquals(List.of(id), ids(expect(200, pages.contas.listar(token, false)).json()));
        }
    }

    @Test
    @DisplayName("MG-50 / TS-003 conta sem lançamentos é excluída (204) e deixa de existir")
    void excluiContaSemLancamentos() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            String id = criarConta(pages, token, "Descartável", "CARTEIRA", "0").path("id").asText();
            expect(204, pages.contas.excluir(token, id));
            expect(404, pages.contas.detalhar(token, id));
            assertEquals(List.of(), ids(expect(200, pages.contas.listar(token, true)).json()));
        }
    }

    @Test
    @DisplayName("MG-50 / TS-004 conta arquivada não recebe lançamento nem transferência (422)")
    void contaArquivadaNaoRecebeMovimentacao() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            String arquivada = criarConta(pages, token, "Arquivada", "CORRENTE", "100.00").path("id").asText();
            String ativa = criarConta(pages, token, "Ativa", "CORRENTE", "100.00").path("id").asText();
            expect(204, pages.contas.arquivar(token, arquivada));

            assertProblem(expect(422, lancar(pages, token, arquivada, "DESPESA", "1.00", true)), 422,
                    "regra-de-negócio", "Regra de negócio", "/api/v1/lancamentos");
            expect(422, transferir(pages, token, ativa, arquivada, "1.00"));
            expect(422, transferir(pages, token, arquivada, ativa, "1.00"));
            verificarSaldo(token, arquivada, "100.00");
            verificarSaldo(token, ativa, "100.00");

            expect(204, pages.contas.desarquivar(token, arquivada));
            expect(201, lancar(pages, token, arquivada, "DESPESA", "1.00", true));
            verificarSaldo(token, arquivada, "99.00");
        }
    }

    @Test
    @DisplayName("MG-50 / TS-005 conta de outro usuário responde 404 em GET, PUT, PATCH e DELETE")
    void contaDeOutroUsuario() throws Exception {
        try (var dona = ContaQa.criar(pages, CARD); var intrusa = ContaQa.criar(pages, CARD)) {
            String tokenDona = dona.access();
            String tokenIntrusa = intrusa.access();
            String id = criarConta(pages, tokenDona, "Privada", "CORRENTE", "10.00").path("id").asText();
            String rota = "/api/v1/contas/" + id;

            assertProblem(expect(404, pages.contas.detalhar(tokenIntrusa, id)), 404, "não-encontrado",
                    "Não encontrado", rota);
            expect(404, pages.contas.editar(tokenIntrusa, id, json(corpoConta("Invadida", "CORRENTE", 1))));
            expect(404, pages.contas.arquivar(tokenIntrusa, id));
            expect(404, pages.contas.desarquivar(tokenIntrusa, id));
            expect(404, pages.contas.excluir(tokenIntrusa, id));

            assertEquals(List.of(), ids(expect(200, pages.contas.listar(tokenIntrusa, true)).json()));
            var intacta = expect(200, pages.contas.detalhar(tokenDona, id)).json();
            assertEquals("Privada", intacta.path("nome").asText());
            assertFalse(intacta.path("arquivada").asBoolean());
        }
    }

    @Test
    @DisplayName("MG-50 / TS-006 nome duplicado responde 409, também na edição, e só vale por usuário")
    void nomeDuplicado() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD); var outro = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            criarConta(pages, token, "Nubank", "CORRENTE", "1.00");
            String segunda = criarConta(pages, token, "Itaú", "CORRENTE", "1.00").path("id").asText();

            var resposta = expect(409, pages.contas.criar(token, json(corpoConta("Nubank", "POUPANCA", 2))));
            assertProblem(resposta, 409, "conflito", "Conflito", "/api/v1/contas");
            assertProblem(expect(409, pages.contas.editar(token, segunda,
                    json(corpoConta("Nubank", "CORRENTE", 1)))), 409, "conflito", "Conflito",
                    "/api/v1/contas/" + segunda);
            expect(200, pages.contas.editar(token, segunda, json(corpoConta("Itaú", "POUPANCA", 1))));
            expect(201, pages.contas.criar(outro.access(), json(corpoConta("Nubank", "CORRENTE", 1))));
        }
    }

    @Test
    @DisplayName("MG-50 / TS-006 payload inválido responde 400 apontando o campo")
    void payloadInvalido() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            verificar400(token, "{}", "nome", "tipo", "saldoInicial");
            verificar400(token, "{\"nome\":\"X\",\"tipo\":\"CORRENTE\"}", "saldoInicial");
            verificar400(token, "{\"tipo\":\"CORRENTE\",\"saldoInicial\":1}", "nome");
            verificar400(token, json(corpoConta("", "CORRENTE", 1)), "nome");
            verificar400(token, json(corpoConta("N".repeat(61), "CORRENTE", 1)), "nome");
            verificar400(token, json(corpoConta("Tipo", "POUPANÇA", 1)), "tipo");
            verificar400(token, json(corpoConta("Decimais", "CORRENTE", new BigDecimal("1.234"))), "saldoInicial");
            var corInvalida = corpoConta("Cor", "CORRENTE", 1);
            for (String cor : List.of("red", "#12345", "#GGGGGG", "12805C")) {
                corInvalida.put("cor", cor);
                verificar400(token, json(corInvalida), "cor");
            }
            expect(400, pages.contas.criar(token, "{\"nome\":\"Texto\",\"tipo\":\"CORRENTE\",\"saldoInicial\":\"abc\"}"));
            expect(400, pages.contas.criar(token, "não é json"));
            assertEquals(List.of(), ids(expect(200, pages.contas.listar(token, true)).json()));
        }
    }

    @Test
    @DisplayName("MG-50 / TS-006 edição inválida responde 400 e preserva a conta")
    void edicaoInvalida() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            String id = criarConta(pages, token, "Estável", "CORRENTE", "5.00").path("id").asText();
            var resposta = expect(400, pages.contas.editar(token, id, json(corpoConta("", "CORRENTE", 5))));
            assertEquals("nome", resposta.json().path("erros").get(0).path("campo").asText());
            assertEquals("Estável", expect(200, pages.contas.detalhar(token, id)).json().path("nome").asText());
        }
    }

    @Test
    @DisplayName("MG-50 / OBR-02 bordas: nome de 1 e 60 caracteres e saldo no limite aceitos; 61 e 10 dígitos recusados")
    void valoresDeBorda() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            criarConta(pages, token, "A", "CARTEIRA", "0.01");
            criarConta(pages, token, "N".repeat(60), "CARTEIRA", "999999999.99");
            criarConta(pages, token, "Negativa", "CARTAO_CREDITO", "-999999999.99");
            verificar400(token, json(corpoConta("N".repeat(61), "CARTEIRA", 1)), "nome");
            verificar400(token, json(corpoConta("Dez dígitos", "CARTEIRA", new BigDecimal("1000000000.00"))),
                    "saldoInicial");
        }
    }

    @Test
    @DisplayName("MG-50 / TS-005 id malformado ou inexistente responde 404")
    void idInexistente() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            for (String id : List.of("abc", "000000000000000000000000")) {
                expect(404, pages.contas.detalhar(token, id));
                expect(404, pages.contas.excluir(token, id));
                expect(404, pages.contas.arquivar(token, id));
            }
        }
    }

    @Test
    @DisplayName("MG-50 / OBR-01 sem token todas as operações de contas respondem 401")
    void semToken() throws Exception {
        verificarNaoAutenticado(null);
    }

    @Test
    @DisplayName("MG-50 / OBR-01 token adulterado responde 401 em todas as operações de contas")
    void tokenInvalido() throws Exception {
        verificarNaoAutenticado("eyJhbGciOiJSUzI1NiJ9.e30.assinatura-invalida");
    }

    @Test
    @DisplayName("MG-50 / OBR-01 token expirado responde 401 em todas as operações de contas")
    void tokenExpirado() throws Exception {
        String token = System.getenv("MG46_TOKEN_EXPIRADO");
        assumeTrue(token != null && !token.isBlank(), "Defina MG46_TOKEN_EXPIRADO com um token emitido pela API alvo");
        var partes = token.split("\\.");
        assertEquals(3, partes.length, "A fixture deve ser um JWT");
        long expiracao = ApiResponse.JSON.readTree(Base64.getUrlDecoder().decode(partes[1])).path("exp").asLong();
        assertTrue(expiracao > 0 && Instant.ofEpochSecond(expiracao).isBefore(Instant.now().minusSeconds(60)),
                "Use um token expirado há mais de 60 segundos");
        verificarNaoAutenticado(token);
    }

    private void verificarNaoAutenticado(String token) throws Exception {
        String id = "000000000000000000000000";
        expect(401, pages.contas.listar(token, false));
        expect(401, pages.contas.criar(token, json(corpoConta("Sem token", "CORRENTE", 1))));
        expect(401, pages.contas.detalhar(token, id));
        expect(401, pages.contas.editar(token, id, json(corpoConta("Sem token", "CORRENTE", 1))));
        expect(401, pages.contas.excluir(token, id));
        expect(401, pages.contas.arquivar(token, id));
        expect(401, pages.contas.desarquivar(token, id));
    }

    private void verificarSaldo(String token, String id, String esperado) throws Exception {
        var conta = expect(200, pages.contas.detalhar(token, id)).json();
        assertEquals(0, new BigDecimal(esperado).compareTo(dinheiro(conta.path("saldoAtual"))),
                () -> "saldoAtual esperado " + esperado + " mas veio " + conta.path("saldoAtual"));
    }

    private void verificar400(String token, String corpo, String... campos) throws Exception {
        var resposta = expect(400, pages.contas.criar(token, corpo));
        assertProblem(resposta, 400, "dados-inválidos", "Dados inválidos", "/api/v1/contas");
        List<String> apontados = new ArrayList<>();
        resposta.json().path("erros").forEach(erro -> apontados.add(erro.path("campo").asText()));
        for (String campo : campos) {
            assertTrue(apontados.contains(campo), () -> "campo " + campo + " ausente em erros " + apontados);
        }
    }

    private static List<String> ids(JsonNode contas) {
        List<String> ids = new ArrayList<>();
        contas.forEach(conta -> ids.add(conta.path("id").asText()));
        return ids;
    }
}
