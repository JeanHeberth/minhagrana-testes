package com.br.minhagrana.pages;

import com.br.minhagrana.ApiResponse;

/** Recursos /lancamentos e /transferencias (HU-10 e HU-13); contas só precisam criar movimentações. */
public final class LancamentosPage extends HttpPage {
    private static final String LANCAMENTOS = ApiV1Page.PREFIXO + "/lancamentos";
    private static final String TRANSFERENCIAS = ApiV1Page.PREFIXO + "/transferencias";

    LancamentosPage(String baseUrl) {
        super(baseUrl);
    }

    public ApiResponse criar(String token, String corpo) throws Exception {
        return chamar("POST", LANCAMENTOS, token, corpo);
    }

    public ApiResponse transferir(String token, String corpo) throws Exception {
        return chamar("POST", TRANSFERENCIAS, token, corpo);
    }
}
