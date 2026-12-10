package com.br.minhagrana;

import com.br.minhagrana.pages.MailpitPage;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.br.minhagrana.ContaQa.json;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Recuperação de senha (MG-42, HU-06) pela API e pelo Mailpit. O token do link nunca entra em mensagem de
 * asserção nem em log: as verificações sobre o e-mail usam textos fixos.
 */
class RecuperacaoSenhaApiTest extends ApiTestSupport {

    private static final String MAILPIT_PADRAO = "http://localhost:8025";
    private static final String MAILPIT_URL = mailpitUrl();
    private static final Pattern LINK = Pattern.compile("https?://\\S+[?&]token=([^\\s&]+)");
    private static final String REDEFINIR = "/api/v1/auth/redefinir-senha";

    private final MailpitPage mailpit = new MailpitPage(MAILPIT_URL);

    @BeforeEach
    void mailpitDisponivel() {
        assumeTrue(mailpitNoAr(), () -> "Mailpit indisponível em " + MAILPIT_URL
                + ": suba o Mailpit usado pela API ou defina MAILPIT_URL");
    }

    @Test
    @DisplayName("MG-42 / TS-001 e-mail inexistente responde 202 e não envia e-mail")
    void emailInexistente() throws Exception {
        String ausente = "mg118-ausente-" + UUID.randomUUID() + "@example.invalid";
        expect(202, pedirRecuperacao(ausente));
        // Um pedido posterior de conta existente precisa chegar: prova que a caixa vazia não é falha de envio.
        try (var conta = ContaQa.criar(pages, "mg118")) {
            expect(202, pedirRecuperacao(conta.email));
            aguardarEmail(conta.email);
            assertEquals(0, totalDeEmails(ausente), "E-mails para o endereço sem conta");
            apagarEmails(conta.email);
        }
    }

    @Test
    @DisplayName("MG-42 / TS-002 e-mail cadastrado responde 202 e o link chega no Mailpit")
    void emailCadastrado() throws Exception {
        try (var conta = ContaQa.criar(pages, "mg118")) {
            expect(202, pedirRecuperacao(conta.email));
            var mensagem = aguardarEmail(conta.email);
            try {
                assertEquals(1, totalDeEmails(conta.email), "E-mails enviados à conta");
                assertEquals(conta.email.toLowerCase(), mensagem.path("To").path(0).path("Address").asText()
                        .toLowerCase(), "Destinatário");
                assertTrue(LINK.matcher(mensagem.path("Text").asText()).find(), "E-mail com link de redefinição");
            } finally {
                apagarEmails(conta.email);
            }
        }
    }

    @Test
    @DisplayName("MG-42 / TS-003 token válido redefine a senha com 204 e o login usa a nova")
    void tokenValido() throws Exception {
        try (var conta = ContaQa.criar(pages, "mg118")) {
            String antiga = conta.senha;
            String token = receberToken(conta);

            redefinirComSucesso(conta, token);

            assertFalse(expect(200, conta.login(conta.senha)).json().path("accessToken").asText().isBlank(),
                    "accessToken no login com a nova senha");
            expect(401, conta.login(antiga));
        }
    }

    @Test
    @DisplayName("MG-42 / TS-004 token reutilizado responde 400 Link inválido ou expirado")
    void tokenReutilizado() throws Exception {
        try (var conta = ContaQa.criar(pages, "mg118")) {
            String token = receberToken(conta);
            redefinirComSucesso(conta, token);
            String segunda = novaSenha();

            assertLinkInvalido(redefinir(token, segunda));

            expect(200, conta.login(conta.senha));
            expect(401, conta.login(segunda));
        }
    }

