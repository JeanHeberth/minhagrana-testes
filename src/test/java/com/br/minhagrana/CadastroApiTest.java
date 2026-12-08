package com.br.minhagrana;

import com.br.minhagrana.pages.AuthPage;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * QA-BE-02 (MG-34): POST /auth/cadastro, valida o BE-02 (MG-33) da HU-04.
 * Cada teste usa um e-mail novo (qa-...@minhagrana.test), então a suíte pode rodar várias vezes no mesmo banco.
 */
@Tag("cadastro")
class CadastroApiTest extends ApiTestSupport {

    private static final String SENHA_VALIDA = "Senha123";

    @Test
    @DisplayName("MG-34 / TS-001 dados válidos respondem 201 com Location e o usuário criado")
    void cadastroValidoResponde201() throws Exception {
        String email = emailNovo();

        var resposta = expect(201, pages.auth.cadastrar(corpo("Usuário QA", email, SENHA_VALIDA)));

        assertTrue(resposta.header("Content-Type").startsWith("application/json"), "Content-Type JSON");
        String location = resposta.header("Location");
        assertTrue(location != null && location.endsWith("/api/v1/usuarios/me"), () -> "Location " + location);
        JsonNode usuario = resposta.json();
        assertFalse(usuario.path("id").asText().isBlank(), "Campo id");
        assertEquals("Usuário QA", usuario.path("nome").asText(), "Campo nome");
        assertEquals(email, usuario.path("email").asText(), "Campo email");
        assertFalse(usuario.path("criadoEm").asText().isBlank(), "Campo criadoEm");
    }

    @Test
    @Disabled("BLOQUEADO: não há rota de categorias na API (GET /categorias chega na HU de categorias); "
            + "as categorias padrão globais foram conferidas direto no banco, com evidência no card")
    @DisplayName("MG-34 / TS-001 usuário novo enxerga as categorias padrão")
    void usuarioNovoTemCategoriasPadrao() {
    }

    @Test
    @DisplayName("MG-34 / TS-002 e-mail já cadastrado com outra caixa responde 409 E-mail já cadastrado")
    void emailDuplicadoComOutraCaixaResponde409() throws Exception {
        String email = emailNovo();
        expect(201, pages.auth.cadastrar(corpo("Usuário QA", email, SENHA_VALIDA)));

        var resposta = expect(409, pages.auth.cadastrar(corpo("Outro QA", email.toUpperCase(Locale.ROOT), SENHA_VALIDA)));

        assertProblem(resposta, 409, "conflito", "Conflito", AuthPage.CADASTRO);
        assertEquals("E-mail já cadastrado", resposta.json().path("detail").asText(), "Campo detail");
    }

