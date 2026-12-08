package com.br.minhagrana;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class MongoPerfilFixture {
    private static final String CONSULTA = """
            const banco = connect(process.env.MG46_MONGO_URI).getSiblingDB(process.env.MG46_MONGO_DATABASE);
            const id = process.env.MG46_USUARIO_ID;
            const email = process.env.MG46_USUARIO_EMAIL;
            const hashEmail = require('node:crypto').createHash('sha256').update(email).digest('hex');
            const consulta = {
                $or: [
                    { _id: { $in: [ObjectId(id), id, hashEmail] } },
                    { usuarioId: { $in: [ObjectId(id), id] } },
                    { email }
                ]
            };
            const encontradas = banco.getCollectionInfos({ type: 'collection' })
                .map(({ name }) => name)
                .filter(nome => !nome.startsWith('system.'))
                .filter(nome => banco.getCollection(nome).findOne(consulta, { _id: 1 }) !== null);
            print(JSON.stringify(encontradas.sort()));
            """;

    private MongoPerfilFixture() {}

    static boolean configurada() {
        return configurada("MG46_MONGO_URI") && configurada("MG46_MONGO_DATABASE");
    }

    static List<String> colecoesComDados(String id, String email) throws Exception {
        var comando = new ProcessBuilder("mongosh", "--nodb", "--quiet", "--norc", "--eval", CONSULTA)
                .redirectError(ProcessBuilder.Redirect.DISCARD);
        comando.environment().put("MG46_USUARIO_ID", id);
        comando.environment().put("MG46_USUARIO_EMAIL", email);
        var processo = comando.start();
        try {
            assertTrue(processo.waitFor(30, TimeUnit.SECONDS), "Tempo limite ao consultar o MongoDB");
            assertEquals(0, processo.exitValue(), "Falha no mongosh ao consultar o banco de teste");
            String resultado = new String(processo.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            return Arrays.asList(ApiResponse.JSON.readValue(resultado, String[].class));
        } finally {
            processo.destroyForcibly();
        }
    }

    private static boolean configurada(String chave) {
        String valor = System.getenv(chave);
        return valor != null && !valor.isBlank();
    }
}