    @Test
    @DisplayName("MG-42 / TS-004 token com mais de 30 minutos responde 400 Link inválido ou expirado")
    void tokenExpirado() throws Exception {
        assumeTrue(MongoRecuperacaoFixture.configurada(),
                "Defina MG118_MONGO_URI e MG118_MONGO_DATABASE (escrita no banco da API de teste)");
        try (var conta = ContaQa.criar(pages, "mg118")) {
            String id = expect(200, pages.perfil.consultar(conta.access())).json().path("id").asText();
            String token = receberToken(conta);
            MongoRecuperacaoFixture.expirarLinkPendente(id);
            String nova = novaSenha();

            assertLinkInvalido(redefinir(token, nova));

            expect(200, conta.login(conta.senha));
            expect(401, conta.login(nova));
        }
    }

    @Test
    @DisplayName("MG-42 / TS-005 após redefinir, os refresh tokens antigos retornam 401")
    void refreshAntigos() throws Exception {
        try (var conta = ContaQa.criar(pages, "mg118")) {
            String primeiro = refresh(conta);
            String segundo = refresh(conta);

            redefinirComSucesso(conta, receberToken(conta));

            expect(401, renovar(primeiro));
            expect(401, renovar(segundo));
            // Controle: uma sessão aberta depois da redefinição continua renovando.
            expect(200, renovar(refresh(conta)));
        }
    }

    private ApiResponse pedirRecuperacao(String email) throws Exception {
        return pages.auth.recuperarSenha(json(Map.of("email", email)));
    }

    private ApiResponse redefinir(String token, String senha) throws Exception {
        return pages.auth.redefinirSenha(json(Map.of("token", token, "novaSenha", senha)));
    }

    private void redefinirComSucesso(ContaQa conta, String token) throws Exception {
        String nova = novaSenha();
        expect(204, redefinir(token, nova));
        conta.senhaAlterada(nova);
    }

    private static void assertLinkInvalido(ApiResponse resposta) throws Exception {
        expect(400, resposta);
        assertProblem(resposta, 400, "dados-inválidos", "Dados inválidos", REDEFINIR);
        assertEquals("Link inválido ou expirado", resposta.json().path("detail").asText(), "Campo detail");
    }

    /** Pede a recuperação, lê o token do e-mail e apaga a mensagem. */
    private String receberToken(ContaQa conta) throws Exception {
        expect(202, pedirRecuperacao(conta.email));
        var link = LINK.matcher(aguardarEmail(conta.email).path("Text").asText());
        assertTrue(link.find(), "E-mail com link de redefinição");
        apagarEmails(conta.email);
        return link.group(1);
    }

    private String refresh(ContaQa conta) throws Exception {
        String token = expect(200, conta.login(conta.senha)).json().path("refreshToken").asText();
        assertFalse(token.isBlank(), "Login deve retornar refresh token");
        return token;
    }

    private ApiResponse renovar(String refresh) throws Exception {
        return pages.auth.renovar(json(Map.of("refreshToken", refresh)));
    }

    private boolean mailpitNoAr() {
        try {
            return mailpit.informacoes().status() == 200;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    private int totalDeEmails(String email) throws Exception {
        return expect(200, mailpit.buscarPorDestinatario(email)).json().path("messages").size();
    }

    /** O envio é por SMTP e o Mailpit não notifica: consulta a caixa até a mensagem chegar. */
    private JsonNode aguardarEmail(String email) throws Exception {
        var limite = Instant.now().plus(Duration.ofSeconds(10));
        do {
            var mensagens = expect(200, mailpit.buscarPorDestinatario(email)).json().path("messages");
            if (!mensagens.isEmpty()) {
                return expect(200, mailpit.consultar(mensagens.path(0).path("ID").asText())).json();
            }
            TimeUnit.MILLISECONDS.sleep(200);
        } while (Instant.now().isBefore(limite));
        return fail("Nenhum e-mail chegou ao Mailpit em 10 s; confira se a API envia para " + MAILPIT_URL);
    }

    private void apagarEmails(String email) throws Exception {
        expect(200, mailpit.apagarPorDestinatario(email));
    }

    private static String novaSenha() {
        return "Qa1-" + UUID.randomUUID();
    }

    private static String mailpitUrl() {
        String definida = System.getenv("MAILPIT_URL");
        return definida == null || definida.isBlank() ? MAILPIT_PADRAO : definida.strip();
    }
}
