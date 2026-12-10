package com.br.minhagrana;

import com.br.minhagrana.pages.ApiPages;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import static com.br.minhagrana.ApiTestSupport.expect;

/** Massa sintética de lançamentos, reaproveitável pelos testes de listagem, edição e exclusão. */
final class LancamentosFixture {
    private LancamentosFixture() {
    }

    static Map<String, Object> corpoLancamento(String tipo, String valor, String data, String contaId,
            String categoriaId) {
        var corpo = new LinkedHashMap<String, Object>();
        corpo.put("tipo", tipo);
        corpo.put("descricao", "Lançamento QA");
        corpo.put("valor", new BigDecimal(valor));
        corpo.put("data", data);
        corpo.put("contaId", contaId);
        corpo.put("categoriaId", categoriaId);
        return corpo;
    }

    /** Cria o lançamento com descrição e situação próprias e devolve o recurso criado. */
    static JsonNode criarLancamento(ApiPages pages, String token, Map<String, Object> corpo, String descricao,
            boolean pago) throws Exception {
        corpo.put("descricao", descricao);
        corpo.put("pago", pago);
        return expect(201, pages.lancamentos.criar(token, ContaQa.json(corpo))).json();
    }

    /** Total de lançamentos do usuário em qualquer data aceita pela RN14. */
    static long totalLancamentos(ApiPages pages, String token) throws Exception {
        var pagina = expect(200, pages.lancamentos.listar(token, "2000-01-01", "2100-12-31")).json();
        return pagina.path("totalElements").asLong(-1);
    }
}
