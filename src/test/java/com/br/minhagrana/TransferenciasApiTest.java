package com.br.minhagrana;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.br.minhagrana.ContasFixture.criarConta;
import static com.br.minhagrana.ContasFixture.dinheiro;
import static com.br.minhagrana.ContasFixture.json;
import static com.br.minhagrana.ContasFixture.lancar;
import static com.br.minhagrana.LancamentosFixture.totalLancamentos;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** MG-116 (AUT-API-06): cenários do card MG-70, transferências entre contas (HU-13). */
@DisplayName("MG-116 / MG-70 QA-BE-11 Transferências")
class TransferenciasApiTest extends ApiTestSupport {

    private static final String CARD = "mg116";
    private static final String ROTA = "/api/v1/transferencias";
    private static final String ROTA_LANCAMENTOS = "/api/v1/lancamentos";
    private static final String DATA = ContasFixture.DATA;
    private static final String ID_INEXISTENTE = "000000000000000000000000";
    private static final String MESMA_CONTA = "A origem e o destino da transferência devem ser contas diferentes.";
    private static final String CONTA_ARQUIVADA = "A conta está arquivada e não aceita transferências.";
    private static final List<String> LADOS = List.of("saida", "entrada");

    @Test
    @DisplayName("MG-70 / TS-001 transferência entre contas diferentes responde 201 com dois lançamentos ligados")
    void criarTransferencia() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            var resposta = expect(201, transferir(massa, massa.corpo("150.25")));
            var criada = resposta.json();
            String id = criada.path("id").asText();

