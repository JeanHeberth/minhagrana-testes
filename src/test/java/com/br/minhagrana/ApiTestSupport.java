package com.br.minhagrana;

import com.br.minhagrana.pages.ApiPages;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

abstract class ApiTestSupport {
    static final String PROBLEM_JSON = "application/problem+json";
    static final String ERROS = "https://minhagrana.dev/erros/";

    /** API local do docker compose; API_BASE_URL aponta para outro ambiente. */
    static final String API_PADRAO = "http://localhost:8089";
    static final String BASE_URL = baseUrl();
    /** Caminho de publicação da API (context path), como /minhagrana-api no hml; vazio na raiz. */
    static final String CONTEXT_PATH = contextPath(BASE_URL);

    final ApiPages pages = new ApiPages(BASE_URL);

    private static String baseUrl() {
        String definida = System.getenv("API_BASE_URL");
        return definida == null || definida.isBlank() ? API_PADRAO : definida.strip();
    }

    private static String contextPath(String baseUrl) {
        String caminho = java.net.URI.create(baseUrl).getPath();
        return caminho == null ? "" : caminho.replaceAll("/+$", "");
    }

    static ApiResponse expect(int expected, ApiResponse response) {
        var request = response.response().request();
        assertEquals(expected, response.status(), () -> request.method() + " " + request.uri().getPath());
        return response;
    }

    /** Erro no formato Problem Details (RFC 9457) com os tipos do contrato. */
    static void assertProblem(ApiResponse response, int status, String tipo, String titulo, String instancia)
            throws Exception {
        String contentType = response.header("Content-Type");
        assertNotNull(contentType, "Cabeçalho Content-Type");
        assertTrue(contentType.startsWith(PROBLEM_JSON), () -> "Content-Type " + contentType);
        var json = response.json();
        assertEquals(ERROS + tipo, json.path("type").asText(), "Campo type");
        assertEquals(titulo, json.path("title").asText(), "Campo title");
        assertEquals(status, json.path("status").asInt(), "Campo status");
        assertTrue(!json.path("detail").asText().isBlank(), "Campo detail preenchido");
        // instance é o caminho real da requisição, com o context path do ambiente.
        assertEquals(CONTEXT_PATH + instancia, json.path("instance").asText(), "Campo instance");
    }
}
