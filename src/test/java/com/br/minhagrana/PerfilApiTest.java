package com.br.minhagrana;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@DisplayName("MG-46 / QA-BE-05 Perfil")
class PerfilApiTest extends ApiTestSupport {
    private static final String NOME = "Perfil QA";
    private final List<ContaTeste> contas = new ArrayList<>();

    @Test
    @DisplayName("MG-46 / TS-001 consulta apenas o perfil do titular do token")
    void consultaPerfil() throws Exception {
        var titular = cadastrar();
        var outro = cadastrar();
        verificarPerfil(expect(200, pages.perfil.consultar(token(titular))).json(), titular, NOME);
        verificarPerfil(expect(200, pages.perfil.consultar(token(outro))).json(), outro, NOME);
    }

    @Test
    @DisplayName("MG-46 / TS-002 persiste o nome atualizado, inclusive nos limites permitidos")
    void editaNome() throws Exception {
        var conta = cadastrar();
        String token = token(conta);
        for (String nome : List.of("QA", "Nome atualizado", "N".repeat(100))) {
            verificarPerfil(expect(200, pages.perfil.editar(token, json(Map.of("nome", nome)))).json(), conta, nome);
            verificarPerfil(expect(200, pages.perfil.consultar(token)).json(), conta, nome);
        }
    }

    @Test
    @DisplayName("MG-46 / TS-002 rejeita nome ausente, vazio ou fora dos limites")
    void rejeitaNomeInvalido() throws Exception {
        var conta = cadastrar();
        String token = token(conta);
        for (String corpo : List.of("{}", "{\"nome\":null}", "{\"nome\":\"\"}", "{\"nome\":\" \"}",
                "{\"nome\":\"X\"}", json(Map.of("nome", "N".repeat(101))))) {
            expect(400, pages.perfil.editar(token, corpo));
        }
        verificarPerfil(expect(200, pages.perfil.consultar(token)).json(), conta, NOME);
    }

    @Test
    @DisplayName("MG-46 / TS-003 troca a senha e valida as credenciais no login")
    void trocaSenha() throws Exception {
        var conta = cadastrar();
        for (String nova : List.of("Senha008", "Senha" + "1".repeat(59))) {
            String anterior = conta.senha;
            expect(204, pages.perfil.trocarSenha(token(conta), troca(anterior, nova)));
            conta.senha = nova;
            expect(401, login(conta, anterior));
            expect(200, login(conta, nova));
        }
    }

    @Test
    @DisplayName("MG-46 / TS-003 rejeita senha atual incorreta e campos inválidos")
    void rejeitaTrocaInvalida() throws Exception {
        var conta = cadastrar();
        String token = token(conta);
        expect(400, pages.perfil.trocarSenha(token, troca("SenhaIncorreta1", "NovaSenha123")));
        expect(400, pages.perfil.trocarSenha(token, json(Map.of("novaSenha", "NovaSenha123"))));
        expect(400, pages.perfil.trocarSenha(token, json(Map.of("senhaAtual", conta.senha))));
        expect(400, pages.perfil.trocarSenha(token, troca("", "NovaSenha123")));
        for (String nova : List.of("", "Senha12", "Senha" + "1".repeat(60), "somenteletras", "12345678")) {
            expect(400, pages.perfil.trocarSenha(token, troca(conta.senha, nova)));
        }
        expect(200, login(conta, conta.senha));
    }

    @Test
    @DisplayName("MG-46 / TS-004 rejeita senha ausente ou incorreta e preserva a conta")
    void rejeitaExclusaoInvalida() throws Exception {
        var conta = cadastrar();
        String token = token(conta);
        for (String corpo : List.of("{}", "{\"senha\":null}", "{\"senha\":\"\"}", senha("SenhaIncorreta1"))) {
            expect(400, pages.perfil.excluir(token, corpo));
        }
        verificarPerfil(expect(200, pages.perfil.consultar(token)).json(), conta, NOME);
    }

    @Test
    @DisplayName("MG-46 / TS-004 exclui a conta e invalida suas credenciais sem afetar outro usuário")
    void excluiConta() throws Exception {
        var conta = cadastrar();
        var outro = cadastrar();
        String token = token(conta);
        String tokenOutro = token(outro);
        excluir(conta, token);
        expect(401, login(conta, conta.senha));
        verificarPerfil(expect(200, pages.perfil.consultar(tokenOutro)).json(), outro, NOME);
    }

