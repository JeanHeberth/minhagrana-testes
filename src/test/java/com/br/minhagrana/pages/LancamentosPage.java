package com.br.minhagrana.pages;

import com.br.minhagrana.ApiResponse;

/** Recursos /lancamentos e /transferencias (HU-10 e HU-13); os testes usam criação, consulta, pagamento e transferência. */
public final class LancamentosPage extends HttpPage {
    private static final String LANCAMENTOS = ApiV1Page.PREFIXO + "/lancamentos";
    private static final String TRANSFERENCIAS = ApiV1Page.PREFIXO + "/transferencias";

    LancamentosPage(String baseUrl) {
        super(baseUrl);
    }

    public ApiResponse criar(String token, String corpo) throws Exception {
        return chamar("POST", LANCAMENTOS, token, corpo);
    }

    /** Lista com os filtros de período; sem eles a API responde só o mês atual. */
    public ApiResponse listar(String token, String inicio, String fim) throws Exception {
        return chamar("GET", LANCAMENTOS + "?inicio=" + inicio + "&fim=" + fim + "&size=100", token, null);
    }

    public ApiResponse detalhar(String token, String id) throws Exception {
        return chamar("GET", LANCAMENTOS + "/" + id, token, null);
    }

    /** PATCH /lancamentos/{id}/pagar; corpo nulo envia a requisição sem body. */
    public ApiResponse pagar(String token, String id, String corpo) throws Exception {
        return chamar("PATCH", LANCAMENTOS + "/" + id + "/pagar", token, corpo);
    }

    public ApiResponse transferir(String token, String corpo) throws Exception {
        return chamar("POST", TRANSFERENCIAS, token, corpo);
    }
}
