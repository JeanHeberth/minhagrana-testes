package com.br.minhagrana.pages;

import com.br.minhagrana.ApiResponse;

/** Recurso /transferencias (HU-13): criação e exclusão dos dois lados. */
public final class TransferenciasPage extends HttpPage {
    private static final String TRANSFERENCIAS = ApiV1Page.PREFIXO + "/transferencias";

    TransferenciasPage(String baseUrl) {
        super(baseUrl);
    }

    public ApiResponse criar(String token, String corpo) throws Exception {
        return chamar("POST", TRANSFERENCIAS, token, corpo);
    }

    public ApiResponse excluir(String token, String id) throws Exception {
        return chamar("DELETE", TRANSFERENCIAS + "/" + id, token, null);
    }
}
