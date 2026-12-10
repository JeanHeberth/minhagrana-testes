package com.br.minhagrana;

import com.br.minhagrana.pages.ApiV1Page;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.br.minhagrana.CategoriasFixture.criarCategoria;
import static com.br.minhagrana.ContasFixture.categoria;
import static com.br.minhagrana.ContasFixture.criarConta;
import static com.br.minhagrana.ContasFixture.dinheiro;
import static com.br.minhagrana.ContasFixture.json;
import static com.br.minhagrana.LancamentosFixture.corpoLancamento;
import static com.br.minhagrana.LancamentosFixture.criarLancamento;
import static com.br.minhagrana.LancamentosFixture.totalLancamentos;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** MG-115 (AUT-API-05): cenários do card MG-66, edição e exclusão de lançamentos (HU-12). */
@DisplayName("MG-115 / MG-66 QA-BE-10 Edição e exclusão de lançamentos")
class LancamentosEdicaoApiTest extends ApiTestSupport {

    private static final String CARD = "mg115";
    private static final String ROTA = ApiV1Page.PREFIXO + "/lancamentos";
    private static final String DATA = ContasFixture.DATA;
    private static final String ID_INEXISTENTE = "000000000000000000000000";
    private static final String CONTA_ARQUIVADA = "A conta está arquivada e não aceita lançamentos.";
    private static final String CATEGORIA_DESATIVADA = "A categoria está desativada e não aceita lançamentos.";
    private static final String LADO_DE_TRANSFERENCIA = "Lados de transferência não são editados por aqui.";

    @Test
    @DisplayName("MG-66 / TS-001 editar o valor responde 200 e recalcula o saldo")
    void editarValorRecalculaOSaldo() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            String id = massa.despesa("100.00", true);
            assertSaldo("900.00", massa, massa.contaId());

            var corpo = massa.edicao("250.50");
            corpo.put("descricao", "  Feira  ");
            corpo.put("data", "2026-12-05");
            var editado = expect(200, editar(massa, id, corpo)).json();

