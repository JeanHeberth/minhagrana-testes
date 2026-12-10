package com.br.minhagrana;

import com.br.minhagrana.pages.ApiPages;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import static com.br.minhagrana.ApiTestSupport.expect;

/** Massa sintética de contas e movimentações, reaproveitável pelos testes de lançamentos. */
final class ContasFixture {
    static final String DATA = "2026-12-01";

    private ContasFixture() {
    }

    static Map<String, Object> corpoConta(String nome, String tipo, Object saldoInicial) {
        var corpo = new LinkedHashMap<String, Object>();
        corpo.put("nome", nome);
        corpo.put("tipo", tipo);
        corpo.put("saldoInicial", saldoInicial);
        return corpo;
    }

    static JsonNode criarConta(ApiPages pages, String token, String nome, String tipo, String saldoInicial)
            throws Exception {
        return expect(201, pages.contas.criar(token, json(corpoConta(nome, tipo, new BigDecimal(saldoInicial)))))
                .json();
    }

    static String categoria(ApiPages pages, String token, String tipo) throws Exception {
        for (JsonNode categoria : expect(200, pages.categorias.listar(token)).json()) {
            if (tipo.equals(categoria.path("tipo").asText())) {
                return categoria.path("id").asText();
            }
        }
        throw new AssertionError("Sem categoria padrão do tipo " + tipo);
    }

    static ApiResponse lancar(ApiPages pages, String token, String contaId, String tipo, String valor, boolean pago)
            throws Exception {
        return lancarNaCategoria(pages, token, contaId, categoria(pages, token, tipo), tipo, valor, pago);
    }

    static ApiResponse lancarNaCategoria(ApiPages pages, String token, String contaId, String categoriaId,
            String tipo, String valor, boolean pago) throws Exception {
        var corpo = new LinkedHashMap<String, Object>();
        corpo.put("tipo", tipo);
        corpo.put("descricao", "Lançamento QA");
        corpo.put("valor", new BigDecimal(valor));
        corpo.put("data", DATA);
        corpo.put("contaId", contaId);
        corpo.put("categoriaId", categoriaId);
        corpo.put("pago", pago);
        return pages.lancamentos.criar(token, json(corpo));
    }

    static ApiResponse transferir(ApiPages pages, String token, String origemId, String destinoId, String valor)
            throws Exception {
        return pages.lancamentos.transferir(token, json(Map.of("contaOrigemId", origemId,
                "contaDestinoId", destinoId, "valor", new BigDecimal(valor), "data", DATA)));
    }

    static BigDecimal dinheiro(JsonNode valor) {
        return new BigDecimal(valor.asText());
    }

    static String json(Map<String, ?> dados) throws Exception {
        return ContaQa.json(dados);
    }
}
