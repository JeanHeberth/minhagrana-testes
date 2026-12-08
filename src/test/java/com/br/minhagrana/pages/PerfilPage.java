package com.br.minhagrana.pages;

import com.br.minhagrana.ApiResponse;
import java.net.http.HttpRequest;

public final class PerfilPage extends HttpPage {
    private static final String PERFIL = ApiV1Page.PREFIXO + "/usuarios/me";

    PerfilPage(String baseUrl) {
        super(baseUrl);
    }

    public ApiResponse consultar(String token) throws Exception {
        return send(perfil(PERFIL, token).GET().build());
    }

    public ApiResponse editar(String token, String corpo) throws Exception {
        return enviarJson("PUT", PERFIL, token, corpo);
    }

    public ApiResponse trocarSenha(String token, String corpo) throws Exception {
        return enviarJson("PUT", PERFIL + "/senha", token, corpo);
    }

    public ApiResponse excluir(String token, String corpo) throws Exception {
        return enviarJson("DELETE", PERFIL, token, corpo);
    }

    private ApiResponse enviarJson(String metodo, String rota, String token, String corpo) throws Exception {
        return send(perfil(rota, token)
                .header("Content-Type", "application/json")
                .method(metodo, HttpRequest.BodyPublishers.ofString(corpo))
                .build());
    }

    private HttpRequest.Builder perfil(String rota, String token) {
        var requisicao = request(rota, "application/json, application/problem+json");
        if (token != null) {
            requisicao.header("Authorization", "Bearer " + token);
        }
        return requisicao;
    }
}
