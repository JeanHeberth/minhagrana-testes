package com.br.minhagrana;

import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.br.minhagrana.ContaQa.json;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class AuthApiTest extends ApiTestSupport {

    @Test
    @DisplayName("MG-38 / TS-001 emite o par de tokens válido")
    void loginValido() throws Exception {
        try (var conta = ContaQa.criar(pages, "mg38")) {
            var resultado = expect(200, conta.login(conta.senha)).json();
            assertEquals(900, resultado.path("expiresIn").asInt());
            assertFalse(resultado.path("refreshToken").asText().isBlank());
            var access = resultado.path("accessToken").asText();
            var claims = ApiResponse.JSON.readTree(Base64.getUrlDecoder().decode(access.split("\\.")[1]));
            assertEquals(900L, claims.path("exp").asLong() - claims.path("iat").asLong());
            expect(200, pages.perfil.consultar(access));
        }
    }

    @Test
    @DisplayName("MG-38 / TS-002 senha incorreta e e-mail inexistente têm o mesmo erro")
    void credenciaisInvalidas() throws Exception {
        try (var conta = ContaQa.criar(pages, "mg38")) {
            var incorreta = expect(401, conta.login("Incorreta123")).json();
            var inexistente = expect(401, pages.auth.login(json(Map.of("email", "ausente-" + conta.email,
                    "senha", "Incorreta123")))).json();
            assertEquals(incorreta.path("detail"), inexistente.path("detail"));
            assertEquals(incorreta.path("type"), inexistente.path("type"));
        }
    }

    @Test
    @DisplayName("MG-38 / TS-003 a sexta tentativa bloqueia inclusive com senha correta")
    void bloqueio() throws Exception {
        var conta = ContaQa.criar(pages, "mg38");
        String access = conta.access();
        try {
            for (int tentativa = 0; tentativa < 5; tentativa++) {
                expect(401, conta.login("Incorreta123"));
            }
            var limite = expect(429, conta.login(conta.senha));
            long segundos = Long.parseLong(limite.header("Retry-After"));
            assertTrue(segundos > 0 && segundos <= 900);
        } finally {
            expect(204, pages.perfil.excluir(access, json(Map.of("senha", conta.senha))));
        }
    }

    @Test
    @DisplayName("MG-38 / TS-004 access token expirado é recusado")
    void accessExpirado() throws Exception {
        String token = System.getenv("MG46_TOKEN_EXPIRADO");
        assumeTrue(token != null && !token.isBlank(), "Forneça um JWT expirado assinado pela API alvo");
        var claims = ApiResponse.JSON.readTree(Base64.getUrlDecoder().decode(token.split("\\.")[1]));
        assertTrue(Instant.ofEpochSecond(claims.path("exp").asLong()).isBefore(Instant.now()));
        expect(401, pages.perfil.consultar(token));
    }

    @Test
    @DisplayName("MG-38 / TS-005 reuso de refresh rotacionado revoga as sessões da conta")
    void rotacao() throws Exception {
        try (var conta = ContaQa.criar(pages, "mg38"); var outra = ContaQa.criar(pages, "mg38")) {
            String primeiro = refresh(conta);
            String segundo = refresh(conta);
            String tokenDaOutra = refresh(outra);
            String rotacionado = expect(200, pages.auth.renovar(corpo(primeiro))).json().path("refreshToken").asText();
            assertFalse(rotacionado.isBlank());
            assertNotEquals(primeiro, rotacionado);
            expect(401, pages.auth.renovar(corpo(primeiro)));
            expect(401, pages.auth.renovar(corpo(rotacionado)));
            expect(401, pages.auth.renovar(corpo(segundo)));
            expect(200, pages.auth.renovar(corpo(tokenDaOutra)));
        }
    }

    @Test
    @DisplayName("MG-38 / TS-006 logout revoga o refresh")
    void logout() throws Exception {
        try (var conta = ContaQa.criar(pages, "mg38")) {
            String refresh = refresh(conta);
            expect(204, pages.auth.sair(corpo(refresh)));
            expect(401, pages.auth.renovar(corpo(refresh)));
        }
    }

    private String refresh(ContaQa conta) throws Exception {
        String token = expect(200, conta.login(conta.senha)).json().path("refreshToken").asText();
        assertFalse(token.isBlank(), "Login deve retornar refresh token");
        return token;
    }

    private static String corpo(String refresh) throws Exception {
        return json(Map.of("refreshToken", refresh));
    }
}
