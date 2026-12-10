package com.br.minhagrana;

import com.br.minhagrana.pages.ApiPages;
import java.util.Map;
import java.util.UUID;

import static com.br.minhagrana.ApiTestSupport.expect;

final class ContaQa implements AutoCloseable {

    private final ApiPages pages;
    final String email;
    String senha = "Qa1-" + UUID.randomUUID();

    private ContaQa(ApiPages pages, String card) {
        this.pages = pages;
        email = card + "-" + UUID.randomUUID() + "@example.invalid";
    }

    static ContaQa criar(ApiPages pages, String card) throws Exception {
        var conta = new ContaQa(pages, card);
        expect(201, pages.auth.cadastrar(json(Map.of("nome", "Conta QA", "email", conta.email, "senha", conta.senha))));
        return conta;
    }

    ApiResponse login(String tentativa) throws Exception {
        return pages.auth.login(json(Map.of("email", email, "senha", tentativa)));
    }

    /** Mantém login e exclusão funcionando depois de uma redefinição de senha. */
    void senhaAlterada(String nova) {
        senha = nova;
    }

    String access() throws Exception {
        return expect(200, login(senha)).json().path("accessToken").asText();
    }

    @Override
    public void close() throws Exception {
        expect(204, pages.perfil.excluir(access(), json(Map.of("senha", senha))));
    }

    static String json(Map<String, ?> dados) throws Exception {
        return ApiResponse.JSON.writeValueAsString(dados);
    }
}