            assertEquals(id, editado.path("id").asText());
            assertEquals("DESPESA", editado.path("tipo").asText());
            assertEquals("Feira", editado.path("descricao").asText());
            assertDinheiro("250.50", editado.path("valor"));
            assertEquals("2026-12-05", editado.path("data").asText());
            assertEquals(editado, detalhar(massa, id), "o GET devolve o lançamento editado");
            assertSaldo("749.50", massa, massa.contaId());
        }
    }

    @Test
    @DisplayName("MG-66 / TS-002 trocar de conta recalcula os saldos das duas contas")
    void trocarDeContaRecalculaAsDuasContas() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            String destino = massa.novaConta("Destino QA");
            String id = massa.despesa("100.00", true);
            assertSaldo("900.00", massa, massa.contaId());
            assertSaldo("1000.00", massa, destino);

            var corpo = massa.edicao("100.00");
            corpo.put("contaId", destino);
            var editado = expect(200, editar(massa, id, corpo)).json();

            assertEquals(destino, editado.path("conta").path("id").asText());
            assertEquals("Destino QA", editado.path("conta").path("nome").asText());
            assertSaldo("1000.00", massa, massa.contaId());
            assertSaldo("900.00", massa, destino);
        }
    }

    @Test
    @DisplayName("MG-66 / TS-003 excluir responde 204, ajusta o saldo e o lançamento deixa de existir")
    void excluirAjustaOSaldo() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            String id = massa.despesa("100.00", true);
            assertSaldo("900.00", massa, massa.contaId());

            expect(204, pages.lancamentos.excluir(massa.token(), id));

            assertSaldo("1000.00", massa, massa.contaId());
            assertNaoEncontrado(pages.lancamentos.detalhar(massa.token(), id), ROTA + "/" + id);
            assertNaoEncontrado(pages.lancamentos.excluir(massa.token(), id), ROTA + "/" + id);
            assertEquals(0, totalLancamentos(pages, massa.token()));
        }
    }

    @Test
    @DisplayName("MG-66 / TS-004 PUT no lançamento de outro usuário responde 404 e nada muda")
    void editarLancamentoDeOutroUsuario() throws Exception {
        try (var qa1 = ContaQa.criar(pages, CARD); var qa2 = ContaQa.criar(pages, CARD)) {
            var intrusa = massa(qa1);
            var dona = massa(qa2);
            String id = dona.despesa("100.00", true);
            var antes = detalhar(dona, id);

            assertNaoEncontrado(editar(intrusa, id, intrusa.edicao("1.00")), ROTA + "/" + id);

            assertEquals(antes, detalhar(dona, id));
            assertSaldo("900.00", dona, dona.contaId());
            assertSaldo("1000.00", intrusa, intrusa.contaId());
        }
    }

    @Test
    @DisplayName("MG-66 / TS-005 payload inválido responde 400 no campo e o lançamento não muda")
    void payloadInvalido() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            String id = massa.despesa("100.00", true);
            var antes = detalhar(massa, id);

            for (String campo : List.of("descricao", "valor", "data", "contaId", "categoriaId")) {
                var ausente = massa.edicao("1.00");
                ausente.remove(campo);
                verificar400(editar(massa, id, ausente), id, campo);
                verificar400(editar(massa, id, alterado(massa, campo, null)), id, campo);
            }
            for (var caso : List.of(Map.entry("descricao", "  "), Map.entry("contaId", "xyz"),
                    Map.entry("data", "2026-13-01"))) {
                verificar400(editar(massa, id, alterado(massa, caso.getKey(), caso.getValue())), id, caso.getKey());
            }

            assertEquals(antes, detalhar(massa, id));
            assertSaldo("900.00", massa, massa.contaId());
        }
    }

    @Test
    @DisplayName("MG-66 / TS-006 GET responde 200 com o schema Lancamento; alheio ou inexistente responde 404")
    void detalharLancamento() throws Exception {
        try (var qa1 = ContaQa.criar(pages, CARD); var qa2 = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa1);
            var outra = massa(qa2);
            String id = massa.despesa("100.00", true);
            String alheio = outra.despesa("10.00", true);

            var detalhe = detalhar(massa, id);

            assertEquals(id, detalhe.path("id").asText());
            assertEquals("DESPESA", detalhe.path("tipo").asText());
            assertEquals("Lançamento QA", detalhe.path("descricao").asText());
            assertTrue(detalhe.path("valor").isNumber(), "valor numérico");
            assertDinheiro("100.00", detalhe.path("valor"));
            assertEquals(DATA, detalhe.path("data").asText());
            assertTrue(detalhe.path("pago").isBoolean() && detalhe.path("pago").asBoolean(), "pago");
            assertEquals(massa.contaId(), detalhe.path("conta").path("id").asText());
            assertEquals("Conta QA", detalhe.path("conta").path("nome").asText());
            assertEquals(massa.categoriaId(), detalhe.path("categoria").path("id").asText());
            assertFalse(detalhe.path("categoria").path("nome").asText().isBlank(), "categoria.nome");
            assertFalse(detalhe.has("usuarioId"), "usuarioId não é exposto");

            for (String outro : List.of(alheio, ID_INEXISTENTE)) {
                assertNaoEncontrado(pages.lancamentos.detalhar(massa.token(), outro), ROTA + "/" + outro);
            }
        }
    }

    @Test
    @DisplayName("MG-66 / TS-007 PUT num lado de transferência responde 422; lançamentos e saldos não mudam")
    void editarLadoDeTransferencia() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            String destino = massa.novaConta("Destino QA");
            var transferencia = massa.transferir(destino, "50.00");

            for (String lado : List.of("saida", "entrada")) {
                String id = transferencia.path(lado).path("id").asText();
                var antes = detalhar(massa, id);

                var resposta = editar(massa, id, massa.edicao("1.00"));

                assertRegraDeNegocio(resposta, id, LADO_DE_TRANSFERENCIA);
                assertEquals(antes, detalhar(massa, id), lado);
            }
            assertSaldo("950.00", massa, massa.contaId());
            assertSaldo("1050.00", massa, destino);
            assertEquals(2, totalLancamentos(pages, massa.token()));
        }
    }

    @Test
    @DisplayName("MG-66 / TS-008 sem parcelamento, FUTURAS e TODAS excluem só o alvo; escopo fora do enum responde 400")
    void escopoDaExclusao() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            String futuras = massa.despesa("100.00", true);
            String todas = massa.despesa("10.00", true);
            String restante = massa.despesa("1.00", true);

            verificar400(pages.lancamentos.excluir(massa.token(), futuras, "QUALQUER"), futuras, "escopo");
            assertEquals(3, totalLancamentos(pages, massa.token()));

            expect(204, pages.lancamentos.excluir(massa.token(), futuras, "FUTURAS"));
            assertEquals(2, totalLancamentos(pages, massa.token()));
            assertNaoEncontrado(pages.lancamentos.detalhar(massa.token(), futuras), ROTA + "/" + futuras);

            expect(204, pages.lancamentos.excluir(massa.token(), todas, "TODAS"));
            assertEquals(1, totalLancamentos(pages, massa.token()));
            assertNaoEncontrado(pages.lancamentos.detalhar(massa.token(), todas), ROTA + "/" + todas);

            detalhar(massa, restante);
            assertSaldo("999.00", massa, massa.contaId());
        }
    }

    @Test
    @DisplayName("MG-66 / TS-009 mover para conta arquivada responde 422; editar o que já está nela responde 200")
    void contaArquivada() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            String arquivada = massa.novaConta("Arquivada QA");
            var naArquivada = massa.edicao("100.00");
            naArquivada.put("contaId", arquivada);
            String antigo = massa.despesa("100.00", true);
            expect(200, editar(massa, antigo, naArquivada));
            String ativo = massa.despesa("40.00", true);
            expect(204, pages.contas.arquivar(massa.token(), arquivada));
            var antes = detalhar(massa, ativo);

            assertRegraDeNegocio(editar(massa, ativo, alterado(massa, "contaId", arquivada)), ativo,
                    CONTA_ARQUIVADA);

            assertEquals(antes, detalhar(massa, ativo));
            assertSaldo("960.00", massa, massa.contaId());
            assertSaldo("900.00", massa, arquivada);

            naArquivada.put("valor", new BigDecimal("70.00"));
            naArquivada.put("descricao", "Corrigido na arquivada");
            var editado = expect(200, editar(massa, antigo, naArquivada)).json();

            assertEquals("Corrigido na arquivada", editado.path("descricao").asText());
            assertEquals(arquivada, editado.path("conta").path("id").asText());
            assertSaldo("930.00", massa, arquivada);
        }
    }

    @Test
    @DisplayName("MG-66 / TS-010 trocar para categoria desativada responde 422; manter a que foi desativada, 200")
    void categoriaDesativada() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            String desativada = massa.novaCategoria("Desativada QA");
            String doLancamento = massa.novaCategoria("Em uso QA");
            String id = massa.despesa("100.00", true);
            expect(200, editar(massa, id, alterado(massa, "categoriaId", doLancamento)));
            expect(204, pages.categorias.desativar(massa.token(), desativada));
            expect(204, pages.categorias.desativar(massa.token(), doLancamento));
            var antes = detalhar(massa, id);

            assertRegraDeNegocio(editar(massa, id, alterado(massa, "categoriaId", desativada)), id,
                    CATEGORIA_DESATIVADA);
            assertEquals(antes, detalhar(massa, id));

            var mantendo = alterado(massa, "categoriaId", doLancamento);
            mantendo.put("descricao", "Descrição nova");
            var editado = expect(200, editar(massa, id, mantendo)).json();

            assertEquals(doLancamento, editado.path("categoria").path("id").asText());
            assertEquals("Descrição nova", editado.path("descricao").asText());
        }
    }

    @Test
    @DisplayName("MG-66 / TS-011 pago e observacao ausentes mantêm o valor; observacao null limpa; contrato descreve")
    void camposOpcionaisAusentesENulos() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            var criacao = corpoLancamento("DESPESA", "100.00", DATA, massa.contaId(), massa.categoriaId());
            criacao.put("observacao", "x");
            String id = criarLancamento(pages, massa.token(), criacao, "Pendente QA", false).path("id").asText();

            var mantido = expect(200, editar(massa, id, massa.edicao("90.00"))).json();

            assertTrue(mantido.path("pago").isBoolean() && !mantido.path("pago").asBoolean(), "pago mantido false");
            assertEquals("x", mantido.path("observacao").asText());
            assertSaldo("1000.00", massa, massa.contaId());

            var comNulo = massa.edicao("90.00");
            comNulo.put("observacao", null);
            var limpo = expect(200, editar(massa, id, comNulo)).json();

            assertTrue(limpo.path("observacao").isNull(), "observacao null");
            assertFalse(limpo.path("pago").asBoolean(), "pago mantido false");
            assertTrue(detalhar(massa, id).path("observacao").isNull(), "observacao null persistida");

            var propriedades = expect(200, pages.documentacao.apiDocs()).json()
                    .path("components").path("schemas").path("LancamentoUpdateRequest").path("properties");
            assertTrue(propriedades.path("pago").path("description").asText()
                    .contains("Ausente mantém o valor atual"), "contrato: pago");
            String observacao = propriedades.path("observacao").path("description").asText();
            assertTrue(observacao.contains("Ausente mantém o valor atual") && observacao.contains("null limpa o campo"),
                    "contrato: observacao");
        }
    }

    @Test
    @DisplayName("MG-66 / TS-012 excluir um lado de transferência exclui o par e restaura os saldos")
    void excluirLadoDeTransferenciaExcluiOPar() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            String destino = massa.novaConta("Destino QA");
            String comum = massa.despesa("100.00", true);

            for (String alvo : List.of("saida", "entrada")) {
                var transferencia = massa.transferir(destino, "70.00");
                assertSaldo("830.00", massa, massa.contaId());
                assertSaldo("1070.00", massa, destino);

                expect(204, pages.lancamentos.excluir(massa.token(), transferencia.path(alvo).path("id").asText()));

                for (String lado : List.of("saida", "entrada")) {
                    String id = transferencia.path(lado).path("id").asText();
                    assertNaoEncontrado(pages.lancamentos.detalhar(massa.token(), id), ROTA + "/" + id);
                }
                assertSaldo("900.00", massa, massa.contaId());
                assertSaldo("1000.00", massa, destino);
            }
            detalhar(massa, comum);
            assertEquals(1, totalLancamentos(pages, massa.token()), "só o lançamento comum permanece");
        }
    }

    @Test
    @DisplayName("MG-66 / TS-012 excluir o lado de transferência de outro usuário responde 404 e nada é excluído")
    void excluirTransferenciaDeOutroUsuario() throws Exception {
        try (var qa1 = ContaQa.criar(pages, CARD); var qa2 = ContaQa.criar(pages, CARD)) {
            var intrusa = massa(qa1);
            var dona = massa(qa2);
            String destino = dona.novaConta("Destino QA");
            var transferencia = dona.transferir(destino, "70.00");

            for (String lado : List.of("saida", "entrada")) {
                String id = transferencia.path(lado).path("id").asText();
                assertNaoEncontrado(pages.lancamentos.excluir(intrusa.token(), id), ROTA + "/" + id);
            }

            assertEquals(2, totalLancamentos(pages, dona.token()));
            assertSaldo("930.00", dona, dona.contaId());
            assertSaldo("1070.00", dona, destino);
        }
    }

    @Test
    @DisplayName("MG-66 / OBR-01 sem token ou com token adulterado GET, PUT e DELETE respondem 401")
    void semTokenOuTokenInvalido() throws Exception {
        verificarNaoAutenticado(null);
        verificarNaoAutenticado("eyJhbGciOiJSUzI1NiJ9.e30.assinatura-invalida");
    }

    @Test
    @DisplayName("MG-66 / OBR-01 token expirado responde 401 em GET, PUT e DELETE")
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
    @DisplayName("MG-66 / OBR-02 recurso de outro usuário ou inexistente responde 404 e nada muda (RN05)")
    void recursoAlheioOuInexistente() throws Exception {
        try (var qa1 = ContaQa.criar(pages, CARD); var qa2 = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa1);
            var outra = massa(qa2);
            String meu = massa.despesa("100.00", true);
            String alheio = outra.despesa("10.00", true);
            String categoriaAlheia = outra.novaCategoria("Alheia QA");
            var meuAntes = detalhar(massa, meu);
            var alheioAntes = detalhar(outra, alheio);

            assertNaoEncontrado(pages.lancamentos.excluir(massa.token(), alheio), ROTA + "/" + alheio);
            for (String id : List.of(ID_INEXISTENTE, "nao-e-um-id")) {
                assertNaoEncontrado(editar(massa, id, massa.edicao("1.00")), ROTA + "/" + id);
                assertNaoEncontrado(pages.lancamentos.excluir(massa.token(), id), ROTA + "/" + id);
            }
            for (var caso : List.of(Map.entry("contaId", outra.contaId()),
                    Map.entry("categoriaId", categoriaAlheia))) {
                assertNaoEncontrado(editar(massa, meu, alterado(massa, caso.getKey(), caso.getValue())),
                        ROTA + "/" + meu);
            }

            assertEquals(meuAntes, detalhar(massa, meu));
            assertEquals(alheioAntes, detalhar(outra, alheio));
        }
    }

    @Test
    @DisplayName("MG-66 / OBR-03 valores de borda: fora do limite 400 no campo, no limite 200")
    void valoresDeBorda() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            String id = massa.despesa("100.00", true);
            var limiteSuperior = LocalDate.now(ZoneId.of("America/Sao_Paulo")).plusYears(5);

            var invalidos = new ArrayList<Map.Entry<String, Object>>();
            for (String valor : List.of("0", "-1", "0.001", "1000000000.00")) {
                invalidos.add(Map.entry("valor", new BigDecimal(valor)));
            }
            invalidos.add(Map.entry("descricao", "d".repeat(121)));
            invalidos.add(Map.entry("data", "1999-12-31"));
            invalidos.add(Map.entry("data", limiteSuperior.plusDays(1).toString()));
            invalidos.add(Map.entry("observacao", "o".repeat(501)));
            invalidos.add(Map.entry("categoriaId", "xyz"));
            for (var caso : invalidos) {
                verificar400(editar(massa, id, alterado(massa, caso.getKey(), caso.getValue())), id, caso.getKey());
            }
            assertSaldo("900.00", massa, massa.contaId());

            for (var caso : List.<Map.Entry<String, Object>>of(
                    Map.entry("valor", new BigDecimal("0.01")),
                    Map.entry("valor", new BigDecimal("999999999.99")),
                    Map.entry("descricao", "d".repeat(120)),
                    Map.entry("data", "2000-01-01"),
                    Map.entry("data", limiteSuperior.toString()),
                    Map.entry("observacao", "o".repeat(500)))) {
                var editado = expect(200, editar(massa, id, alterado(massa, caso.getKey(), caso.getValue()))).json();
                if (caso.getValue() instanceof BigDecimal valor) {
                    assertDinheiro(valor.toPlainString(), editado.path("valor"));
                } else {
                    assertEquals(caso.getValue(), editado.path(caso.getKey()).asText(), caso.getKey());
                }
            }
        }
    }

    private Massa massa(ContaQa qa) throws Exception {
        String token = qa.access();
        String contaId = criarConta(pages, token, "Conta QA", "CORRENTE", "1000.00").path("id").asText();
        return new Massa(token, contaId, categoria(pages, token, "DESPESA"));
    }

    /** Usuário sintético com uma conta de saldo inicial 1000 e a categoria padrão de despesa. */
    private final class Massa {
        private final String token;
        private final String contaId;
        private final String categoriaId;

        private Massa(String token, String contaId, String categoriaId) {
            this.token = token;
            this.contaId = contaId;
            this.categoriaId = categoriaId;
        }

        String token() {
            return token;
        }

        String contaId() {
            return contaId;
        }

        String categoriaId() {
            return categoriaId;
        }

        String novaConta(String nome) throws Exception {
            return criarConta(pages, token, nome, "CORRENTE", "1000.00").path("id").asText();
        }

        String novaCategoria(String nome) throws Exception {
            return criarCategoria(pages, token, nome, "DESPESA").path("id").asText();
        }

        String despesa(String valor, boolean pago) throws Exception {
            var corpo = corpoLancamento("DESPESA", valor, DATA, contaId, categoriaId);
            return criarLancamento(pages, token, corpo, "Lançamento QA", pago).path("id").asText();
        }

        /** Corpo do PUT com os campos obrigatórios, na conta e na categoria da massa. */
        Map<String, Object> edicao(String valor) {
            var corpo = new LinkedHashMap<String, Object>();
            corpo.put("descricao", "Lançamento editado");
            corpo.put("valor", new BigDecimal(valor));
            corpo.put("data", DATA);
            corpo.put("contaId", contaId);
            corpo.put("categoriaId", categoriaId);
            return corpo;
        }

        JsonNode transferir(String destinoId, String valor) throws Exception {
            return expect(201, ContasFixture.transferir(pages, token, contaId, destinoId, valor)).json();
        }
    }

    private static Map<String, Object> alterado(Massa massa, String campo, Object valor) {
        var corpo = massa.edicao("100.00");
        corpo.put(campo, valor);
        return corpo;
    }

    private ApiResponse editar(Massa massa, String id, Map<String, Object> corpo) throws Exception {
        return pages.lancamentos.editar(massa.token(), id, json(corpo));
    }

    private JsonNode detalhar(Massa massa, String id) throws Exception {
        return expect(200, pages.lancamentos.detalhar(massa.token(), id)).json();
    }

    private void assertSaldo(String esperado, Massa massa, String contaId) throws Exception {
        assertDinheiro(esperado, expect(200, pages.contas.detalhar(massa.token(), contaId)).json().path("saldoAtual"));
    }

    private static void assertDinheiro(String esperado, JsonNode obtido) {
        assertEquals(0, new BigDecimal(esperado).compareTo(dinheiro(obtido)),
                () -> "esperado " + esperado + ", obtido " + obtido);
    }

    private static void assertNaoEncontrado(ApiResponse resposta, String instancia) throws Exception {
        assertProblem(expect(404, resposta), 404, "não-encontrado", "Não encontrado", instancia);
    }

    private static void assertRegraDeNegocio(ApiResponse resposta, String id, String detalhe) throws Exception {
        assertProblem(expect(422, resposta), 422, "regra-de-negócio", "Regra de negócio", ROTA + "/" + id);
        assertEquals(detalhe, resposta.json().path("detail").asText());
    }

    private static void verificar400(ApiResponse resposta, String id, String campo) throws Exception {
        assertProblem(expect(400, resposta), 400, "dados-inválidos", "Dados inválidos", ROTA + "/" + id);
        var apontados = new ArrayList<String>();
        resposta.json().path("erros").forEach(erro -> apontados.add(erro.path("campo").asText()));
        assertEquals(List.of(campo), apontados.stream().distinct().toList(), "campos em erros");
    }

    private void verificarNaoAutenticado(String token) throws Exception {
        expect(401, pages.lancamentos.detalhar(token, ID_INEXISTENTE));
        expect(401, pages.lancamentos.editar(token, ID_INEXISTENTE, "{}"));
        expect(401, pages.lancamentos.excluir(token, ID_INEXISTENTE));
    }
}
