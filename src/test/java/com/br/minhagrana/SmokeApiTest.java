package com.br.minhagrana;

import com.br.minhagrana.pages.ApiV1Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** QA-BE-01 (MG-28): smoke test da API, valida o BE-01 (MG-27) da HU-01. */
@Tag("smoke")
@EnabledIfEnvironmentVariable(named = "API_BASE_URL", matches = "(?s).*\\S.*")
class SmokeApiTest extends ApiTestSupport {

    @Test
    @DisplayName("MG-28 / TS-001 GET /actuator/health responde 200 com status UP")
    void healthResponde200ComStatusUp() throws Exception {
        var resposta = expect(200, pages.actuator.health());
        assertEquals("UP", resposta.json().path("status").asText(), "Campo JSON status");
    }

    @Test
    @DisplayName("MG-28 / TS-002 Swagger UI carrega")
    void swaggerUiCarrega() throws Exception {
        var resposta = expect(200, pages.documentacao.swaggerUi());
        assertTrue(resposta.header("Content-Type").startsWith("text/html"), "Content-Type text/html");
        assertTrue(resposta.body().toLowerCase().contains("swagger-ui"), "Página do Swagger UI");
    }

    @Test
    @DisplayName("MG-28 / TS-002 /v3/api-docs bate com o cabeçalho e as rotas de minhagrana-openapi.yaml")
    void apiDocsBateComOContrato() throws Exception {
        Path caminho = localizarContrato();
        assumeTrue(caminho != null, "Contrato minhagrana-openapi.yaml não encontrado; defina API_CONTRACT_PATH");
        JsonNode contrato = new ObjectMapper(new YAMLFactory()).readTree(caminho.toFile());

        JsonNode gerado = expect(200, pages.documentacao.apiDocs()).json();
        assertEquals(contrato.path("openapi").asText(), gerado.path("openapi").asText(), "openapi");
        assertEquals(contrato.path("info").path("title").asText(), gerado.path("info").path("title").asText(),
                "info.title");
        assertEquals(contrato.path("info").path("version").asText(), gerado.path("info").path("version").asText(),
                "info.version");

        // Design first: toda rota publicada pela API precisa existir no contrato.
        List<String> foraDoContrato = new ArrayList<>();
        gerado.path("paths").fieldNames().forEachRemaining(rota -> {
            String semPrefixo = rota.startsWith(ApiV1Page.PREFIXO) ? rota.substring(ApiV1Page.PREFIXO.length()) : rota;
            if (!contrato.path("paths").has(semPrefixo)) {
                foraDoContrato.add(rota);
            }
        });
        assertTrue(foraDoContrato.isEmpty(), () -> "Rotas fora do contrato: " + foraDoContrato);
    }

    /**
     * API_CONTRACT_PATH, se definida; senão o minhagrana-api ao lado deste repositório ou no layout do Mac
     * (~/Development/projetosDeTestes/minhagrana-testes e ~/Development/api/minhagrana-api).
     */
    private static Path localizarContrato() {
        String definido = System.getenv("API_CONTRACT_PATH");
        if (definido != null && !definido.isBlank()) {
            return Path.of(definido);
        }
        return Stream.of("../minhagrana-api/minhagrana-openapi.yaml", "../../api/minhagrana-api/minhagrana-openapi.yaml")
                .map(Path::of)
                .filter(Files::isRegularFile)
                .findFirst()
                .orElse(null);
    }

    @Test
    @Disabled("BLOQUEADO: ainda não há endpoint de negócio com corpo (POST /contas chega na HU de contas)")
    @DisplayName("MG-28 / TS-003 payload inválido responde 400 em Problem Details com a lista de erros")
    void payloadInvalidoResponde400ProblemDetails() throws Exception {
        var resposta = expect(400, pages.apiV1.postJson("/contas", "{\"nome\":\"\",\"saldoInicial\":-1}"));
        assertProblem(resposta, 400, "dados-inválidos", "Dados inválidos", ApiV1Page.PREFIXO + "/contas");
        assertTrue(resposta.json().path("erros").isArray(), "Lista erros");
    }

    @Test
    @DisplayName("MG-28 / TS-004 rota inexistente responde 404 em Problem Details")
    void rotaInexistenteResponde404ProblemDetails() throws Exception {
        var resposta = expect(404, pages.apiV1.get("/rota-que-nao-existe"));
        assertProblem(resposta, 404, "não-encontrado", "Não encontrado", ApiV1Page.PREFIXO + "/rota-que-nao-existe");
    }

    @Test
    @Disabled("BLOQUEADO: autenticação JWT chega na HU-02")
    @DisplayName("MG-28 / TS-005 endpoint protegido sem token responde 401")
    void endpointProtegidoSemTokenResponde401() throws Exception {
        var resposta = expect(401, pages.apiV1.get("/usuarios/me"));
        assertProblem(resposta, 401, "não-autenticado", "Não autenticado", ApiV1Page.PREFIXO + "/usuarios/me");
    }
}
