package com.br.minhagrana;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertNotNull;

public record ApiResponse(HttpResponse<String> response) {
    static final ObjectMapper JSON = new ObjectMapper();

    int status() {
        return response.statusCode();
    }

    String body() {
        return response.body();
    }

    JsonNode json() throws JsonProcessingException {
        JsonNode payload = JSON.readTree(body());
        assertNotNull(payload, "A resposta deve conter JSON");
        return payload;
    }

    String header(String name) {
        return response.headers().firstValue(name).orElse(null);
    }
}
