package com.br.minhagrana.pages;

import com.br.minhagrana.ApiResponse;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Collectors;

/** Recursos /lancamentos e /transferencias (HU-10 e HU-13); criação, consulta, edição, exclusão, pagamento e transferência. */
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

    /** GET /lancamentos só com os parâmetros informados, codificados; mapa vazio não envia query string. */
    public ApiResponse listar(String token, Map<String, ?> parametros) throws Exception {
        String consulta = parametros.entrySet().stream()
                .map(parametro -> codificar(parametro.getKey()) + "=" + codificar(String.valueOf(parametro.getValue())))
                .collect(Collectors.joining("&"));
        return chamar("GET", consulta.isEmpty() ? LANCAMENTOS : LANCAMENTOS + "?" + consulta, token, null);
    }

    private static String codificar(String texto) {
        return URLEncoder.encode(texto, StandardCharsets.UTF_8).replace("+", "%20");
    }

    public ApiResponse detalhar(String token, String id) throws Exception {
        return chamar("GET", LANCAMENTOS + "/" + id, token, null);
    }

    /** PATCH /lancamentos/{id}/pagar; corpo nulo envia a requisição sem body. */
    public ApiResponse pagar(String token, String id, String corpo) throws Exception {
        return chamar("PATCH", LANCAMENTOS + "/" + id + "/pagar", token, corpo);
    }

    public ApiResponse editar(String token, String id, String corpo) throws Exception {
        return chamar("PUT", LANCAMENTOS + "/" + id, token, corpo);
    }

    /** DELETE sem o parâmetro escopo. */
    public ApiResponse excluir(String token, String id) throws Exception {
        return chamar("DELETE", LANCAMENTOS + "/" + id, token, null);
    }

    public ApiResponse excluir(String token, String id, String escopo) throws Exception {
        return chamar("DELETE", LANCAMENTOS + "/" + id + "?escopo=" + codificar(escopo), token, null);
    }

    public ApiResponse transferir(String token, String corpo) throws Exception {
        return chamar("POST", TRANSFERENCIAS, token, corpo);
    }
}
