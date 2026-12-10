package com.br.minhagrana;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.br.minhagrana.CategoriasFixture.criarCategoria;
import static com.br.minhagrana.ContasFixture.categoria;
import static com.br.minhagrana.ContasFixture.criarConta;
import static com.br.minhagrana.ContasFixture.dinheiro;
import static com.br.minhagrana.LancamentosFixture.corpoLancamento;
import static com.br.minhagrana.LancamentosFixture.criarLancamento;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@DisplayName("MG-114 / MG-62 QA-BE-09 Listagem de lançamentos")
class LancamentosListaApiTest extends ApiTestSupport {
    private static final String CARD = "mg114";
    private static final String ROTA = "/api/v1/lancamentos";
    private static final String ID_INEXISTENTE = "000000000000000000000000";
    /** Mês atual no fuso em que a API define o período padrão. */
    private static final YearMonth MES = YearMonth.now(ZoneId.of("America/Sao_Paulo"));
    private static final Comparator<Item> POR_DATA = Comparator.comparing(Item::data);
    private static final Comparator<Item> POR_VALOR = Comparator.comparing(Item::valor);

    @Test
    @DisplayName("MG-62 / TS-001 sem filtros traz o mês atual, data decrescente, 20 por página")
    void semFiltros() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            var doMes = new ArrayList<Item>();
            for (int dia = 1; dia <= 22; dia++) {
                doMes.add(massa.despesa(dia + ".00", MES.atDay(dia), "Do mês " + dia, true));
            }
            doMes.add(massa.receita("500.00", MES.atEndOfMonth(), "Último dia do mês", false));
            massa.despesa("1.00", MES.atDay(1).minusDays(1), "Véspera do mês", true);
            massa.despesa("1.00", MES.atEndOfMonth().plusDays(1), "Mês seguinte", true);

            var pagina = listar(massa, Map.of());

