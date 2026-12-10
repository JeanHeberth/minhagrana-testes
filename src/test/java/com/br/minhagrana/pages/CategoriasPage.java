package com.br.minhagrana.pages;

import com.br.minhagrana.ApiResponse;

/** Recurso /categorias (HU-09). */
public final class CategoriasPage extends HttpPage {
    private static final String CATEGORIAS = ApiV1Page.PREFIXO + "/categorias";

    CategoriasPage(String baseUrl) {
        super(baseUrl);
    }

    /** Sem parâmetros: a API responde só as categorias ativas. */
    public ApiResponse listar(String token) throws Exception {
        return chamar("GET", CATEGORIAS, token, null);
    }

    public ApiResponse listar(String token, boolean ativas) throws Exception {
        return chamar("GET", CATEGORIAS + "?ativas=" + ativas, token, null);
    }

    public ApiResponse criar(String token, String corpo) throws Exception {
        return chamar("POST", CATEGORIAS, token, corpo);
    }

    public ApiResponse editar(String token, String id, String corpo) throws Exception {
        return chamar("PUT", CATEGORIAS + "/" + id, token, corpo);
    }

    public ApiResponse excluir(String token, String id) throws Exception {
        return chamar("DELETE", CATEGORIAS + "/" + id, token, null);
    }

    public ApiResponse desativar(String token, String id) throws Exception {
        return chamar("PATCH", CATEGORIAS + "/" + id + "/desativar", token, null);
    }

    public ApiResponse ativar(String token, String id) throws Exception {
        return chamar("PATCH", CATEGORIAS + "/" + id + "/ativar", token, null);
    }
}
