package com.br.minhagrana;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.br.minhagrana.CategoriasFixture.corpoCategoria;
import static com.br.minhagrana.CategoriasFixture.criarCategoria;
import static com.br.minhagrana.ContasFixture.criarConta;
import static com.br.minhagrana.ContasFixture.json;
import static com.br.minhagrana.ContasFixture.lancarNaCategoria;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("MG-112 / MG-54 QA-BE-07 Categorias")
class CategoriasApiTest extends ApiTestSupport {
    private static final String CARD = "mg112";
    private static final String ROTA = "/api/v1/categorias";
    /** Seção 5.4 do documento do projeto. */
    private static final Set<String> DESPESAS_PADRAO = Set.of("Alimentação", "Mercado", "Moradia", "Transporte",
            "Saúde", "Educação", "Lazer", "Compras", "Assinaturas", "Contas e serviços", "Impostos e taxas", "Outros");
    private static final Set<String> RECEITAS_PADRAO = Set.of("Salário", "Freelance", "Investimentos", "Presente",
            "Reembolso", "Outros");

    @Test
    @DisplayName("MG-54 / TS-001 usuário novo vê as categorias padrão da seção 5.4")
    void categoriasPadraoPresentes() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            var categorias = listar(qa.access());
            assertEquals(DESPESAS_PADRAO, nomes(categorias, "DESPESA"));
            assertEquals(RECEITAS_PADRAO, nomes(categorias, "RECEITA"));
            assertEquals(DESPESAS_PADRAO.size() + RECEITAS_PADRAO.size(), categorias.size(), "sem repetidas");
            categorias.forEach(categoria -> {
                assertTrue(categoria.path("padrao").asBoolean(), () -> "padrao " + categoria);
                assertTrue(categoria.path("ativa").asBoolean(), () -> "ativa " + categoria);
                assertFalse(categoria.path("id").asText().isBlank(), () -> "id " + categoria);
            });
        }
    }

    @Test
    @DisplayName("MG-54 / TS-002 categoria padrão não é editada, excluída, desativada nem reativada (403)")
    void categoriaPadraoProtegida() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            var padrao = buscar(listar(token), "Mercado", "DESPESA");
            String id = padrao.path("id").asText();
            String rota = ROTA + "/" + id;

            assertProibido(expect(403, pages.categorias.editar(token, id,
                    json(corpoCategoria("Invadida", "DESPESA")))), rota);
            assertProibido(expect(403, pages.categorias.excluir(token, id)), rota);
            assertProibido(expect(403, pages.categorias.desativar(token, id)), rota + "/desativar");
            assertProibido(expect(403, pages.categorias.ativar(token, id)), rota + "/ativar");

            assertEquals(padrao, porId(listar(token), id), "categoria padrão intacta");
        }
    }

    @Test
    @DisplayName("MG-54 / TS-003 cria personalizada (201) e recusa nome repetido no mesmo tipo (409)")
    void criaENaoRepeteNome() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            var corpo = corpoCategoria("Pets", "DESPESA");
            corpo.put("icone", "pets");
            corpo.put("cor", "#2E7D32");

            var resposta = expect(201, pages.categorias.criar(token, json(corpo)));
            var criada = resposta.json();
            String id = criada.path("id").asText();
            assertFalse(id.isBlank(), "id gerado");
            assertTrue(resposta.header("Location").endsWith("/categorias/" + id), "Location");
            assertEquals("Pets", criada.path("nome").asText());
            assertEquals("DESPESA", criada.path("tipo").asText());
            assertEquals("pets", criada.path("icone").asText());
            assertEquals("#2E7D32", criada.path("cor").asText());
            assertFalse(criada.path("padrao").asBoolean());
            assertTrue(criada.path("ativa").asBoolean());
            assertEquals(criada, porId(listar(token), id));

            assertConflito(expect(409, pages.categorias.criar(token, json(corpo))), ROTA);
            assertEquals(1, listar(token).findValuesAsText("nome").stream().filter("Pets"::equals).count());
        }
    }

    @Test
    @DisplayName("MG-54 / TS-004 com lançamentos a exclusão responde 409; desativar responde 204 e tira das ativas")
    void comLancamentosSoDesativa() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            String id = criarCategoria(pages, token, "Em uso", "DESPESA").path("id").asText();
            lancarEm(token, id);

            assertConflito(expect(409, pages.categorias.excluir(token, id)), ROTA + "/" + id);
            assertTrue(porId(listar(token), id).path("ativa").asBoolean(), "continua ativa após o 409");

            expect(204, pages.categorias.desativar(token, id));
            assertFalse(ids(expect(200, pages.categorias.listar(token, true)).json()).contains(id));
            assertFalse(porId(expect(200, pages.categorias.listar(token, false)).json(), id)
                    .path("ativa").asBoolean());
        }
    }

    @Test
    @DisplayName("MG-54 / TS-004 personalizada sem lançamentos é excluída (204) e deixa de existir")
    void excluiSemLancamentos() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            String id = criarCategoria(pages, token, "Descartável", "RECEITA").path("id").asText();

            expect(204, pages.categorias.excluir(token, id));

            assertFalse(ids(expect(200, pages.categorias.listar(token, false)).json()).contains(id));
            expect(404, pages.categorias.excluir(token, id));
        }
    }

    @Test
    @DisplayName("MG-54 / TS-005 categoria do qa2 com token do qa1 responde 404 em PUT, DELETE e PATCH")
    void categoriaDeOutroUsuario() throws Exception {
        try (var qa1 = ContaQa.criar(pages, CARD); var qa2 = ContaQa.criar(pages, CARD)) {
            String token1 = qa1.access();
            String token2 = qa2.access();
            var privada = criarCategoria(pages, token2, "Privada", "DESPESA");
            String id = privada.path("id").asText();
            String rota = ROTA + "/" + id;

            assertProblem(expect(404, pages.categorias.editar(token1, id,
                    json(corpoCategoria("Invadida", "DESPESA")))), 404, "não-encontrado", "Não encontrado", rota);
            expect(404, pages.categorias.excluir(token1, id));
            expect(404, pages.categorias.desativar(token1, id));
            expect(404, pages.categorias.ativar(token1, id));

            assertFalse(ids(expect(200, pages.categorias.listar(token1, false)).json()).contains(id));
            assertEquals(privada, porId(listar(token2), id), "categoria do qa2 intacta");
        }
    }

    @Test
    @DisplayName("MG-54 / TS-006 nome de padrão no mesmo tipo responde 409 no POST e no PUT; em RECEITA responde 201")
    void nomeDePadrao() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            assertConflito(expect(409, pages.categorias.criar(token, json(corpoCategoria("Mercado", "DESPESA")))),
                    ROTA);

            var feira = criarCategoria(pages, token, "Feira", "DESPESA");
            String id = feira.path("id").asText();
            assertConflito(expect(409, pages.categorias.editar(token, id,
                    json(corpoCategoria("Mercado", "DESPESA")))), ROTA + "/" + id);
            assertEquals("Feira", porId(listar(token), id).path("nome").asText());

            var receita = criarCategoria(pages, token, "Mercado", "RECEITA");
            assertEquals("RECEITA", receita.path("tipo").asText());
            assertFalse(receita.path("padrao").asBoolean());
        }
    }

    @Test
    @DisplayName("MG-54 / TS-007 desativada some da lista padrão e de ativas=true e volta com ativas=false")
    void filtroDeAtivas() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            String ativa = criarCategoria(pages, token, "Ativa", "DESPESA").path("id").asText();
            String inativa = criarCategoria(pages, token, "Inativa", "DESPESA").path("id").asText();
            expect(204, pages.categorias.desativar(token, inativa));

            for (var lista : List.of(listar(token), expect(200, pages.categorias.listar(token, true)).json())) {
                assertTrue(ids(lista).contains(ativa), "ativa presente");
                assertFalse(ids(lista).contains(inativa), "inativa ausente");
                lista.forEach(categoria -> assertTrue(categoria.path("ativa").asBoolean(),
                        () -> "só ativas: " + categoria));
            }
            var todas = expect(200, pages.categorias.listar(token, false)).json();
            assertTrue(ids(todas).contains(ativa), "ativa presente em ativas=false");
            assertFalse(porId(todas, inativa).path("ativa").asBoolean());

            expect(204, pages.categorias.ativar(token, inativa));
            assertTrue(porId(listar(token), inativa).path("ativa").asBoolean(), "reativada volta à lista");
        }
    }

    @Test
    @DisplayName("MG-54 / TS-008 troca de tipo responde 409 com lançamentos e 200 sem lançamentos")
    void trocaDeTipo() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            String usada = criarCategoria(pages, token, "Com uso", "DESPESA").path("id").asText();
            String livre = criarCategoria(pages, token, "Sem uso", "DESPESA").path("id").asText();
            lancarEm(token, usada);

            assertConflito(expect(409, pages.categorias.editar(token, usada,
                    json(corpoCategoria("Com uso", "RECEITA")))), ROTA + "/" + usada);
            assertEquals("DESPESA", porId(listar(token), usada).path("tipo").asText());

            var editada = expect(200, pages.categorias.editar(token, livre,
                    json(corpoCategoria("Sem uso", "RECEITA")))).json();
            assertEquals("RECEITA", editada.path("tipo").asText());
            assertEquals("RECEITA", porId(listar(token), livre).path("tipo").asText());
        }
    }

    @Test
    @DisplayName("MG-54 / TS-009 ícone ausente, shopping_cart e 40 caracteres são aceitos no POST e no PUT")
    void iconeValido() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            String editavel = criarCategoria(pages, token, "Editável", "DESPESA").path("id").asText();
            int sequencia = 0;
            for (String icone : new String[] {"shopping_cart", "a".repeat(40), null}) {
                var corpo = corpoCategoria("Ícone " + sequencia++, "DESPESA");
                if (icone != null) {
                    corpo.put("icone", icone);
                }
                var criada = expect(201, pages.categorias.criar(token, json(corpo))).json();
                assertIcone(icone, criada);

                corpo.put("nome", "Editável");
                assertIcone(icone, expect(200, pages.categorias.editar(token, editavel, json(corpo))).json());
                assertIcone(icone, porId(listar(token), editavel));
            }
        }
    }

    @Test
    @DisplayName("MG-54 / TS-009 ícone com 41 caracteres, maiúscula, hífen ou espaço responde 400 no campo icone")
    void iconeInvalido() throws Exception {
        try (var qa = ContaQa.criar(pages, CARD)) {
            String token = qa.access();
            var corpoOriginal = corpoCategoria("Estável", "DESPESA");
            corpoOriginal.put("icone", "pets");
            var original = expect(201, pages.categorias.criar(token, json(corpoOriginal))).json();
            String id = original.path("id").asText();
            int total = listar(token).size();

            for (String icone : List.of("a".repeat(41), "Shopping_cart", "shopping-cart", "shopping cart",
                    "Shopping-Cart")) {
                var corpo = corpoCategoria("Inválida", "DESPESA");
                corpo.put("icone", icone);
                assertIconeRecusado(expect(400, pages.categorias.criar(token, json(corpo))), ROTA, icone);
                assertIconeRecusado(expect(400, pages.categorias.editar(token, id, json(corpo))), ROTA + "/" + id,
                        icone);
            }

            assertEquals(total, listar(token).size(), "nada foi criado");
            assertEquals(original, porId(listar(token), id), "nada foi alterado");
        }
    }

    private JsonNode listar(String token) throws Exception {
        return expect(200, pages.categorias.listar(token)).json();
    }

    private void lancarEm(String token, String categoriaId) throws Exception {
        String conta = criarConta(pages, token, "Conta QA", "CORRENTE", "100.00").path("id").asText();
        expect(201, lancarNaCategoria(pages, token, conta, categoriaId, "DESPESA", "10.00", true));
    }

    private static void assertProibido(ApiResponse resposta, String rota) throws Exception {
        assertProblem(resposta, 403, "operação-não-permitida", "Operação não permitida", rota);
    }

    private static void assertConflito(ApiResponse resposta, String rota) throws Exception {
        assertProblem(resposta, 409, "conflito", "Conflito", rota);
    }

    private static void assertIcone(String esperado, JsonNode categoria) {
        if (esperado == null) {
            assertFalse(categoria.has("icone"), () -> "icone deveria estar ausente: " + categoria);
        } else {
            assertEquals(esperado, categoria.path("icone").asText());
        }
    }

    private static void assertIconeRecusado(ApiResponse resposta, String rota, String icone) throws Exception {
        assertProblem(resposta, 400, "dados-inválidos", "Dados inválidos", rota);
        List<String> campos = resposta.json().path("erros").findValuesAsText("campo");
        assertTrue(campos.contains("icone"), () -> "icone \"" + icone + "\" ausente em erros " + campos);
    }

    private static JsonNode buscar(JsonNode categorias, String nome, String tipo) {
        for (JsonNode categoria : categorias) {
            if (nome.equals(categoria.path("nome").asText()) && tipo.equals(categoria.path("tipo").asText())) {
                return categoria;
            }
        }
        throw new AssertionError("Categoria ausente: " + tipo + " " + nome);
    }

    private static JsonNode porId(JsonNode categorias, String id) {
        for (JsonNode categoria : categorias) {
            if (id.equals(categoria.path("id").asText())) {
                return categoria;
            }
        }
        throw new AssertionError("Categoria ausente na lista: " + id);
    }

    private static Set<String> nomes(JsonNode categorias, String tipo) {
        var nomes = new HashSet<String>();
        categorias.forEach(categoria -> {
            if (tipo.equals(categoria.path("tipo").asText())) {
                nomes.add(categoria.path("nome").asText());
            }
        });
        return nomes;
    }

    private static List<String> ids(JsonNode categorias) {
        var ids = new ArrayList<String>();
        categorias.forEach(categoria -> ids.add(categoria.path("id").asText()));
        return ids;
    }
}