            verificarPagina(pagina, 0, 20, 23, 2);
            assertEquals(ids(ordenados(doMes, POR_DATA.reversed()).subList(0, 20)), ids(pagina),
                    "20 mais recentes do mês, em data decrescente");
        }
    }

    @Test
    @DisplayName("MG-62 / TS-002 filtros combinados trazem só os itens que atendem a todos")
    void filtrosCombinados() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            String contaB = criarConta(pages, massa.token(), "Conta B", "CARTEIRA", "0").path("id").asText();
            String lazer = criarCategoria(pages, massa.token(), "Outra despesa QA", "DESPESA").path("id").asText();
            var dia = MES.atDay(5);
            var alvo = massa.despesa("10.00", dia, "Mercado do mês", true);
            // Cada item abaixo falha em exatamente um dos filtros.
            massa.criar("DESPESA", "11.00", dia, contaB, massa.categoriaDespesa(), "Mercado conta B", true);
            massa.criar("DESPESA", "12.00", dia, massa.contaId(), lazer, "Mercado outra categoria", true);
            var receita = massa.receita("13.00", dia, "Mercado receita", true);
            massa.despesa("14.00", dia, "Mercado pendente", false);
            massa.despesa("15.00", dia, "Farmácia", true);
            massa.despesa("16.00", MES.atDay(1).minusDays(1), "Mercado fora do período", true);

            var filtros = new LinkedHashMap<String, Object>();
            filtros.put("contaId", massa.contaId());
            filtros.put("categoriaId", massa.categoriaDespesa());
            filtros.put("tipo", "DESPESA");
            filtros.put("pago", true);
            filtros.put("busca", "mercado");
            var pagina = listar(massa, filtros);

            assertEquals(ids(List.of(alvo)), ids(pagina), "só o item que atende a todos os filtros");
            assertEquals(1, pagina.path("totalElements").asInt());
            verificarTotais(pagina, "0", "10.00");

            var receitas = listar(massa, Map.of("contaId", massa.contaId(), "tipo", "RECEITA", "pago", true));
            assertEquals(ids(List.of(receita)), ids(receitas), "conta + tipo + pago");
            var nenhum = listar(massa, Map.of("contaId", contaB, "tipo", "RECEITA", "pago", false));
            verificarVazia(nenhum);
        }
    }

    @Test
    @DisplayName("MG-62 / TS-003 page e size respeitam totalElements, totalPages e os itens da página")
    void paginacao() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            var todos = new ArrayList<Item>();
            for (int mes = 0; mes < 3; mes++) {
                for (int dia = 1; dia <= 8; dia++) {
                    todos.add(massa.despesa("1.00", MES.minusMonths(mes).atDay(dia), "Paginação", true));
                }
            }
            var esperados = ids(ordenados(todos, POR_DATA.reversed()));
            var periodo = periodo(MES.minusMonths(2).atDay(1), MES.atEndOfMonth());

            var obtidos = new ArrayList<String>();
            for (int page = 0; page < 4; page++) {
                var consulta = new LinkedHashMap<>(periodo);
                consulta.put("size", 7);
                consulta.put("page", page);
                var pagina = listar(massa, consulta);
                verificarPagina(pagina, page, 7, 24, 4);
                assertEquals(esperados.subList(page * 7, Math.min((page + 1) * 7, 24)), ids(pagina),
                        "itens da página " + page);
                obtidos.addAll(ids(pagina));
            }
            assertEquals(esperados, obtidos, "as páginas cobrem o filtro sem repetir itens");

            var doMes = listar(massa, Map.of("size", 5, "page", 1));
            verificarPagina(doMes, 1, 5, 8, 2);
            assertEquals(esperados.subList(5, 8), ids(doMes), "segunda página do mês atual");
        }
    }

    @Test
    @DisplayName("MG-62 / TS-004 totais de receitas, despesas e resultado batem com os itens do filtro")
    void totaisDoFiltro() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            String contaB = criarConta(pages, massa.token(), "Conta B", "CARTEIRA", "0").path("id").asText();
            massa.receita("1000.10", MES.atDay(3), "Receita A", true);
            massa.despesa("200.20", MES.atDay(4), "Despesa A", true);
            massa.criar("RECEITA", "50.05", MES.minusMonths(1).atDay(5), contaB, massa.categoriaReceita(),
                    "Receita B", true);
            massa.criar("DESPESA", "300.30", MES.minusMonths(2).atDay(6), contaB, massa.categoriaDespesa(),
                    "Despesa B1", true);
            massa.criar("DESPESA", "0.07", MES.atDay(7), contaB, massa.categoriaDespesa(), "Despesa B2", false);
            var periodo = periodo(MES.minusMonths(2).atDay(1), MES.atEndOfMonth());

            var tudo = listar(massa, periodo);
            verificarTotais(tudo, "1050.15", "500.57");
            assertEquals(0, soma(tudo, "RECEITA").compareTo(new BigDecimal("1050.15")), "soma dos itens: receitas");
            assertEquals(0, soma(tudo, "DESPESA").compareTo(new BigDecimal("500.57")), "soma dos itens: despesas");

            var contaBPaginada = new LinkedHashMap<>(periodo);
            contaBPaginada.put("contaId", contaB);
            contaBPaginada.put("size", 1);
            var pagina = listar(massa, contaBPaginada);
            assertEquals(1, pagina.path("content").size());
            assertEquals(3, pagina.path("totalElements").asInt());
            verificarTotais(pagina, "50.05", "300.37");
        }
    }

    @Test
    @DisplayName("MG-62 / TS-005 início depois do fim responde 400 no campo fim")
    void inicioDepoisDoFim() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            var dia = MES.atDay(10);
            verificar400(pages.lancamentos.listar(token, periodo(dia.plusDays(1), dia)), "fim");
            expect(200, pages.lancamentos.listar(token, periodo(dia, dia)));
        }
    }

    @Test
    @DisplayName("MG-62 / TS-006 lançamentos do qa2 nunca aparecem para o qa1")
    void isolamentoEntreUsuarios() throws Exception {
        try (var qa1 = ContaQa.criar(pages, CARD); var qa2 = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa1);
            var outra = massa(qa2);
            var meu = massa.despesa("10.00", MES.atDay(5), "Mercado qa1", true);
            var meuAntigo = massa.despesa("11.00", MES.minusMonths(1).atDay(5), "Mercado qa1 antigo", true);
            outra.despesa("99.00", MES.atDay(5), "Mercado qa2", true);
            outra.receita("98.00", MES.minusMonths(1).atDay(5), "Mercado qa2 antigo", true);
            var periodo = periodo(MES.minusMonths(2).atDay(1), MES.atEndOfMonth());

            var semFiltro = listar(massa, Map.of());
            assertEquals(ids(List.of(meu)), ids(semFiltro));
            verificarTotais(semFiltro, "0", "10.00");

            var tresMeses = listar(massa, periodo);
            assertEquals(ids(List.of(meu, meuAntigo)), ids(tresMeses));
            assertEquals(2, tresMeses.path("totalElements").asInt());
            verificarTotais(tresMeses, "0", "21.00");

            var busca = new LinkedHashMap<>(periodo);
            busca.put("busca", "qa2");
            verificarVazia(listar(massa, busca));
        }
    }

    @Test
    @DisplayName("MG-62 / TS-007 totais somam pagos e pendentes conforme o filtro pago, sem transferências")
    void totaisPorPagoSemTransferencia() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            String destino = criarConta(pages, massa.token(), "Destino", "POUPANCA", "0").path("id").asText();
            var data = MES.atDay(8);
            massa.receita("300.00", data, "Receita paga", true);
            massa.receita("40.00", data, "Receita pendente", false);
            massa.despesa("100.00", data, "Despesa paga", true);
            massa.despesa("25.50", data, "Despesa pendente", false);
            expect(201, pages.lancamentos.transferir(massa.token(), ContaQa.json(Map.of(
                    "contaOrigemId", massa.contaId(), "contaDestinoId", destino,
                    "valor", new BigDecimal("500.00"), "data", data.toString()))));

            var semPago = listar(massa, Map.of());
            assertTrue(semPago.path("content").findValuesAsText("tipo")
                            .containsAll(List.of("TRANSFERENCIA_SAIDA", "TRANSFERENCIA_ENTRADA")),
                    "premissa: os dois lados da transferência estão no período filtrado");
            verificarTotais(semPago, "340.00", "125.50");
            verificarTotais(listar(massa, Map.of("pago", true)), "300.00", "100.00");
            verificarTotais(listar(massa, Map.of("pago", false)), "40.00", "25.50");
        }
    }

    @Test
    @DisplayName("MG-62 / TS-008 contaId ou categoriaId de outro usuário e inexistente respondem 200 vazio igual")
    void filtroPorIdAlheioOuInexistente() throws Exception {
        try (var qa1 = ContaQa.criar(pages, CARD); var qa2 = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa1);
            var outra = massa(qa2);
            massa.despesa("10.00", MES.atDay(5), "Do qa1", true);
            String categoriaAlheia = criarCategoria(pages, outra.token(), "Alheia QA", "DESPESA").path("id").asText();
            outra.criar("DESPESA", "20.00", MES.atDay(5), outra.contaId(), categoriaAlheia, "Do qa2", true);

            for (var caso : List.of(Map.entry("contaId", outra.contaId()),
                    Map.entry("categoriaId", categoriaAlheia))) {
                var alheio = listar(massa, Map.of(caso.getKey(), caso.getValue()));
                var inexistente = listar(massa, Map.of(caso.getKey(), ID_INEXISTENTE));
                verificarVazia(alheio);
                verificarVazia(inexistente);
                assertEquals(inexistente, alheio, "resposta igual para " + caso.getKey() + " alheio e inexistente");
            }
        }
    }

    @Test
    @DisplayName("MG-62 / TS-009 busca ignora espaços nas pontas e maiúsculas; vazia lista tudo")
    void buscaNormalizada() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            var primeiro = massa.despesa("10.00", MES.atDay(6), "Mercado do mês", true);
            var segundo = massa.despesa("20.00", MES.atDay(5), "Feira e MERCADO", false);
            var outro = massa.receita("30.00", MES.atDay(4), "Salário", true);

            var base = listar(massa, Map.of("busca", "mercado"));
            assertEquals(ids(List.of(primeiro, segundo)), ids(base));
            verificarTotais(base, "0", "30.00");
            for (String busca : List.of(" mercado ", "MERCADO")) {
                assertEquals(base, listar(massa, Map.of("busca", busca)), "busca '" + busca + "'");
            }

            var semBusca = listar(massa, Map.of());
            assertEquals(ids(List.of(primeiro, segundo, outro)), ids(semBusca));
            verificarTotais(semBusca, "30.00", "30.00");
            for (String busca : List.of("", " ", "   ")) {
                assertEquals(semBusca, listar(massa, Map.of("busca", busca)), "busca '" + busca + "'");
            }
        }
    }

    @Test
    @DisplayName("MG-62 / TS-010 busca de 60 caracteres é aceita e acima disso responde 400 no campo busca")
    void limiteDaBusca() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            var item = massa.despesa("1.00", MES.atDay(5), "a".repeat(60), true);

            assertEquals(ids(List.of(item)), ids(listar(massa, Map.of("busca", "a".repeat(60)))));
            for (String busca : List.of("a".repeat(61), "  " + "a".repeat(58) + "  ")) {
                verificar400(pages.lancamentos.listar(massa.token(), Map.of("busca", busca)), "busca");
            }
        }
    }

    @Test
    @DisplayName("MG-62 / OBR-01 sem token ou com token adulterado a listagem responde 401")
    void semTokenOuTokenInvalido() throws Exception {
        expect(401, pages.lancamentos.listar(null, Map.of()));
        expect(401, pages.lancamentos.listar("eyJhbGciOiJSUzI1NiJ9.e30.assinatura-invalida", Map.of()));
    }

    @Test
    @DisplayName("MG-62 / OBR-01 token expirado responde 401 na listagem")
    void tokenExpirado() throws Exception {
        String token = System.getenv("MG46_TOKEN_EXPIRADO");
        assumeTrue(token != null && !token.isBlank(), "Defina MG46_TOKEN_EXPIRADO com um token emitido pela API alvo");
        var partes = token.split("\\.");
        assertEquals(3, partes.length, "A fixture deve ser um JWT");
        long expiracao = ApiResponse.JSON.readTree(Base64.getUrlDecoder().decode(partes[1])).path("exp").asLong();
        assertTrue(expiracao > 0 && Instant.ofEpochSecond(expiracao).isBefore(Instant.now().minusSeconds(60)),
                "Use um token expirado há mais de 60 segundos");
        expect(401, pages.lancamentos.listar(token, Map.of()));
    }

    @Test
    @DisplayName("MG-62 / OBR-02 parâmetro inválido responde 400 no campo e os limites de size são aceitos")
    void parametrosInvalidosELimites() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            massa.despesa("1.00", MES.atDay(5), "Limite 1", true);
            massa.despesa("2.00", MES.atDay(6), "Limite 2", true);
            for (var caso : List.of(Map.entry("size", "0"), Map.entry("size", "101"), Map.entry("page", "-1"),
                    Map.entry("contaId", "abc"), Map.entry("categoriaId", "abc"), Map.entry("sort", "conta,asc"),
                    Map.entry("tipo", "INVALIDO"))) {
                verificar400(pages.lancamentos.listar(massa.token(), Map.of(caso.getKey(), caso.getValue())),
                        caso.getKey());
            }
            verificarPagina(listar(massa, Map.of("size", 1)), 0, 1, 2, 2);
            verificarPagina(listar(massa, Map.of("size", 100)), 0, 100, 2, 1);
        }
    }

    @Test
    @DisplayName("MG-62 / OBR-03 sort devolve os itens na ordem pedida")
    void ordenacao() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var massa = massa(qa);
            var itens = List.of(
                    massa.despesa("30.00", MES.atDay(1), "Banana", true),
                    massa.despesa("100.00", MES.atDay(3), "Caqui", true),
                    massa.despesa("9.00", MES.atDay(2), "Abacate", true),
                    massa.despesa("200.00", MES.atDay(4), "Damasco", true));
            Map<String, Comparator<Item>> ordens = Map.of(
                    "data,desc", POR_DATA.reversed(),
                    "data,asc", POR_DATA,
                    "valor,desc", POR_VALOR.reversed(),
                    "valor,asc", POR_VALOR,
                    "descricao,asc", Comparator.comparing(Item::descricao));
            for (var ordem : ordens.entrySet()) {
                assertEquals(ids(ordenados(itens, ordem.getValue())), ids(listar(massa, Map.of("sort", ordem.getKey()))),
                        "sort=" + ordem.getKey());
            }
        }
    }

    private record Item(String id, LocalDate data, BigDecimal valor, String descricao) {
    }

    private record Massa(com.br.minhagrana.pages.ApiPages pages, String token, String contaId,
            String categoriaDespesa, String categoriaReceita) {
        Item despesa(String valor, LocalDate data, String descricao, boolean pago) throws Exception {
            return criar("DESPESA", valor, data, contaId, categoriaDespesa, descricao, pago);
        }

        Item receita(String valor, LocalDate data, String descricao, boolean pago) throws Exception {
            return criar("RECEITA", valor, data, contaId, categoriaReceita, descricao, pago);
        }

        Item criar(String tipo, String valor, LocalDate data, String conta, String categoria, String descricao,
                boolean pago) throws Exception {
            var corpo = corpoLancamento(tipo, valor, data.toString(), conta, categoria);
            String id = criarLancamento(pages, token, corpo, descricao, pago).path("id").asText();
            return new Item(id, data, new BigDecimal(valor), descricao);
        }
    }

    private Massa massa(ContaQa qa) throws Exception {
        String token = qa.access();
        String contaId = criarConta(pages, token, "Conta QA", "CORRENTE", "0").path("id").asText();
        return new Massa(pages, token, contaId, categoria(pages, token, "DESPESA"),
                categoria(pages, token, "RECEITA"));
    }

    private JsonNode listar(Massa massa, Map<String, ?> parametros) throws Exception {
        return expect(200, pages.lancamentos.listar(massa.token(), parametros)).json();
    }

    private static Map<String, Object> periodo(LocalDate inicio, LocalDate fim) {
        var parametros = new LinkedHashMap<String, Object>();
        parametros.put("inicio", inicio);
        parametros.put("fim", fim);
        return parametros;
    }

    private static List<Item> ordenados(List<Item> itens, Comparator<Item> ordem) {
        return itens.stream().sorted(ordem).toList();
    }

    /** Ids na ordem esperada; para listas montadas à mão, na ordem em que foram informados. */
    private static List<String> ids(List<Item> itens) {
        return itens.stream().map(Item::id).toList();
    }

    private static List<String> ids(JsonNode pagina) {
        var ids = new ArrayList<String>();
        pagina.path("content").forEach(item -> ids.add(item.path("id").asText()));
        return ids;
    }

    private static BigDecimal soma(JsonNode pagina, String tipo) {
        var soma = BigDecimal.ZERO;
        for (JsonNode item : pagina.path("content")) {
            if (tipo.equals(item.path("tipo").asText())) {
                soma = soma.add(dinheiro(item.path("valor")));
            }
        }
        return soma;
    }

    private static void verificarPagina(JsonNode pagina, int page, int size, int totalElements, int totalPages) {
        assertEquals(page, pagina.path("page").asInt(-1), "page");
        assertEquals(size, pagina.path("size").asInt(-1), "size");
        assertEquals(totalElements, pagina.path("totalElements").asInt(-1), "totalElements");
        assertEquals(totalPages, pagina.path("totalPages").asInt(-1), "totalPages");
    }

    private static void verificarTotais(JsonNode pagina, String receitas, String despesas) {
        var esperado = Map.of("receitas", new BigDecimal(receitas), "despesas", new BigDecimal(despesas),
                "resultado", new BigDecimal(receitas).subtract(new BigDecimal(despesas)));
        for (String campo : Set.of("receitas", "despesas", "resultado")) {
            JsonNode obtido = pagina.path("totais").path(campo);
            assertTrue(obtido.isNumber(), () -> "totais." + campo + " ausente: " + pagina.path("totais"));
            assertEquals(0, esperado.get(campo).compareTo(dinheiro(obtido)),
                    () -> "totais." + campo + " esperado " + esperado.get(campo) + " mas veio " + obtido);
        }
    }

    private static void verificarVazia(JsonNode pagina) {
        assertTrue(pagina.path("content").isArray() && pagina.path("content").isEmpty(), "content vazio");
        assertEquals(0, pagina.path("totalElements").asInt(-1), "totalElements");
        verificarTotais(pagina, "0", "0");
    }

    private static void verificar400(ApiResponse resposta, String campo) throws Exception {
        assertProblem(expect(400, resposta), 400, "dados-inválidos", "Dados inválidos", ROTA);
        var apontados = new ArrayList<String>();
        resposta.json().path("erros").forEach(erro -> apontados.add(erro.path("campo").asText()));
        assertEquals(List.of(campo), apontados.stream().distinct().toList(), "campos em erros");
    }
}
