package com.br.minhagrana.pages;

/** Ponto de entrada dos objetos de API usados pelos testes. */
public final class ApiPages {
    public final ActuatorPage actuator;
    public final DocumentacaoPage documentacao;
    public final ApiV1Page apiV1;
    public final AuthPage auth;
    public final PerfilPage perfil;
    public final ContasPage contas;
    public final CategoriasPage categorias;
    public final LancamentosPage lancamentos;
    public final TransferenciasPage transferencias;

    public ApiPages(String baseUrl) {
        actuator = new ActuatorPage(baseUrl);
        documentacao = new DocumentacaoPage(baseUrl);
        apiV1 = new ApiV1Page(baseUrl);
        auth = new AuthPage(baseUrl);
        perfil = new PerfilPage(baseUrl);
        contas = new ContasPage(baseUrl);
        categorias = new CategoriasPage(baseUrl);
        lancamentos = new LancamentosPage(baseUrl);
        transferencias = new TransferenciasPage(baseUrl);
    }
}
