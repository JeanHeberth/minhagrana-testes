package com.br.minhagrana.pages;

import com.br.minhagrana.ApiResponse;

/** Recurso /contas (HU-08). */
public final class ContasPage extends HttpPage {
    private static final String CONTAS = ApiV1Page.PREFIXO + "/contas";

    ContasPage(String baseUrl) {
        super(baseUrl);
    }

    public ApiResponse listar(String token, boolean incluirArquivadas) throws Exception {
        return chamar("GET", CONTAS + (incluirArquivadas ? "?incluirArquivadas=true" : ""), token, null);
    }

    public ApiResponse criar(String token, String corpo) throws Exception {
        return chamar("POST", CONTAS, token, corpo);
    }

    public ApiResponse detalhar(String token, String id) throws Exception {
        return chamar("GET", CONTAS + "/" + id, token, null);
    }

    public ApiResponse editar(String token, String id, String corpo) throws Exception {
        return chamar("PUT", CONTAS + "/" + id, token, corpo);
    }

    public ApiResponse excluir(String token, String id) throws Exception {
        return chamar("DELETE", CONTAS + "/" + id, token, null);
    }

    public ApiResponse arquivar(String token, String id) throws Exception {
        return chamar("PATCH", CONTAS + "/" + id + "/arquivar", token, null);
    }

    public ApiResponse desarquivar(String token, String id) throws Exception {
        return chamar("PATCH", CONTAS + "/" + id + "/desarquivar", token, null);
    }
}
