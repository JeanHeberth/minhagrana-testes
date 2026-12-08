package com.br.minhagrana.pages;

import com.br.minhagrana.ApiResponse;
import java.net.http.HttpRequest;

/**
 * Chamadas genéricas sob /api/v1, usadas pelo smoke enquanto os recursos de negócio não têm objeto próprio.
 * Cada recurso novo (auth, contas, categorias...) ganha sua classe neste pacote.
 */
public final class ApiV1Page extends HttpPage {
    public static final String PREFIXO = "/api/v1";

    ApiV1Page(String baseUrl) {
        super(baseUrl);
    }

    public ApiResponse get(String caminho) throws Exception {
        return send(request(PREFIXO + caminho, "application/json").GET().build());
    }

    public ApiResponse getComBearer(String caminho, String token) throws Exception {
        return send(request(PREFIXO + caminho, "application/json, application/problem+json")
                .header("Authorization", "Bearer " + token).GET().build());
    }

    public ApiResponse postJson(String caminho, String corpo) throws Exception {
        return send(request(PREFIXO + caminho, "application/json")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(corpo))
                .build());
    }
}
