package com.br.minhagrana.pages;

import com.br.minhagrana.ApiResponse;

/** Swagger UI e contrato OpenAPI gerado pelo springdoc. */
public final class DocumentacaoPage extends HttpPage {
    DocumentacaoPage(String baseUrl) {
        super(baseUrl);
    }

    public ApiResponse swaggerUi() throws Exception {
        return send(request("/swagger-ui/index.html", "text/html").GET().build());
    }

    public ApiResponse apiDocs() throws Exception {
        return send(request("/v3/api-docs", "application/json").GET().build());
    }
}
