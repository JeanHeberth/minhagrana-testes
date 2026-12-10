package com.br.minhagrana.pages;

import com.br.minhagrana.ApiResponse;

public final class PerfilPage extends HttpPage {
    private static final String PERFIL = ApiV1Page.PREFIXO + "/usuarios/me";

    PerfilPage(String baseUrl) {
        super(baseUrl);
    }

    public ApiResponse consultar(String token) throws Exception {
        return chamar("GET", PERFIL, token, null);
    }

    public ApiResponse editar(String token, String corpo) throws Exception {
        return chamar("PUT", PERFIL, token, corpo);
    }

    public ApiResponse trocarSenha(String token, String corpo) throws Exception {
        return chamar("PUT", PERFIL + "/senha", token, corpo);
    }

    public ApiResponse excluir(String token, String corpo) throws Exception {
        return chamar("DELETE", PERFIL, token, corpo);
    }
}
