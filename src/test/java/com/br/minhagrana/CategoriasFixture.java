package com.br.minhagrana;

import com.br.minhagrana.pages.ApiPages;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.LinkedHashMap;
import java.util.Map;

import static com.br.minhagrana.ApiTestSupport.expect;

/** Massa sintética de categorias, reaproveitável pelos testes de lançamentos. */
final class CategoriasFixture {
    private CategoriasFixture() {
    }

    static Map<String, Object> corpoCategoria(String nome, String tipo) {
        var corpo = new LinkedHashMap<String, Object>();
        corpo.put("nome", nome);
        corpo.put("tipo", tipo);
        return corpo;
    }

    static JsonNode criarCategoria(ApiPages pages, String token, String nome, String tipo) throws Exception {
        return expect(201, pages.categorias.criar(token, ContaQa.json(corpoCategoria(nome, tipo)))).json();
    }
}
