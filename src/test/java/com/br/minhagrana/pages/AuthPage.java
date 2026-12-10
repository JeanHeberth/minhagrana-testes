package com.br.minhagrana.pages;

import com.br.minhagrana.ApiResponse;
import java.net.http.HttpRequest;

/** Recurso /api/v1/auth: cadastro (HU-04), login (HU-05) e recuperação de senha (HU-06). Rotas públicas, sem token. */
public final class AuthPage extends HttpPage {
    public static final String BASE = ApiV1Page.PREFIXO + "/auth";
    public static final String CADASTRO = BASE + "/cadastro";
    public static final String LOGIN = BASE + "/login";

    AuthPage(String baseUrl) {
        super(baseUrl);
    }

    /** POST /auth/cadastro com o corpo JSON já montado pelo teste. */
    public ApiResponse cadastrar(String corpoJson) throws Exception {
        return postJson(CADASTRO, corpoJson);
    }

    /** POST /auth/login com o corpo JSON já montado pelo teste. */
    public ApiResponse login(String corpoJson) throws Exception {
        return postJson(LOGIN, corpoJson);
    }

    public ApiResponse renovar(String corpo) throws Exception {
        return postJson(BASE + "/refresh", corpo);
    }

    /** POST /auth/recuperar-senha com o corpo JSON já montado pelo teste. */
    public ApiResponse recuperarSenha(String corpo) throws Exception {
        return postJson(BASE + "/recuperar-senha", corpo);
    }

    /** POST /auth/redefinir-senha com o corpo JSON já montado pelo teste. */
    public ApiResponse redefinirSenha(String corpo) throws Exception {
        return postJson(BASE + "/redefinir-senha", corpo);
    }

    public ApiResponse sair(String corpo) throws Exception {
        return postJson(BASE + "/logout", corpo);
    }

    private ApiResponse postJson(String caminho, String corpo) throws Exception {
        return send(request(caminho, "application/json")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(corpo))
                .build());
    }
}
