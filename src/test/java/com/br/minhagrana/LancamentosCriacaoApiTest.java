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

import static com.br.minhagrana.CategoriasFixture.criarCategoria;
import static com.br.minhagrana.ContasFixture.categoria;
import static com.br.minhagrana.ContasFixture.criarConta;
import static com.br.minhagrana.ContasFixture.dinheiro;
import static com.br.minhagrana.ContasFixture.json;
import static com.br.minhagrana.LancamentosFixture.corpoLancamento;
import static com.br.minhagrana.LancamentosFixture.totalLancamentos;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@DisplayName("MG-113 / MG-58 QA-BE-08 Criação de lançamento")
class LancamentosCriacaoApiTest extends ApiTestSupport {
    private static final String CARD = "mg113";
    private static final String ROTA = "/api/v1/lancamentos";
    private static final String DATA = ContasFixture.DATA;
    private static final String ID_INEXISTENTE = "000000000000000000000000";
    private static final String CONTA_ARQUIVADA = "A conta está arquivada e não aceita lançamentos.";
    private static final String CATEGORIA_DESATIVADA = "A categoria está desativada e não aceita lançamentos.";
    private static final String TIPO_DIFERENTE = "O tipo da categoria deve ser igual ao do lançamento.";

    @Test
    @DisplayName("MG-58 / TS-001 despesa paga responde 201 com Location e reduz o saldo")
    void despesaPagaReduzSaldo() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa, "1000.00");
            var resposta = expect(201, criar(massa, massa.despesa("100.00", DATA)));
            var criado = resposta.json();
            String id = criado.path("id").asText();
            assertFalse(id.isBlank(), "id gerado");
            assertTrue(resposta.header("Location").endsWith(ROTA + "/" + id), "Location " + resposta.header("Location"));
            assertEquals("DESPESA", criado.path("tipo").asText());
            assertEquals("Lançamento QA", criado.path("descricao").asText());
            assertValor("100.00", criado.path("valor"));
            assertEquals(DATA, criado.path("data").asText());
            assertTrue(criado.path("pago").asBoolean(), "pago é o padrão");
            assertEquals(massa.contaId(), criado.path("conta").path("id").asText());
            assertEquals(massa.categoriaDespesa(), criado.path("categoria").path("id").asText());
            assertEquals(criado, expect(200, pages.lancamentos.detalhar(massa.token(), id)).json());
            assertSaldo(massa, "900.00");
        }
    }

    @Test
    @DisplayName("MG-58 / TS-002 valor 0, negativo, com 3 casas ou acima do máximo responde 400 no campo valor")
    void valorInvalido() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa, "1000.00");
            for (String valor : List.of("0", "-1", "0.001", "1000000000.00")) {
                verificar400(criar(massa, massa.despesa(valor, DATA)), "valor");
            }
            assertEquals(0, totalLancamentos(pages, massa.token()), "nenhum lançamento criado");
            assertSaldo(massa, "1000.00");
        }
    }

    @Test
    @DisplayName("MG-58 / TS-002 valores limite 0,01 e 999.999.999,99 respondem 201")
    void valorNoLimite() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa, "0");
            for (String valor : List.of("0.01", "999999999.99")) {
                var criado = expect(201, criar(massa, massa.despesa(valor, DATA))).json();
                assertValor(valor, criado.path("valor"));
            }
            assertEquals(2, totalLancamentos(pages, massa.token()));
            assertSaldo(massa, "-1000000000.00");
        }
    }

    @Test
    @DisplayName("MG-58 / TS-003 data 31/12/1999 ou hoje + 5 anos + 1 dia responde 400 no campo data")
    void dataForaDoLimite() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa, "100.00");
            for (String data : List.of("1999-12-31", limiteSuperior().plusDays(1).toString())) {
                verificar400(criar(massa, massa.despesa("1.00", data)), "data");
            }
            assertEquals(0, totalLancamentos(pages, massa.token()), "nenhum lançamento criado");
        }
    }

    @Test
    @DisplayName("MG-58 / TS-003 datas limite 01/01/2000 e hoje + 5 anos respondem 201")
    void dataNoLimite() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa, "100.00");
            for (String data : List.of("2000-01-01", limiteSuperior().toString())) {
                var criado = expect(201, criar(massa, massa.despesa("1.00", data))).json();
                assertEquals(data, criado.path("data").asText());
            }
            assertEquals(2, totalLancamentos(pages, massa.token()));
        }
    }

    @Test
    @DisplayName("MG-58 / TS-004 categoria de tipo diferente do lançamento responde 422")
    void categoriaDeOutroTipo() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa, "100.00");
            verificar422(criar(massa,
                    corpoLancamento("DESPESA", "10.00", DATA, massa.contaId(), massa.categoriaReceita())),
                    TIPO_DIFERENTE);
            verificar422(criar(massa,
                    corpoLancamento("RECEITA", "10.00", DATA, massa.contaId(), massa.categoriaDespesa())),
                    TIPO_DIFERENTE);
            assertEquals(0, totalLancamentos(pages, massa.token()), "nenhum lançamento criado");
            assertSaldo(massa, "100.00");
        }
    }

    @Test
    @DisplayName("MG-58 / TS-005 despesa em conta arquivada responde 422 sem alterar o saldo")
    void contaArquivada() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa, "300.00");
            expect(204, pages.contas.arquivar(massa.token(), massa.contaId()));
            verificar422(criar(massa, massa.despesa("10.00", DATA)), CONTA_ARQUIVADA);
            assertEquals(0, totalLancamentos(pages, massa.token()), "nenhum lançamento criado");
            assertSaldo(massa, "300.00");
        }
    }

    @Test
    @DisplayName("MG-58 / TS-006 lançamento pendente não altera o saldo até PATCH /pagar")
    void pendenteSoAlteraSaldoDepoisDePago() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa, "500.00");
            var criado = criarPendente(massa, "80.00", DATA);
            assertFalse(criado.path("pago").asBoolean());
            assertSaldo(massa, "500.00");

            var pago = expect(200, pages.lancamentos.pagar(massa.token(), criado.path("id").asText(), null)).json();
            assertTrue(pago.path("pago").asBoolean());
            assertSaldo(massa, "420.00");
        }
    }

    @Test
    @DisplayName("MG-58 / TS-007 reteste do MG-50 TS-004: conta arquivada recusa receita, despesa e pendente (RN07)")
    void contaArquivadaRecusaTodosOsLancamentos() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa, "300.00");
            expect(201, criar(massa, massa.despesa("100.00", DATA)));
            expect(204, pages.contas.arquivar(massa.token(), massa.contaId()));
            long antes = totalLancamentos(pages, massa.token());

            var pendente = massa.despesa("10.00", DATA);
            pendente.put("pago", false);
            var receita = corpoLancamento("RECEITA", "10.00", DATA, massa.contaId(), massa.categoriaReceita());
            for (var corpo : List.of(massa.despesa("10.00", DATA), receita, pendente)) {
                verificar422(criar(massa, corpo), CONTA_ARQUIVADA);
            }

            assertEquals(antes, totalLancamentos(pages, massa.token()), "total de lançamentos inalterado");
            var conta = expect(200, pages.contas.detalhar(massa.token(), massa.contaId())).json();
            assertTrue(conta.path("arquivada").asBoolean());
            assertValor("200.00", conta.path("saldoAtual"));
        }
    }

    @Test
    @DisplayName("MG-58 / TS-008 POST válido responde 201 sem o campo alertaOrcamento")
    void semAlertaDeOrcamento() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa, "100.00");
            var despesa = expect(201, criar(massa, massa.despesa("10.00", DATA))).json();
            var receita = expect(201, criar(massa,
                    corpoLancamento("RECEITA", "10.00", DATA, massa.contaId(), massa.categoriaReceita()))).json();
            assertFalse(despesa.has("alertaOrcamento"), "despesa sem alertaOrcamento");
            assertFalse(receita.has("alertaOrcamento"), "receita sem alertaOrcamento");
        }
    }

    @Test
    @DisplayName("MG-58 / TS-009 pagar com data válida troca a data, marca como pago e altera o saldo")
    void pagarComData() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa, "500.00");
            String id = criarPendente(massa, "100.00", "2026-12-01").path("id").asText();
            var pago = expect(200, pages.lancamentos.pagar(massa.token(), id, json(Map.of("data", "2026-12-05"))))
                    .json();
            assertTrue(pago.path("pago").asBoolean());
            assertEquals("2026-12-05", pago.path("data").asText());
            assertEquals(pago, expect(200, pages.lancamentos.detalhar(massa.token(), id)).json());
            assertSaldo(massa, "400.00");
        }
    }

    @Test
    @DisplayName("MG-58 / TS-009 pagar sem body mantém a data do lançamento")
    void pagarSemBody() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa, "500.00");
            String id = criarPendente(massa, "10.00", "2026-12-02").path("id").asText();
            var pago = expect(200, pages.lancamentos.pagar(massa.token(), id, null)).json();
            assertTrue(pago.path("pago").asBoolean());
            assertEquals("2026-12-02", pago.path("data").asText());
            assertSaldo(massa, "490.00");
        }
    }

    @Test
    @DisplayName("MG-58 / TS-009 pagar com data fora da RN14 responde 400 no campo data e o lançamento segue pendente")
    void pagarComDataForaDoLimite() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa, "500.00");
            String id = criarPendente(massa, "10.00", DATA).path("id").asText();
            for (String data : List.of("1999-12-31", limiteSuperior().plusDays(1).toString())) {
                var resposta = pages.lancamentos.pagar(massa.token(), id, json(Map.of("data", data)));
                verificar400(resposta, ROTA + "/" + id + "/pagar", "data");
            }
            var atual = expect(200, pages.lancamentos.detalhar(massa.token(), id)).json();
            assertFalse(atual.path("pago").asBoolean());
            assertEquals(DATA, atual.path("data").asText());
            assertSaldo(massa, "500.00");
        }
    }

    @Test
    @DisplayName("MG-58 / TS-010 categoria personalizada desativada responde 422 e nada é criado")
    void categoriaDesativada() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa, "100.00");
            String categoriaId = criarCategoria(pages, massa.token(), "Desativada QA", "DESPESA").path("id").asText();
            expect(204, pages.categorias.desativar(massa.token(), categoriaId));
            verificar422(criar(massa, corpoLancamento("DESPESA", "10.00", DATA, massa.contaId(), categoriaId)),
                    CATEGORIA_DESATIVADA);
            assertEquals(0, totalLancamentos(pages, massa.token()), "nenhum lançamento criado");
            assertSaldo(massa, "100.00");
        }
    }

    @Test
    @DisplayName("MG-58 / TS-010 categoria de outro usuário responde 404 e nada é criado")
    void categoriaDeOutroUsuario() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD); var outro = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa, "100.00");
            String alheia = criarCategoria(pages, outro.access(), "Alheia QA", "DESPESA").path("id").asText();
            verificar404(criar(massa, corpoLancamento("DESPESA", "10.00", DATA, massa.contaId(), alheia)), ROTA);
            assertEquals(0, totalLancamentos(pages, massa.token()), "nenhum lançamento criado");
        }
    }

    @Test
    @DisplayName("MG-58 / TS-011 parcelas 1 ou 49 respondem 400 no campo parcelas")
    void parcelasForaDoIntervalo() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa, "100.00");
            for (int parcelas : List.of(1, 49)) {
                var corpo = massa.despesa("100.00", DATA);
                corpo.put("parcelas", parcelas);
                verificar400(criar(massa, corpo), "parcelas");
            }
            assertEquals(0, totalLancamentos(pages, massa.token()), "nenhum lançamento criado");
        }
    }

    @Test
    @Disabled("Superado pelo MG-73: parcelas de 2 a 48 passaram a criar o parcelamento (201). "
            + "Os cenários do parcelamento são do MG-74.")
    @DisplayName("MG-58 / TS-011 parcelas 2 ou 48 respondem 422 Parcelamento ainda não disponível")
    void parcelamentoIndisponivel() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa, "100.00");
            for (int parcelas : List.of(2, 48)) {
                var corpo = massa.despesa("100.00", DATA);
                corpo.put("parcelas", parcelas);
                verificar422(criar(massa, corpo), "Parcelamento ainda não disponível");
            }
            assertEquals(0, totalLancamentos(pages, massa.token()), "nenhum lançamento criado");
        }
    }

    @Test
    @DisplayName("MG-58 / OBR-01 sem token criar e pagar respondem 401")
    void semToken() throws Exception {
        verificarNaoAutenticado(null);
    }

    @Test
    @DisplayName("MG-58 / OBR-01 token adulterado responde 401 ao criar e pagar")
    void tokenInvalido() throws Exception {
        verificarNaoAutenticado("eyJhbGciOiJSUzI1NiJ9.e30.assinatura-invalida");
    }

    @Test
    @DisplayName("MG-58 / OBR-01 token expirado responde 401 ao criar e pagar")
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
    @DisplayName("MG-58 / OBR-02 conta e lançamento de outro usuário, ou inexistentes, respondem 404 (RN05)")
    void recursoDeOutroUsuario() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD); var outro = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa, "100.00");
            var alheia = massa(outro, "100.00");
            String lancamentoAlheio = criarPendente(alheia, "10.00", DATA).path("id").asText();

            verificar404(criar(massa,
                    corpoLancamento("DESPESA", "10.00", DATA, alheia.contaId(), massa.categoriaDespesa())), ROTA);
            for (String id : List.of(lancamentoAlheio, ID_INEXISTENTE)) {
                verificar404(pages.lancamentos.pagar(massa.token(), id, null), ROTA + "/" + id + "/pagar");
            }

            assertEquals(0, totalLancamentos(pages, massa.token()), "nenhum lançamento criado");
            var intocado = expect(200, pages.lancamentos.detalhar(alheia.token(), lancamentoAlheio)).json();
            assertFalse(intocado.path("pago").asBoolean(), "lançamento alheio segue pendente");
            assertSaldo(alheia, "100.00");
        }
    }

    @Test
    @DisplayName("MG-58 / OBR-03 payload inválido responde 400 apontando o campo")
    void payloadInvalido() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa, "100.00");
            var casos = new LinkedHashMap<Map<String, Object>, String>();
            casos.put(alterado(massa, "tipo", null), "tipo");
            casos.put(alterado(massa, "tipo", "TRANSFERENCIA_SAIDA"), "tipo");
            casos.put(alterado(massa, "descricao", ""), "descricao");
            casos.put(alterado(massa, "descricao", "d".repeat(121)), "descricao");
            casos.put(alterado(massa, "contaId", "abc"), "contaId");
            casos.put(alterado(massa, "categoriaId", "abc"), "categoriaId");
            casos.put(alterado(massa, "data", null), "data");
            casos.put(alterado(massa, "observacao", "o".repeat(501)), "observacao");
            for (var caso : casos.entrySet()) {
                verificar400(criar(massa, caso.getKey()), caso.getValue());
            }
            assertEquals(0, totalLancamentos(pages, massa.token()), "nenhum lançamento criado");
        }
    }

    @Test
    @DisplayName("MG-58 / OBR-03 descrição com 120 e observação com 500 caracteres são aceitas")
    void textosNoLimite() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa, "100.00");
            var corpo = massa.despesa("10.00", DATA);
            corpo.put("descricao", "d".repeat(120));
            corpo.put("observacao", "o".repeat(500));
            var criado = expect(201, criar(massa, corpo)).json();
            assertEquals("d".repeat(120), criado.path("descricao").asText());
            assertEquals("o".repeat(500), criado.path("observacao").asText());
        }
    }

    private record Massa(String token, String contaId, String categoriaDespesa, String categoriaReceita) {
        Map<String, Object> despesa(String valor, String data) {
            return corpoLancamento("DESPESA", valor, data, contaId, categoriaDespesa);
        }
    }

    private Massa massa(ContaQa qa, String saldoInicial) throws Exception {
        String token = qa.access();
        String contaId = criarConta(pages, token, "Conta QA", "CORRENTE", saldoInicial).path("id").asText();
        return new Massa(token, contaId, categoria(pages, token, "DESPESA"), categoria(pages, token, "RECEITA"));
    }

    private ApiResponse criar(Massa massa, Map<String, Object> corpo) throws Exception {
        return pages.lancamentos.criar(massa.token(), json(corpo));
    }

    private JsonNode criarPendente(Massa massa, String valor, String data) throws Exception {
        var corpo = massa.despesa(valor, data);
        corpo.put("pago", false);
        return expect(201, criar(massa, corpo)).json();
    }

    private static Map<String, Object> alterado(Massa massa, String campo, Object valor) {
        var corpo = massa.despesa("10.00", DATA);
        corpo.put(campo, valor);
        return corpo;
    }

    /** Hoje + 5 anos no fuso que a API usa para a RN14. */
    private static LocalDate limiteSuperior() {
        return LocalDate.now(ZoneId.of("America/Sao_Paulo")).plusYears(5);
    }

    private void assertSaldo(Massa massa, String esperado) throws Exception {
        var conta = expect(200, pages.contas.detalhar(massa.token(), massa.contaId())).json();
        assertValor(esperado, conta.path("saldoAtual"));
    }

    private static void assertValor(String esperado, JsonNode obtido) {
        assertTrue(obtido.isNumber() || obtido.isTextual(), () -> "valor ausente: " + obtido);
        assertEquals(0, new BigDecimal(esperado).compareTo(dinheiro(obtido)),
                () -> "valor esperado " + esperado + " mas veio " + obtido);
    }

    private void verificarNaoAutenticado(String token) throws Exception {
        var corpo = corpoLancamento("DESPESA", "10.00", DATA, ID_INEXISTENTE, ID_INEXISTENTE);
        expect(401, pages.lancamentos.criar(token, json(corpo)));
        expect(401, pages.lancamentos.pagar(token, ID_INEXISTENTE, null));
    }

    private static void verificar400(ApiResponse resposta, String campo) throws Exception {
        verificar400(resposta, ROTA, campo);
    }

    private static void verificar400(ApiResponse resposta, String instancia, String campo) throws Exception {
        assertProblem(expect(400, resposta), 400, "dados-inválidos", "Dados inválidos", instancia);
        List<String> apontados = new ArrayList<>();
        resposta.json().path("erros").forEach(erro -> apontados.add(erro.path("campo").asText()));
        assertEquals(List.of(campo), apontados.stream().distinct().toList(), "campos em erros");
    }

    private static void verificar404(ApiResponse resposta, String instancia) throws Exception {
        assertProblem(expect(404, resposta), 404, "não-encontrado", "Não encontrado", instancia);
    }

    private static void verificar422(ApiResponse resposta, String detalhe) throws Exception {
        assertProblem(expect(422, resposta), 422, "regra-de-negócio", "Regra de negócio", ROTA);
        assertEquals(detalhe, resposta.json().path("detail").asText(), "Campo detail");
    }
}
