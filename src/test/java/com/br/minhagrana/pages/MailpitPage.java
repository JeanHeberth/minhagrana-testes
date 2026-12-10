package com.br.minhagrana.pages;

import com.br.minhagrana.ApiResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** API do Mailpit, a caixa de e-mails do ambiente de teste (MAILPIT_URL). */
public final class MailpitPage extends HttpPage {
    private static final String BASE = "/api/v1";

    public MailpitPage(String mailpitUrl) {
        super(mailpitUrl);
    }

    public ApiResponse informacoes() throws IOException, InterruptedException {
        return chamar("GET", BASE + "/info", null, null);
    }

    /** Mensagens enviadas ao destinatário, sem o corpo. */
    public ApiResponse buscarPorDestinatario(String email) throws IOException, InterruptedException {
        return chamar("GET", busca(email), null, null);
    }

    public ApiResponse consultar(String id) throws IOException, InterruptedException {
        return chamar("GET", BASE + "/message/" + id, null, null);
    }

    /** Apaga as mensagens do destinatário, para não deixar links de redefinição na caixa. */
    public ApiResponse apagarPorDestinatario(String email) throws IOException, InterruptedException {
        return chamar("DELETE", busca(email), null, null);
    }

    private static String busca(String email) {
        return BASE + "/search?query=" + URLEncoder.encode("to:\"" + email + "\"", StandardCharsets.UTF_8);
    }
}