    @Test
    @DisplayName("MG-34 / TS-002 e-mail com maiúsculas é gravado em minúsculas (RN01)")
    void emailGravadoEmMinusculas() throws Exception {
        String email = emailNovo();

        var resposta = expect(201, pages.auth.cadastrar(corpo("Usuário QA", email.toUpperCase(Locale.ROOT), SENHA_VALIDA)));

        assertEquals(email, resposta.json().path("email").asText(), "Campo email normalizado");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("senhasForaDaRn02")
    @DisplayName("MG-34 / TS-003 senha fora da RN02 responde 400 com erros[].campo = senha")
    void senhaForaDaRn02Responde400(String caso, String senha) throws Exception {
        var resposta = expect(400, pages.auth.cadastrar(corpo("Usuário QA", emailNovo(), senha)));

        assertProblem(resposta, 400, "dados-inválidos", "Dados inválidos", AuthPage.CADASTRO);
        // MG-95: um único item em erros[], sem repetir o campo senha.
        assertEquals(List.of("senha"), camposComErro(resposta), "Um único erro, no campo senha");
    }

    static Stream<Arguments> senhasForaDaRn02() {
        return Stream.of(
                Arguments.of("3 caracteres", "abc"),
                Arguments.of("7 caracteres", "Abcdef1"),
                Arguments.of("65 caracteres", "A1" + "b".repeat(63)),
                Arguments.of("sem número", "SomenteLetras"),
                Arguments.of("sem letra", "12345678"),
                Arguments.of("vazia", ""));
    }

    @ParameterizedTest(name = "{0} caracteres")
    @ValueSource(ints = {8, 64})
    @DisplayName("MG-34 / TS-004 senha com exatamente 8 e 64 caracteres válidos responde 201 (borda)")
    void senhaNaBordaResponde201(int tamanho) throws Exception {
        String senha = "A1" + "b".repeat(tamanho - 2);

        expect(201, pages.auth.cadastrar(corpo("Usuário QA", emailNovo(), senha)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("camposInvalidos")
    @DisplayName("MG-34 / TS-005 nome ou e-mail ausente/inválido responde 400 com o campo correto")
    void campoInvalidoResponde400(String caso, String campo, Object valor) throws Exception {
        ObjectNode corpo = corpoJson("Usuário QA", emailNovo(), SENHA_VALIDA);
        if (valor == null) {
            corpo.remove(campo);
        } else {
            corpo.put(campo, valor.toString());
        }

        var resposta = expect(400, pages.auth.cadastrar(corpo.toString()));

        assertProblem(resposta, 400, "dados-inválidos", "Dados inválidos", AuthPage.CADASTRO);
        List<String> campos = camposComErro(resposta);
        assertFalse(campos.isEmpty(), "Lista erros preenchida");
        assertTrue(campos.stream().allMatch(campo::equals), () -> "Somente " + campo + " com erro: " + campos);
    }

    static Stream<Arguments> camposInvalidos() {
        return Stream.of(
                Arguments.of("nome ausente", "nome", null),
                Arguments.of("nome em branco", "nome", "   "),
                Arguments.of("nome com 1 caractere", "nome", "A"),
                Arguments.of("nome com 101 caracteres", "nome", "A".repeat(101)),
                Arguments.of("e-mail ausente", "email", null),
                Arguments.of("e-mail em branco", "email", ""),
                Arguments.of("e-mail sem @", "email", "qa.minhagrana.test"),
                Arguments.of("senha ausente", "senha", null));
    }

    @Test
    @DisplayName("MG-34 / TS-005 corpo vazio responde 400 em Problem Details")
    void corpoVazioResponde400() throws Exception {
        var resposta = expect(400, pages.auth.cadastrar("{}"));

        assertProblem(resposta, 400, "dados-inválidos", "Dados inválidos", AuthPage.CADASTRO);
        List<String> campos = camposComErro(resposta);
        assertTrue(campos.containsAll(List.of("nome", "email", "senha")), () -> "Campos com erro: " + campos);
    }

    @Test
    @DisplayName("MG-34 / TS-006 a resposta nunca contém a senha e a senha cadastrada permite login")
    void respostaNaoDevolveSenha() throws Exception {
        String email = emailNovo();

        var resposta = expect(201, pages.auth.cadastrar(corpo("Usuário QA", email, SENHA_VALIDA)));

        assertFalse(resposta.body().contains(SENHA_VALIDA), "Senha em texto no corpo");
        JsonNode usuario = resposta.json();
        assertFalse(usuario.has("senha"), "Campo senha");
        assertFalse(usuario.has("senhaHash"), "Campo senhaHash");
        // O hash no banco é conferido fora da suíte (caixa-preta); aqui garantimos que a senha foi guardada e confere.
        var login = expect(200, pages.auth.login(corpoLogin(email, SENHA_VALIDA)));
        assertFalse(login.json().path("accessToken").asText().isBlank(), "accessToken");
    }

    private static String emailNovo() {
        return "qa-" + UUID.randomUUID().toString().substring(0, 12) + "@minhagrana.test";
    }

    private static String corpo(String nome, String email, String senha) {
        return corpoJson(nome, email, senha).toString();
    }

    private static ObjectNode corpoJson(String nome, String email, String senha) {
        return ApiResponse.JSON.createObjectNode().put("nome", nome).put("email", email).put("senha", senha);
    }

    private static String corpoLogin(String email, String senha) {
        return ApiResponse.JSON.createObjectNode().put("email", email).put("senha", senha).toString();
    }

    private static List<String> camposComErro(ApiResponse resposta) throws Exception {
        List<String> campos = new ArrayList<>();
        resposta.json().path("erros").forEach(erro -> campos.add(erro.path("campo").asText()));
        return campos;
    }
}