            assertTrue(id.matches("[0-9a-f]{24}"), () -> "id da transferência: " + id);
            String local = resposta.header("Location");
            assertTrue(local != null && local.endsWith(ROTA + "/" + id), () -> "Location " + local);
            assertLado(criada.path("saida"), "TRANSFERENCIA_SAIDA", massa.origem(), "Origem QA", id, "150.25");
            assertLado(criada.path("entrada"), "TRANSFERENCIA_ENTRADA", massa.destino(), "Destino QA", id, "150.25");
            assertNotEquals(idDoLado(criada, "saida"), idDoLado(criada, "entrada"));
            for (String lado : LADOS) {
                assertEquals(id, detalhar(massa, idDoLado(criada, lado)).path("transferenciaId").asText(), lado);
            }
            assertSaldo("849.75", massa, massa.origem());
            assertSaldo("1150.25", massa, massa.destino());
            assertEquals(2, totalLancamentos(pages, massa.token()));
        }
    }

    @Test
    @DisplayName("MG-70 / TS-002 mesma conta de origem e destino responde 422 e nada é gravado")
    void mesmaConta() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            assertRegraDeNegocio(transferir(massa, alterado(massa, "contaDestinoId", massa.origem())), MESMA_CONTA);

            assertNadaGravado(massa);
        }
    }

    @Test
    @DisplayName("MG-70 / TS-003 conta arquivada como origem ou destino responde 422 e nada é gravado")
    void contaArquivada() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            String arquivada = massa.contaArquivada();

            for (String campo : List.of("contaOrigemId", "contaDestinoId")) {
                assertRegraDeNegocio(transferir(massa, alterado(massa, campo, arquivada)), CONTA_ARQUIVADA);
            }

            assertNadaGravado(massa);
            assertSaldo("1000.00", massa, arquivada);
        }
    }

    @Test
    @DisplayName("MG-70 / TS-004 DELETE de um lado em /lancamentos exclui os dois e restaura os saldos")
    void excluirUmLadoExcluiOsDois() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            for (String alvo : LADOS) {
                var criada = criar(massa, massa.corpo("70.00"));
                assertSaldo("930.00", massa, massa.origem());

                expect(204, pages.lancamentos.excluir(massa.token(), idDoLado(criada, alvo)));

                assertParExcluido(massa, criada);
                assertNadaGravado(massa);
            }
        }
    }

    @Test
    @DisplayName("MG-70 / TS-005 totais de GET /lancamentos no mês não somam transferências em receitas e despesas")
    void totaisSemTransferencia() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            expect(201, lancar(pages, massa.token(), massa.origem(), "RECEITA", "1000.00", true));
            expect(201, lancar(pages, massa.token(), massa.origem(), "DESPESA", "400.00", true));
            criar(massa, massa.corpo("250.00"));

            var pagina = expect(200, pages.lancamentos.listar(massa.token(), "2026-12-01", "2026-12-31")).json();

            assertEquals(4, pagina.path("totalElements").asInt(), "premissa: a transferência está no mês");
            assertDinheiro("1000.00", pagina.path("totais").path("receitas"));
            assertDinheiro("400.00", pagina.path("totais").path("despesas"));
            assertDinheiro("600.00", pagina.path("totais").path("resultado"));
        }
    }

    @Test
    @Disabled("Dashboard e relatórios não existem na API (MG-86 e MG-90, Sprint 3). "
            + "Os totais de GET /lancamentos são verificados no outro teste do TS-005.")
    @DisplayName("MG-70 / TS-005 dashboard e relatórios não somam transferências em receitas e despesas")
    void dashboardERelatoriosSemTransferencia() {
        fail("Implementar com os objetos de dashboard e relatórios quando o MG-86 e o MG-90 forem entregues");
    }

    @Test
    @DisplayName("MG-70 / TS-006 DELETE /transferencias/{id} com o id da resposta responde 204 e exclui os dois lados")
    void excluirPorIdDaTransferencia() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            var criada = criar(massa, massa.corpo("70.00"));
            String id = criada.path("id").asText();
            for (String lado : LADOS) {
                assertEquals(id, criada.path(lado).path("transferenciaId").asText(), lado);
            }

            expect(204, pages.transferencias.excluir(massa.token(), id));

            assertParExcluido(massa, criada);
            assertNadaGravado(massa);
            assertNaoEncontrado(pages.transferencias.excluir(massa.token(), id), ROTA + "/" + id);
        }
    }

    @Test
    @DisplayName("MG-70 / TS-006 id inexistente, de lançamento comum ou de outro usuário responde 404 e nada muda")
    void excluirIdQueNaoETransferenciaPropria() throws Exception {
        try (var qa1 = ContaQa.criar(pages, CARD); var qa2 = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa1);
            var outra = massa(qa2);
            String minha = criar(massa, massa.corpo("10.00")).path("id").asText();
            String comum = expect(201, lancar(pages, massa.token(), massa.origem(), "DESPESA", "5.00", true))
                    .json().path("id").asText();
            var alheia = criar(outra, outra.corpo("20.00"));

            for (String id : List.of(ID_INEXISTENTE, "nao-e-um-id", comum, alheia.path("id").asText())) {
                assertNaoEncontrado(pages.transferencias.excluir(massa.token(), id), ROTA + "/" + id);
            }

            assertEquals(3, totalLancamentos(pages, massa.token()), minha);
            assertEquals(2, totalLancamentos(pages, outra.token()));
            for (String lado : LADOS) {
                detalhar(outra, idDoLado(alheia, lado));
            }
            detalhar(massa, comum);
            assertSaldo("985.00", massa, massa.origem());
            assertSaldo("980.00", outra, outra.origem());
            assertSaldo("1020.00", outra, outra.destino());
        }
    }

    @Test
    @DisplayName("MG-70 / TS-007 os dois lançamentos têm a data informada; nos limites da RN14, 201")
    void datasNosLimites() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            for (String data : List.of(DATA, "2000-01-01", limiteSuperior().toString())) {
                var criada = criar(massa, alterado(massa, "data", data));
                for (String lado : LADOS) {
                    assertEquals(data, criada.path(lado).path("data").asText(), lado);
                    assertEquals(data, detalhar(massa, idDoLado(criada, lado)).path("data").asText(), lado);
                }
            }
        }
    }

    @Test
    @DisplayName("MG-70 / TS-007 data 1999-12-31 ou hoje + 5 anos + 1 dia responde 400 no campo data")
    void datasForaDosLimites() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            for (String data : List.of("1999-12-31", limiteSuperior().plusDays(1).toString())) {
                verificar400(transferir(massa, alterado(massa, "data", data)), "data");
            }

            assertNadaGravado(massa);
        }
    }

    @Test
    @DisplayName("MG-70 / TS-008 qualquer tipo de conta responde 201 e o saldo da origem pode ficar negativo")
    void tiposDeContaESaldoNegativo() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            var contas = new LinkedHashMap<String, String>();
            for (String tipo : List.of("CORRENTE", "CARTAO_CREDITO", "POUPANCA", "INVESTIMENTO", "CARTEIRA")) {
                contas.put(tipo, criarConta(pages, massa.token(), tipo, tipo, "0").path("id").asText());
            }

            for (var par : List.of(List.of("CORRENTE", "CARTAO_CREDITO"), List.of("POUPANCA", "INVESTIMENTO"),
                    List.of("CARTAO_CREDITO", "CARTEIRA"), List.of("INVESTIMENTO", "CORRENTE"),
                    List.of("CARTEIRA", "POUPANCA"))) {
                var corpo = massa.corpo("10.00");
                corpo.put("contaOrigemId", contas.get(par.get(0)));
                corpo.put("contaDestinoId", contas.get(par.get(1)));
                expect(201, transferir(massa, corpo));
            }

            String origem = criarConta(pages, massa.token(), "Pouco saldo", "CORRENTE", "100.00").path("id").asText();
            var corpo = massa.corpo("500.00");
            corpo.put("contaOrigemId", origem);
            expect(201, transferir(massa, corpo));

            assertSaldo("-400.00", massa, origem);
            assertSaldo("1500.00", massa, massa.destino());
        }
    }

    @Test
    @DisplayName("MG-70 / TS-009 propriedade antes da regra: mesma conta ou arquivada 422; com conta do qa2, 404")
    void propriedadeAntesDaRegra() throws Exception {
        try (var qa1 = ContaQa.criar(pages, CARD); var qa2 = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa1);
            var outra = massa(qa2);
            String arquivada = massa.contaArquivada();

            assertRegraDeNegocio(transferir(massa, alterado(massa, "contaDestinoId", massa.origem())), MESMA_CONTA);
            assertRegraDeNegocio(transferir(massa, alterado(massa, "contaOrigemId", arquivada)), CONTA_ARQUIVADA);
            for (var contas : List.of(List.of(arquivada, outra.origem()), List.of(outra.origem(), arquivada))) {
                var corpo = massa.corpo("1.00");
                corpo.put("contaOrigemId", contas.get(0));
                corpo.put("contaDestinoId", contas.get(1));
                assertNaoEncontrado(transferir(massa, corpo), ROTA);
            }

            assertNadaGravado(massa);
            assertNadaGravado(outra);
        }
    }

    @Test
    @DisplayName("MG-70 / TS-010 os dois lados nascem pagos, sem observação e já refletidos nos saldos (D1)")
    void ladosPagosSemObservacao() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            var criada = criar(massa, massa.corpo("30.00"));

            for (String lado : LADOS) {
                for (var lancamento : List.of(criada.path(lado), detalhar(massa, idDoLado(criada, lado)))) {
                    assertTrue(lancamento.path("pago").isBoolean() && lancamento.path("pago").asBoolean(), lado);
                    assertTrue(lancamento.has("observacao") && lancamento.path("observacao").isNull(), lado);
                }
            }
            assertSaldo("970.00", massa, massa.origem());
            assertSaldo("1030.00", massa, massa.destino());
        }
    }

    @Test
    @DisplayName("MG-70 / TS-011 descrição ausente ou em branco vira Transferência; informada perde as bordas (D3)")
    void descricaoDosDoisLados() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            assertDescricao(massa, criar(massa, massa.corpo("1.00")), "Transferência");
            assertDescricao(massa, criar(massa, alterado(massa, "descricao", "")), "Transferência");
            assertDescricao(massa, criar(massa, alterado(massa, "descricao", " ")), "Transferência");
            assertDescricao(massa, criar(massa, alterado(massa, "descricao", " Reserva ")), "Reserva");
            assertDescricao(massa, criar(massa, alterado(massa, "descricao", "d".repeat(120))), "d".repeat(120));
        }
    }

    @Test
    @DisplayName("MG-70 / TS-011 descrição com 121 caracteres ou 122 contando as bordas responde 400 (D3)")
    void descricaoAcimaDoLimite() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            for (String descricao : List.of("d".repeat(121), "  " + "d".repeat(118) + "  ")) {
                verificar400(transferir(massa, alterado(massa, "descricao", descricao)), "descricao");
            }

            assertNadaGravado(massa);
        }
    }

    @Test
    @DisplayName("MG-70 / TS-012 corpo inválido com conta inexistente responde 400 e não 404 (D5)")
    void validacaoAntesDaPropriedade() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            for (var caso : List.<Map.Entry<String, Object>>of(
                    Map.entry("valor", BigDecimal.ZERO),
                    Map.entry("data", "1999-12-31"),
                    Map.entry("contaOrigemId", "xyz"))) {
                var corpo = massa.corpo("1.00");
                corpo.put("contaDestinoId", ID_INEXISTENTE);
                corpo.put(caso.getKey(), caso.getValue());
                verificar400(transferir(massa, corpo), caso.getKey());
            }

            assertNadaGravado(massa);
        }
    }

    @Test
    @DisplayName("MG-70 / TS-012 conta inexistente ou de outro usuário responde 404; mesma conta arquivada, 422 (D5)")
    void contaAlheiaEMesmaContaArquivada() throws Exception {
        try (var qa1 = ContaQa.criar(pages, CARD); var qa2 = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa1);
            var outra = massa(qa2);

            for (String campo : List.of("contaOrigemId", "contaDestinoId")) {
                for (String conta : List.of(ID_INEXISTENTE, outra.origem())) {
                    assertNaoEncontrado(transferir(massa, alterado(massa, campo, conta)), ROTA);
                }
            }
            String arquivada = massa.contaArquivada();
            var corpo = massa.corpo("1.00");
            corpo.put("contaOrigemId", arquivada);
            corpo.put("contaDestinoId", arquivada);
            assertRegraDeNegocio(transferir(massa, corpo), MESMA_CONTA);

            assertNadaGravado(massa);
            assertNadaGravado(outra);
        }
    }

    @Test
    @DisplayName("MG-70 / OBR-01 sem token POST e DELETE respondem 401")
    void semToken() throws Exception {
        verificarNaoAutenticado(null);
    }

    @Test
    @DisplayName("MG-70 / OBR-02 token inválido responde 401 em POST e DELETE")
    void tokenInvalido() throws Exception {
        verificarNaoAutenticado("eyJhbGciOiJSUzI1NiJ9.e30.assinatura-invalida");
    }

    @Test
    @DisplayName("MG-70 / OBR-02 token expirado responde 401 em POST e DELETE")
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

    @Test
    @DisplayName("MG-70 / OBR-03 campo obrigatório ausente, nulo ou em formato inválido responde 400 no campo")
    void payloadInvalidoCampoACampo() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            for (String campo : List.of("contaOrigemId", "contaDestinoId", "valor", "data")) {
                var ausente = massa.corpo("1.00");
                ausente.remove(campo);
                verificar400(transferir(massa, ausente), campo);
                verificar400(transferir(massa, alterado(massa, campo, null)), campo);
            }
            for (var caso : List.of(Map.entry("contaOrigemId", "xyz"), Map.entry("contaDestinoId", "xyz"),
                    Map.entry("data", "2026-13-01"))) {
                verificar400(transferir(massa, alterado(massa, caso.getKey(), caso.getValue())), caso.getKey());
            }

            assertNadaGravado(massa);
        }
    }

    @Test
    @DisplayName("MG-70 / OBR-04 valores de borda: fora do limite 400 no campo valor, no limite 201")
    void valoresDeBorda() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            for (String valor : List.of("0", "-0.01", "0.001", "1000000000.00")) {
                verificar400(transferir(massa, massa.corpo(valor)), "valor");
            }
            assertNadaGravado(massa);

            for (String valor : List.of("0.01", "999999999.99")) {
                var criada = criar(massa, massa.corpo(valor));
                for (String lado : LADOS) {
                    assertDinheiro(valor, criada.path(lado).path("valor"));
                }
            }
        }
    }

    private Massa massa(ContaQa qa) throws Exception {
        String token = qa.access();
        return new Massa(token, novaConta(token, "Origem QA"), novaConta(token, "Destino QA"));
    }

    private String novaConta(String token, String nome) throws Exception {
        return criarConta(pages, token, nome, "CORRENTE", "1000.00").path("id").asText();
    }

    /** Usuário sintético com duas contas correntes de saldo inicial 1000. */
    private final class Massa {
        private final String token;
        private final String origem;
        private final String destino;

        private Massa(String token, String origem, String destino) {
            this.token = token;
            this.origem = origem;
            this.destino = destino;
        }

        String token() {
            return token;
        }

        String origem() {
            return origem;
        }

        String destino() {
            return destino;
        }

        String contaArquivada() throws Exception {
            String id = novaConta(token, "Arquivada QA");
            expect(204, pages.contas.arquivar(token, id));
            return id;
        }

        /** Corpo válido do POST, sem descrição. */
        Map<String, Object> corpo(String valor) {
            var corpo = new LinkedHashMap<String, Object>();
            corpo.put("contaOrigemId", origem);
            corpo.put("contaDestinoId", destino);
            corpo.put("valor", new BigDecimal(valor));
            corpo.put("data", DATA);
            return corpo;
        }
    }

    private static Map<String, Object> alterado(Massa massa, String campo, Object valor) {
        var corpo = massa.corpo("1.00");
        corpo.put(campo, valor);
        return corpo;
    }

    private ApiResponse transferir(Massa massa, Map<String, Object> corpo) throws Exception {
        return pages.transferencias.criar(massa.token(), json(corpo));
    }

    private JsonNode criar(Massa massa, Map<String, Object> corpo) throws Exception {
        return expect(201, transferir(massa, corpo)).json();
    }

    private static String idDoLado(JsonNode transferencia, String lado) {
        return transferencia.path(lado).path("id").asText();
    }

    private static LocalDate limiteSuperior() {
        return LocalDate.now(ZoneId.of("America/Sao_Paulo")).plusYears(5);
    }

    private JsonNode detalhar(Massa massa, String id) throws Exception {
        return expect(200, pages.lancamentos.detalhar(massa.token(), id)).json();
    }

    private static void assertLado(JsonNode lado, String tipo, String contaId, String contaNome, String transferenciaId,
            String valor) {
        assertEquals(tipo, lado.path("tipo").asText());
        assertEquals(contaId, lado.path("conta").path("id").asText(), tipo);
        assertEquals(contaNome, lado.path("conta").path("nome").asText(), tipo);
        assertEquals(transferenciaId, lado.path("transferenciaId").asText(), tipo);
        assertDinheiro(valor, lado.path("valor"));
        assertEquals(DATA, lado.path("data").asText(), tipo);
        assertTrue(lado.path("categoria").isNull(), tipo + " sem categoria");
        assertFalse(lado.has("usuarioId"), "usuarioId não é exposto");
    }

    private void assertDescricao(Massa massa, JsonNode transferencia, String esperada) throws Exception {
        for (String lado : LADOS) {
            assertEquals(esperada, transferencia.path(lado).path("descricao").asText(), lado);
            assertEquals(esperada, detalhar(massa, idDoLado(transferencia, lado)).path("descricao").asText(), lado);
        }
    }

    private void assertParExcluido(Massa massa, JsonNode transferencia) throws Exception {
        for (String lado : LADOS) {
            String id = idDoLado(transferencia, lado);
            assertNaoEncontrado(pages.lancamentos.detalhar(massa.token(), id), ROTA_LANCAMENTOS + "/" + id);
        }
    }

    /** Nenhum lançamento do usuário e as contas da massa no saldo inicial. */
    private void assertNadaGravado(Massa massa) throws Exception {
        assertEquals(0, totalLancamentos(pages, massa.token()), "lançamentos gravados");
        assertSaldo("1000.00", massa, massa.origem());
        assertSaldo("1000.00", massa, massa.destino());
    }

    private void assertSaldo(String esperado, Massa massa, String contaId) throws Exception {
        assertDinheiro(esperado, expect(200, pages.contas.detalhar(massa.token(), contaId)).json().path("saldoAtual"));
    }

    private static void assertDinheiro(String esperado, JsonNode obtido) {
        assertTrue(obtido.isNumber(), () -> "valor numérico esperado, obtido " + obtido);
        assertEquals(0, new BigDecimal(esperado).compareTo(dinheiro(obtido)),
                () -> "esperado " + esperado + ", obtido " + obtido);
    }

    private static void assertNaoEncontrado(ApiResponse resposta, String instancia) throws Exception {
        assertProblem(expect(404, resposta), 404, "não-encontrado", "Não encontrado", instancia);
    }

    private static void assertRegraDeNegocio(ApiResponse resposta, String detalhe) throws Exception {
        assertProblem(expect(422, resposta), 422, "regra-de-negócio", "Regra de negócio", ROTA);
        assertEquals(detalhe, resposta.json().path("detail").asText());
    }

    private static void verificar400(ApiResponse resposta, String campo) throws Exception {
        assertProblem(expect(400, resposta), 400, "dados-inválidos", "Dados inválidos", ROTA);
        var apontados = new ArrayList<String>();
        resposta.json().path("erros").forEach(erro -> apontados.add(erro.path("campo").asText()));
        assertEquals(List.of(campo), apontados.stream().distinct().toList(), "campos em erros");
    }

    private void verificarNaoAutenticado(String token) throws Exception {
        expect(401, pages.transferencias.criar(token, "{}"));
        expect(401, pages.transferencias.excluir(token, ID_INEXISTENTE));
    }
}
