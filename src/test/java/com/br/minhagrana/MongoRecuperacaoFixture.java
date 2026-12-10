package com.br.minhagrana;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Envelhece o link de recuperação no banco da API de teste, para não esperar os 30 minutos da validade.
 * É a única escrita direta no banco: só os links pendentes do usuário sintético informado.
 */
final class MongoRecuperacaoFixture {
    private static final String EXPIRAR = """
            const banco = connect(process.env.MG118_MONGO_URI).getSiblingDB(process.env.MG118_MONGO_DATABASE);
            const id = process.env.MG118_USUARIO_ID;
            const resultado = banco.getCollection('tokens_recuperacao').updateMany(
                { usuarioId: ObjectId(id), usadoEm: null },
                { $set: { expiraEm: new Date(Date.now() - 60 * 1000) } });
            print(resultado.modifiedCount);
            """;

    private MongoRecuperacaoFixture() {}

    static boolean configurada() {
        return configurada("MG118_MONGO_URI") && configurada("MG118_MONGO_DATABASE");
    }

    /** Deixa o único link pendente do usuário vencido há 1 minuto, ou seja, emitido há 31. */
    static void expirarLinkPendente(String usuarioId) throws Exception {
        var comando = new ProcessBuilder("mongosh", "--nodb", "--quiet", "--norc", "--eval", EXPIRAR)
                .redirectError(ProcessBuilder.Redirect.DISCARD);
        comando.environment().put("MG118_USUARIO_ID", usuarioId);
        var processo = comando.start();
        try {
            assertTrue(processo.waitFor(30, TimeUnit.SECONDS), "Tempo limite ao alterar o MongoDB");
            assertEquals(0, processo.exitValue(), "Falha no mongosh ao alterar o banco de teste");
            String alterados = new String(processo.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
            assertEquals("1", alterados, "Links pendentes envelhecidos (confira o banco da API de teste)");
        } finally {
            processo.destroyForcibly();
        }
    }

    private static boolean configurada(String chave) {
        String valor = System.getenv(chave);
        return valor != null && !valor.isBlank();
    }
}
