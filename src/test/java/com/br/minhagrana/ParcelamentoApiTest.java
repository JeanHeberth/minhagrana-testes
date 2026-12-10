package com.br.minhagrana;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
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

/** MG-117 (AUT-API-07): cenários do card MG-74, parcelamento e exclusão por escopo (HU-14, RN11). */
@DisplayName("MG-117 / MG-74 QA-BE-12 Parcelamento")
class ParcelamentoApiTest extends ApiTestSupport {

    private static final String CARD = "mg117";
    private static final String ROTA = "/api/v1/lancamentos";
    private static final String DATA = ContasFixture.DATA;
    private static final String ID_INEXISTENTE = "000000000000000000000000";
    private static final String SALDO_INICIAL = "1000.00";

    @Test
    @DisplayName("MG-74 / TS-001 100,00 em 3 parcelas gera 33,33 + 33,33 + 33,34, (i/3), em meses seguidos")
    void divisaoComRestoNaUltima() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            var resposta = expect(201, criar(massa, massa.parcelado("100.00", DATA, 3)));
            var primeira = resposta.json();
            var parcelas = grupo(massa, primeira);

            String local = resposta.header("Location");
            assertTrue(local != null && local.endsWith(ROTA + "/" + primeira.path("id").asText()), "Location " + local);
            assertEquals(1, primeira.path("parcelamento").path("numero").asInt(), "a resposta é a parcela 1");
            assertEquals(List.of(1, 2, 3), numeros(parcelas));
            assertEquals(List.of("33.33", "33.33", "33.34"), valores(parcelas));
            assertEquals(List.of("Lançamento QA (1/3)", "Lançamento QA (2/3)", "Lançamento QA (3/3)"),
                    textos(parcelas, "descricao"));
            assertEquals(List.of("2026-12-01", "2027-01-01", "2027-02-01"), textos(parcelas, "data"));
            parcelas.forEach(parcela -> assertEquals(3, parcela.path("parcelamento").path("total").asInt()));
            assertEquals(3, totalLancamentos(pages, massa.token()));
        }
    }

    @Test
    @DisplayName("MG-74 / TS-002 1 ou 49 parcelas respondem 400 no campo parcelas e nada é criado")
    void parcelasForaDosLimites() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            for (int parcelas : List.of(1, 49)) {
                verificar400(criar(massa, massa.parcelado("100.00", DATA, parcelas)), "parcelas");
            }

            assertNadaGravado(massa);
        }
    }

    @Test
    @DisplayName("MG-74 / TS-002 2 e 48 parcelas respondem 201 e criam exatamente essa quantidade")
    void parcelasNosLimites() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            for (int total : List.of(2, 48)) {
                var primeira = expect(201, criar(massa, massa.parcelado("480.00", DATA, total))).json();
                var parcelas = grupo(massa, primeira);

                assertEquals(numerosDe(1, total), numeros(parcelas));
                assertEquals(0, new BigDecimal("480.00").compareTo(soma(parcelas)), "soma das " + total + " parcelas");
            }
            assertEquals(50, totalLancamentos(pages, massa.token()));
        }
    }

    @Test
    @DisplayName("MG-74 / TS-003 DELETE com ESTA, FUTURAS e TODAS remove só as parcelas do escopo")
    void exclusaoPorEscopo() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            var esta = parcelar(massa, "300.00", 3);
            var futuras = parcelar(massa, "300.00", 3);
            var todas = parcelar(massa, "300.00", 3);
            String avulso = expect(201, criar(massa, massa.despesa("5.00", DATA))).json().path("id").asText();

            expect(204, pages.lancamentos.excluir(massa.token(), id(esta, 2), "ESTA"));
            expect(204, pages.lancamentos.excluir(massa.token(), id(futuras, 2), "FUTURAS"));
            expect(204, pages.lancamentos.excluir(massa.token(), id(todas, 2), "TODAS"));

            assertEquals(List.of(1, 3), numeros(grupo(massa, esta.get(0))));
            assertEquals(List.of(1), numeros(grupo(massa, futuras.get(0))));
            assertEquals(List.of(), numeros(grupo(massa, todas.get(0))));
            detalhar(massa, avulso);
            assertEquals(4, totalLancamentos(pages, massa.token()));
        }
    }

    @Test
    @DisplayName("MG-74 / TS-004 parcela de outro usuário responde 404 em GET, PUT, PATCH e DELETE")
    void parcelaDeOutroUsuario() throws Exception {
        try (var qa1 = ContaQa.criar(pages, CARD); var qa2 = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa1);
            var alheia = massa(qa2);
            var parcelas = parcelar(alheia, "300.00", 3);
            String alvo = id(parcelas, 2);
            String rota = ROTA + "/" + alvo;

            verificar404(pages.lancamentos.detalhar(massa.token(), alvo), rota);
            verificar404(pages.lancamentos.editar(massa.token(), alvo, json(edicao(massa, "1.00", "Invasão"))), rota);
            verificar404(pages.lancamentos.pagar(massa.token(), alvo, null), rota + "/pagar");
            verificar404(pages.lancamentos.excluir(massa.token(), alvo), rota);
            for (String escopo : List.of("ESTA", "FUTURAS", "TODAS")) {
                verificar404(pages.lancamentos.excluir(massa.token(), alvo, escopo), rota);
            }

            assertEquals(parcelas, grupo(alheia, parcelas.get(0)), "parcelas do outro usuário intactas");
            assertSaldo("900.00", alheia);
        }
    }

    @Test
    @DisplayName("MG-74 / TS-005 as datas partem da data original, com o último dia do mês quando preciso (Q1)")
    void datasCalculadasDaOriginal() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            var parcelas = grupo(massa, expect(201, criar(massa, massa.parcelado("100.00", "2027-01-31", 4))).json());

            assertEquals(List.of("2027-01-31", "2027-02-28", "2027-03-31", "2027-04-30"), textos(parcelas, "data"));
        }
    }

    @Test
    @DisplayName("MG-74 / TS-005 parcela fora de 01/01/2000 a hoje + 5 anos responde 400 em data sem criar nada (Q1)")
    void parcelaForaDaRn14() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            LocalDate limite = LocalDate.now(ZoneId.of("America/Sao_Paulo")).plusYears(5);

            // A primeira parcela cabe no limite; a segunda já passa dele.
            verificar400(criar(massa, massa.parcelado("100.00", limite.toString(), 2)), "data");
            verificar400(criar(massa, massa.parcelado("100.00", "1999-12-31", 4)), "data");

            assertNadaGravado(massa);
        }
    }

    @Test
    @DisplayName("MG-74 / TS-006 0,05 em 10 parcelas responde 400 no campo valor e nada é criado (Q2)")
    void valorMenorQueUmCentavoPorParcela() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            verificar400(criar(massa, massa.parcelado("0.05", DATA, 10)), "valor");

            assertNadaGravado(massa);
        }
    }

    @Test
    @DisplayName("MG-74 / TS-006 0,10 em 10 parcelas responde 201 com 10 parcelas de 0,01 (Q2)")
    void umCentavoPorParcela() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            var parcelas = grupo(massa, expect(201, criar(massa, massa.parcelado("0.10", DATA, 10))).json());

            assertEquals(IntStream.range(0, 10).mapToObj(i -> "0.01").toList(), valores(parcelas));
        }
    }

    @Test
    @DisplayName("MG-74 / TS-007 pago true ou omitido paga só a parcela 1 e todas recebem a observação (Q3)")
    void somenteAPrimeiraNascePaga() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            for (Boolean pago : new Boolean[] {null, Boolean.TRUE}) {
                var massa = massa(qa);
                var corpo = massa.parcelado("100.00", DATA, 3);
                corpo.put("observacao", "x");
                if (pago != null) {
                    corpo.put("pago", pago);
                }

                var parcelas = grupo(massa, expect(201, criar(massa, corpo)).json());

                assertEquals(List.of(true, false, false), pagos(parcelas), "pago=" + pago);
                assertEquals(List.of("x", "x", "x"), textos(parcelas, "observacao"));
                assertSaldo("966.67", massa);
            }
        }
    }

    @Test
    @DisplayName("MG-74 / TS-007 pago false deixa as três parcelas pendentes e o saldo intacto (Q3)")
    void todasPendentes() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            var corpo = massa.parcelado("100.00", DATA, 3);
            corpo.put("pago", false);
            corpo.put("observacao", "x");

            var parcelas = grupo(massa, expect(201, criar(massa, corpo)).json());

            assertEquals(List.of(false, false, false), pagos(parcelas));
            assertEquals(List.of("x", "x", "x"), textos(parcelas, "observacao"));
            assertSaldo(SALDO_INICIAL, massa);
        }
    }

    @Test
    @DisplayName("MG-74 / TS-008 descrição de 114 (3x) ou 112 (10x) é aceita e a parcela final tem 120 (Q4)")
    void descricaoNoLimiteComSufixo() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            for (var caso : List.of(Map.entry(3, 114), Map.entry(10, 112))) {
                int total = caso.getKey();
                String descricao = "d".repeat(caso.getValue());
                var corpo = massa.parcelado("100.00", DATA, total);
                corpo.put("descricao", descricao);

                var parcelas = grupo(massa, expect(201, criar(massa, corpo)).json());

                assertEquals(numerosDe(1, total).stream().map(i -> descricao + " (" + i + "/" + total + ")").toList(),
                        textos(parcelas, "descricao"));
                assertEquals(120, textos(parcelas, "descricao").getLast().length(), "última de " + total);
            }
        }
    }

    @Test
    @DisplayName("MG-74 / TS-008 descrição de 115 (3x) ou 113 (10x) responde 400 em descricao sem criar nada (Q4)")
    void descricaoAcimaDoLimiteComSufixo() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            for (var caso : List.of(Map.entry(3, 115), Map.entry(10, 113))) {
                var corpo = massa.parcelado("100.00", DATA, caso.getKey());
                corpo.put("descricao", "d".repeat(caso.getValue()));
                verificar400(criar(massa, corpo), "descricao");
            }

            assertNadaGravado(massa);
        }
    }

    @Test
    @DisplayName("MG-74 / TS-009 RECEITA em 3 parcelas responde 201 e cria três receitas")
    void receitaParcelada() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            var corpo = corpoLancamento("RECEITA", "100.00", DATA, massa.contaId(), massa.categoriaReceita());
            corpo.put("parcelas", 3);

            var parcelas = grupo(massa, expect(201, criar(massa, corpo)).json());

            assertEquals(List.of("RECEITA", "RECEITA", "RECEITA"), textos(parcelas, "tipo"));
            assertEquals(List.of("33.33", "33.33", "33.34"), valores(parcelas));
            assertSaldo("1033.33", massa);
        }
    }

    @Test
    @DisplayName("MG-74 / TS-010 FUTURAS na parcela 3 de 5 remove 3, 4 e 5 e recalcula o saldo")
    void futurasAPartirDaTerceira() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            var parcelas = parcelarPagas(massa, "500.00", 5);
            assertSaldo("500.00", massa);

            expect(204, pages.lancamentos.excluir(massa.token(), id(parcelas, 3), "FUTURAS"));

            assertEquals(List.of(1, 2), numeros(grupo(massa, parcelas.get(0))));
            assertSaldo("800.00", massa);
        }
    }

    @Test
    @DisplayName("MG-74 / TS-010 ESTA ou sem escopo na parcela 2 remove só ela e recalcula o saldo")
    void estaOuSemEscopo() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            for (boolean comEscopo : List.of(true, false)) {
                var massa = massa(qa);
                var parcelas = parcelarPagas(massa, "500.00", 5);
                String alvo = id(parcelas, 2);

                expect(204, comEscopo
                        ? pages.lancamentos.excluir(massa.token(), alvo, "ESTA")
                        : pages.lancamentos.excluir(massa.token(), alvo));

                assertEquals(List.of(1, 3, 4, 5), numeros(grupo(massa, parcelas.get(0))), "com escopo " + comEscopo);
                assertSaldo("600.00", massa);
            }
        }
    }

    @Test
    @DisplayName("MG-74 / TS-010 sem a parcela 1, TODAS numa restante remove as que sobraram")
    void todasDepoisDeExcluirAPrimeira() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            var parcelas = parcelarPagas(massa, "500.00", 5);

            expect(204, pages.lancamentos.excluir(massa.token(), id(parcelas, 1), "ESTA"));
            assertSaldo("600.00", massa);
            expect(204, pages.lancamentos.excluir(massa.token(), id(parcelas, 4), "TODAS"));

            assertNadaGravado(massa);
        }
    }

    @Test
    @DisplayName("MG-74 / TS-011 PUT de valor ou descrição na parcela 2 muda só ela e mantém o parcelamento")
    void editarUmaParcela() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            var antes = parcelar(massa, "300.00", 3);
            String alvo = id(antes, 2);

            var corpo = edicao(massa, "55.55", antes.get(1).path("descricao").asText());
            corpo.put("data", antes.get(1).path("data").asText());
            expect(200, pages.lancamentos.editar(massa.token(), alvo, json(corpo)));
            assertSoAParcela2Mudou(massa, antes, "55.55", "Lançamento QA (2/3)", false);

            corpo.put("descricao", "Parcela editada");
            expect(200, pages.lancamentos.editar(massa.token(), alvo, json(corpo)));
            assertSoAParcela2Mudou(massa, antes, "55.55", "Parcela editada", false);
        }
    }

    @Test
    @DisplayName("MG-74 / TS-011 PATCH /pagar na parcela 2 paga só ela e mantém o parcelamento")
    void pagarUmaParcela() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            var antes = parcelar(massa, "300.00", 3);

            expect(200, pages.lancamentos.pagar(massa.token(), id(antes, 2), null));

            assertSoAParcela2Mudou(massa, antes, "100.00", "Lançamento QA (2/3)", true);
            assertSaldo("800.00", massa);
        }
    }

    @Test
    @DisplayName("MG-74 / TS-012 parcelas entre 2 e 48 respondem 201, sem o antigo 422 de indisponível")
    void semParcelamentoIndisponivel() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            for (int total : List.of(2, 3, 24, 47, 48)) {
                var primeira = expect(201, criar(massa, massa.parcelado("480.00", DATA, total))).json();
                assertEquals(total, primeira.path("parcelamento").path("total").asInt());
            }
            assertEquals(2 + 3 + 24 + 47 + 48, totalLancamentos(pages, massa.token()));
        }
    }

    @Test
    @DisplayName("MG-74 / TS-013 parcelas 2.5, \"2\" ou null respondem 400 em parcelas e nada é criado (MG-104)")
    void parcelasQueNaoSaoInteiro() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            for (Object parcelas : new Object[] {new BigDecimal("2.5"), "2", null}) {
                var corpo = massa.despesa("100.00", DATA);
                corpo.put("parcelas", parcelas);
                verificar400(criar(massa, corpo), "parcelas");
            }

            assertNadaGravado(massa);
        }
    }

    @Test
    @DisplayName("MG-74 / TS-013 omitir parcelas responde 201 e cria um lançamento avulso (MG-104)")
    void semParcelasCriaAvulso() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            var criado = expect(201, criar(massa, massa.despesa("100.00", DATA))).json();

            assertTrue(criado.has("parcelamento") && criado.path("parcelamento").isNull(), "sem parcelamento");
            assertEquals("Lançamento QA", criado.path("descricao").asText());
            assertEquals(1, totalLancamentos(pages, massa.token()));
        }
    }

    @Test
    @DisplayName("MG-74 / TS-014 DELETE com escopo=todas em minúsculas responde 400 e mantém as parcelas")
    void escopoEmMinusculas() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            var parcelas = parcelar(massa, "300.00", 3);
            String alvo = id(parcelas, 2);

            verificar400(pages.lancamentos.excluir(massa.token(), alvo, "todas"), ROTA + "/" + alvo, "escopo");

            assertEquals(parcelas, grupo(massa, parcelas.get(0)));
            assertSaldo("900.00", massa);
        }
    }

    @Test
    @DisplayName("MG-74 / OBR-01 sem token POST parcelado e DELETE por escopo respondem 401")
    void semToken() throws Exception {
        verificarNaoAutenticado(null);
    }

    @Test
    @DisplayName("MG-74 / OBR-01 token adulterado responde 401 no POST parcelado e no DELETE por escopo")
    void tokenInvalido() throws Exception {
        verificarNaoAutenticado("eyJhbGciOiJSUzI1NiJ9.e30.assinatura-invalida");
    }

    @Test
    @DisplayName("MG-74 / OBR-01 token expirado responde 401 no POST parcelado e no DELETE por escopo")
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
    @DisplayName("MG-74 / OBR-02 conta, categoria ou id de outro usuário, ou inexistente, responde 404 (RN05)")
    void recursosDeOutroUsuario() throws Exception {
        try (var qa1 = ContaQa.criar(pages, CARD); var qa2 = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa1);
            var alheia = massa(qa2);
            // Categorias padrão são globais: a propriedade só aparece numa categoria personalizada.
            String categoriaAlheia = criarCategoria(pages, alheia.token(), "Alheia QA", "DESPESA").path("id").asText();

            for (var caso : List.of(Map.entry("contaId", alheia.contaId()), Map.entry("categoriaId", categoriaAlheia),
                    Map.entry("contaId", ID_INEXISTENTE), Map.entry("categoriaId", ID_INEXISTENTE))) {
                var corpo = massa.parcelado("100.00", DATA, 3);
                corpo.put(caso.getKey(), caso.getValue());
                verificar404(criar(massa, corpo), ROTA);
            }
            verificar404(pages.lancamentos.excluir(massa.token(), ID_INEXISTENTE, "TODAS"),
                    ROTA + "/" + ID_INEXISTENTE);

            assertNadaGravado(massa);
            assertNadaGravado(alheia);
        }
    }

    @Test
    @DisplayName("MG-74 / OBR-03 payload parcelado inválido e escopo fora do enum respondem 400 no campo")
    void payloadInvalidoCampoACampo() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            for (String campo : List.of("tipo", "descricao", "valor", "data", "contaId", "categoriaId")) {
                var corpo = massa.parcelado("100.00", DATA, 3);
                corpo.remove(campo);
                verificar400(criar(massa, corpo), campo);
            }
            for (var caso : List.<Map.Entry<String, Object>>of(Map.entry("descricao", ""),
                    Map.entry("valor", BigDecimal.ZERO), Map.entry("tipo", "TRANSFERENCIA_SAIDA"),
                    Map.entry("data", "2027-13-01"), Map.entry("contaId", "abc"), Map.entry("categoriaId", "abc"),
                    Map.entry("parcelas", "x"))) {
                var corpo = massa.parcelado("100.00", DATA, 3);
                corpo.put(caso.getKey(), caso.getValue());
                verificar400(criar(massa, corpo), caso.getKey());
            }
            var observacaoLonga = massa.parcelado("100.00", DATA, 3);
            observacaoLonga.put("observacao", "o".repeat(501));
            verificar400(criar(massa, observacaoLonga), "observacao");
            assertNadaGravado(massa);

            var parcelas = parcelar(massa, "300.00", 3);
            String alvo = id(parcelas, 1);
            verificar400(pages.lancamentos.excluir(massa.token(), alvo, "INVALIDO"), ROTA + "/" + alvo, "escopo");
            assertEquals(3, totalLancamentos(pages, massa.token()));
        }
    }

    @Test
    @DisplayName("MG-74 / OBR-04 em 2 parcelas, 0,01 responde 400 no campo valor e 0,02 gera 0,01 + 0,01")
    void valorMinimoEmDuasParcelas() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            verificar400(criar(massa, massa.parcelado("0.01", DATA, 2)), "valor");
            assertNadaGravado(massa);

            var parcelas = grupo(massa, expect(201, criar(massa, massa.parcelado("0.02", DATA, 2))).json());
            assertEquals(List.of("0.01", "0.01"), valores(parcelas));
        }
    }

    @Test
    @DisplayName("MG-74 / OBR-04 total máximo em 48 parcelas mantém a soma e o resto fica na última")
    void valorMaximoEm48Parcelas() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);

            var parcelas = grupo(massa,
                    expect(201, criar(massa, massa.parcelado("999999999.99", DATA, 48))).json());

            var esperados = new ArrayList<>(IntStream.range(0, 47).mapToObj(i -> "20833333.33").toList());
            esperados.add("20833333.48");
            assertEquals(esperados, valores(parcelas));
            assertEquals(0, new BigDecimal("999999999.99").compareTo(soma(parcelas)));
        }
    }

    private Massa massa(ContaQa qa) throws Exception {
        String token = qa.access();
        // Nome único: alguns cenários criam mais de uma massa para o mesmo usuário.
        String nome = "Conta QA " + UUID.randomUUID().toString().substring(0, 8);
        String contaId = criarConta(pages, token, nome, "CORRENTE", SALDO_INICIAL).path("id").asText();
        return new Massa(token, contaId, categoria(pages, token, "DESPESA"), categoria(pages, token, "RECEITA"));
    }

    private record Massa(String token, String contaId, String categoriaDespesa, String categoriaReceita) {
        Map<String, Object> despesa(String valor, String data) {
            return corpoLancamento("DESPESA", valor, data, contaId, categoriaDespesa);
        }

        Map<String, Object> parcelado(String valor, String data, int parcelas) {
            var corpo = despesa(valor, data);
            corpo.put("parcelas", parcelas);
            return corpo;
        }
    }

    private ApiResponse criar(Massa massa, Map<String, Object> corpo) throws Exception {
        return pages.lancamentos.criar(massa.token(), json(corpo));
    }

    /** Cria o parcelamento de despesa em DATA e devolve as parcelas em ordem de número. */
    private List<JsonNode> parcelar(Massa massa, String total, int parcelas) throws Exception {
        return grupo(massa, expect(201, criar(massa, massa.parcelado(total, DATA, parcelas))).json());
    }

    /** Parcelamento com todas as parcelas pagas, para a exclusão refletir no saldo. */
    private List<JsonNode> parcelarPagas(Massa massa, String total, int parcelas) throws Exception {
        var criadas = parcelar(massa, total, parcelas);
        for (int numero = 2; numero <= parcelas; numero++) {
            expect(200, pages.lancamentos.pagar(massa.token(), id(criadas, numero), null));
        }
        return grupo(massa, criadas.get(0));
    }

    /** Parcelas ainda existentes do mesmo parcelamento.id, lidas pela listagem e ordenadas por número. */
    private List<JsonNode> grupo(Massa massa, JsonNode parcela) throws Exception {
        String grupoId = parcela.path("parcelamento").path("id").asText();
        assertFalse(grupoId.isBlank(), "parcelamento.id");
        var parcelas = new ArrayList<JsonNode>();
        int pagina = 0;
        int paginas;
        do {
            var resposta = expect(200, pages.lancamentos.listar(massa.token(),
                    Map.of("inicio", "2000-01-01", "fim", "2100-12-31", "size", 100, "page", pagina))).json();
            resposta.path("content").forEach(item -> {
                if (grupoId.equals(item.path("parcelamento").path("id").asText())) {
                    parcelas.add(item);
                }
            });
            paginas = resposta.path("totalPages").asInt();
        } while (++pagina < paginas);
        parcelas.sort(Comparator.comparingInt(item -> item.path("parcelamento").path("numero").asInt()));
        return parcelas;
    }

    private JsonNode detalhar(Massa massa, String id) throws Exception {
        return expect(200, pages.lancamentos.detalhar(massa.token(), id)).json();
    }

    private void assertSoAParcela2Mudou(Massa massa, List<JsonNode> antes, String valor, String descricao,
            boolean pago) throws Exception {
        var depois = grupo(massa, antes.get(0));
        assertEquals(3, depois.size());
        assertEquals(antes.get(0), depois.get(0), "parcela 1 inalterada");
        assertEquals(antes.get(2), depois.get(2), "parcela 3 inalterada");
        var editada = detalhar(massa, id(antes, 2));
        assertEquals(antes.get(1).path("parcelamento"), editada.path("parcelamento"), "id, numero e total");
        assertEquals(0, new BigDecimal(valor).compareTo(dinheiro(editada.path("valor"))), "valor da parcela 2");
        assertEquals(descricao, editada.path("descricao").asText());
        assertEquals(pago, editada.path("pago").asBoolean());
        assertEquals(antes.get(1).path("data"), editada.path("data"));
    }

    private static Map<String, Object> edicao(Massa massa, String valor, String descricao) {
        var corpo = new LinkedHashMap<String, Object>();
        corpo.put("descricao", descricao);
        corpo.put("valor", new BigDecimal(valor));
        corpo.put("data", DATA);
        corpo.put("contaId", massa.contaId());
        corpo.put("categoriaId", massa.categoriaDespesa());
        return corpo;
    }

    private static String id(List<JsonNode> parcelas, int numero) {
        var parcela = parcelas.get(numero - 1);
        assertEquals(numero, parcela.path("parcelamento").path("numero").asInt());
        return parcela.path("id").asText();
    }

    private static List<Integer> numeros(List<JsonNode> parcelas) {
        return parcelas.stream().map(item -> item.path("parcelamento").path("numero").asInt()).toList();
    }

    private static List<Integer> numerosDe(int primeiro, int ultimo) {
        return IntStream.rangeClosed(primeiro, ultimo).boxed().toList();
    }

    private static List<String> textos(List<JsonNode> parcelas, String campo) {
        return parcelas.stream().map(item -> item.path(campo).asText()).toList();
    }

    private static List<Boolean> pagos(List<JsonNode> parcelas) {
        return parcelas.stream().map(item -> item.path("pago").asBoolean()).toList();
    }

    private static List<String> valores(List<JsonNode> parcelas) {
        return parcelas.stream().map(item -> dinheiro(item.path("valor")).setScale(2).toPlainString()).toList();
    }

    private static BigDecimal soma(List<JsonNode> parcelas) {
        return parcelas.stream().map(item -> dinheiro(item.path("valor"))).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private void assertNadaGravado(Massa massa) throws Exception {
        assertEquals(0, totalLancamentos(pages, massa.token()), "lançamentos gravados");
        assertSaldo(SALDO_INICIAL, massa);
    }

    private void assertSaldo(String esperado, Massa massa) throws Exception {
        var saldo = expect(200, pages.contas.detalhar(massa.token(), massa.contaId())).json().path("saldoAtual");
        assertEquals(0, new BigDecimal(esperado).compareTo(dinheiro(saldo)),
                () -> "saldo esperado " + esperado + ", obtido " + saldo);
    }

    private static void verificar404(ApiResponse resposta, String instancia) throws Exception {
        assertProblem(expect(404, resposta), 404, "não-encontrado", "Não encontrado", instancia);
    }

    private static void verificar400(ApiResponse resposta, String campo) throws Exception {
        verificar400(resposta, ROTA, campo);
    }

    private static void verificar400(ApiResponse resposta, String instancia, String campo) throws Exception {
        assertProblem(expect(400, resposta), 400, "dados-inválidos", "Dados inválidos", instancia);
        var apontados = new ArrayList<String>();
        resposta.json().path("erros").forEach(erro -> apontados.add(erro.path("campo").asText()));
        assertEquals(List.of(campo), apontados.stream().distinct().toList(), "campos em erros");
    }

    private void verificarNaoAutenticado(String token) throws Exception {
        expect(401, pages.lancamentos.criar(token, "{\"parcelas\":3}"));
        expect(401, pages.lancamentos.excluir(token, ID_INEXISTENTE, "TODAS"));
    }
}
