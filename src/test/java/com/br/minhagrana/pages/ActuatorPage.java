package com.br.minhagrana.pages;

import com.br.minhagrana.ApiResponse;

/** Rotas de operação do Spring Boot Actuator, fora do prefixo /api/v1. */
public final class ActuatorPage extends HttpPage {
    ActuatorPage(String baseUrl) {
        super(baseUrl);
    }

    public ApiResponse health() throws Exception {
        return send(request("/actuator/health", "application/json").GET().build());
    }
}
