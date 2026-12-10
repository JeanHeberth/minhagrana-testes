package com.br.minhagrana.pages;

import com.br.minhagrana.ApiResponse;

/** Recurso /categorias (HU-09); os testes de contas só precisam listar as categorias padrão. */
public final class CategoriasPage extends HttpPage {
    CategoriasPage(String baseUrl) {
        super(baseUrl);
    }

    public ApiResponse listar(String token) throws Exception {
        return chamar("GET", ApiV1Page.PREFIXO + "/categorias", token, null);
    }
}
