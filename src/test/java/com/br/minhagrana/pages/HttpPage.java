package com.br.minhagrana.pages;

import com.br.minhagrana.ApiResponse;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** Base dos objetos de API: monta a URL a partir de API_BASE_URL e executa a requisição. */
abstract class HttpPage {
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private final String baseUrl;

    HttpPage(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    HttpRequest.Builder request(String path, String accept) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalStateException("Defina API_BASE_URL, como http://localhost:8089");
        }
        String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return HttpRequest.newBuilder(URI.create(base + path))
                .timeout(Duration.ofSeconds(30))
                .header("Accept", accept);
    }

    /** Chamada JSON autenticada: sem token omite o Authorization; sem corpo não envia payload. */
    ApiResponse chamar(String metodo, String rota, String token, String corpo) throws IOException, InterruptedException {
        var requisicao = request(rota, "application/json, application/problem+json");
        if (token != null) {
            requisicao.header("Authorization", "Bearer " + token);
        }
        if (corpo == null) {
            requisicao.method(metodo, HttpRequest.BodyPublishers.noBody());
        } else {
            requisicao.header("Content-Type", "application/json")
                    .method(metodo, HttpRequest.BodyPublishers.ofString(corpo));
        }
        return send(requisicao.build());
    }

    ApiResponse send(HttpRequest request) throws IOException, InterruptedException {
        return new ApiResponse(CLIENT.send(request, HttpResponse.BodyHandlers.ofString()));
    }
}