    @Test
    @DisplayName("MG-46 / TS-004 remove documentos do usuário nas coleções do MongoDB")
    void removeDocumentos() throws Exception {
        assumeTrue(MongoPerfilFixture.configurada(), "Defina MG46_MONGO_URI e MG46_MONGO_DATABASE");
        var conta = cadastrar();
        String token = token(conta);
        assertTrue(MongoPerfilFixture.colecoesComDados(conta.id, conta.email).containsAll(
                List.of("usuarios", "refresh_tokens")), "Confirme a massa e o banco antes da exclusão");
        excluir(conta, token);
        assertEquals(List.of(), MongoPerfilFixture.colecoesComDados(conta.id, conta.email));
    }

    @Test
    @DisplayName("MG-46 / TS-005 as operações de perfil exigem token")
    void rejeitaSemToken() throws Exception {
        verificarAcessoNegado(null);
    }

    @Test
    @DisplayName("MG-46 / TS-005 as operações de perfil rejeitam token expirado")
    void rejeitaTokenExpirado() throws Exception {
        String token = System.getenv("MG46_TOKEN_EXPIRADO");
        assumeTrue(token != null && !token.isBlank(), "Defina MG46_TOKEN_EXPIRADO com um token emitido pela API alvo");
        var partes = token.split("\\.");
        assertEquals(3, partes.length, "A fixture deve ser um JWT");
        long expiracao = ApiResponse.JSON.readTree(Base64.getUrlDecoder().decode(partes[1])).path("exp").asLong();
        assertTrue(expiracao > 0 && Instant.ofEpochSecond(expiracao).isBefore(Instant.now().minusSeconds(60)),
                "Use um token expirado há mais de 60 segundos");
        verificarAcessoNegado(token);
    }

    private void verificarAcessoNegado(String token) throws Exception {
        assertAll(
                () -> expect(401, pages.perfil.consultar(token)),
                () -> expect(401, pages.perfil.editar(token, json(Map.of("nome", "Nome QA")))),
                () -> expect(401, pages.perfil.trocarSenha(token, troca("SenhaAtual1", "NovaSenha123"))),
                () -> expect(401, pages.perfil.excluir(token, senha("SenhaAtual1"))));
    }

    @AfterEach
    void limparContas() {
        assertAll("Limpeza das contas sintéticas", List.copyOf(contas).stream()
                .<Executable>map(conta -> () -> excluir(conta, token(conta))));
    }

    private ContaTeste cadastrar() throws Exception {
        String email = "mg46-" + UUID.randomUUID() + "@minhagrana.test";
        String senha = "Qa1-" + UUID.randomUUID();
        var resposta = expect(201, pages.auth.cadastrar(json(Map.of("nome", NOME, "email", email, "senha", senha))));
        var conta = new ContaTeste(email, senha);
        contas.add(conta);
        conta.id = resposta.json().path("id").asText();
        assertFalse(conta.id.isBlank(), "Cadastro deve retornar o id");
        return conta;
    }

    private ApiResponse login(ContaTeste conta, String senha) throws Exception {
        return pages.auth.login(json(Map.of("email", conta.email, "senha", senha)));
    }

    private String token(ContaTeste conta) throws Exception {
        String token = expect(200, login(conta, conta.senha)).json().path("accessToken").asText();
        assertFalse(token.isBlank(), "Login deve retornar accessToken");
        return token;
    }

    private void excluir(ContaTeste conta, String token) throws Exception {
        expect(204, pages.perfil.excluir(token, senha(conta.senha)));
        contas.remove(conta);
    }

    private static void verificarPerfil(JsonNode perfil, ContaTeste conta, String nome) {
        assertEquals(conta.id, perfil.path("id").asText());
        assertEquals(conta.email, perfil.path("email").asText());
        assertEquals(nome, perfil.path("nome").asText());
    }

    private static String troca(String atual, String nova) throws Exception {
        return json(Map.of("senhaAtual", atual, "novaSenha", nova));
    }

    private static String senha(String senha) throws Exception {
        return json(Map.of("senha", senha));
    }

    private static String json(Map<String, String> campos) throws Exception {
        return ApiResponse.JSON.writeValueAsString(campos);
    }

    private static final class ContaTeste {
        final String email;
        String senha;
        String id;

        ContaTeste(String email, String senha) {
            this.email = email;
            this.senha = senha;
        }
    }
}
