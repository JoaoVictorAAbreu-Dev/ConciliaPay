package br.com.conciliador.web;

import br.com.conciliador.web.conta.Usuario;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;

import static br.com.conciliador.web.ClienteTeste.form;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HistoricoPersistenteTest {

    private static final String COBRANCAS = """
            id;valor;meio;data_vencimento;identificador
            C01;150,00;PIX;20/11/2026;txid-a1b2c3
            C02;200,00;PIX;20/11/2026;txid-x
            """;

    private static final String EXTRATO = """
            id;valor;meio;data_pagamento;identificador
            T01;150,00;PIX;19/11/2026;txid-a1b2c3
            T02;190,00;PIX;20/11/2026;txid-x
            """;

    @TempDir
    Path dados;

    private ServidorWeb novoServidor() throws Exception {
        ServidorWeb servidor = new ServidorWeb(new ServidorWeb.Opcoes(0, null, dados, true, false));
        servidor.iniciar();
        return servidor;
    }

    @Test
    void historicoSobreviveAoReinicioComOMesmoResultado() throws Exception {
        ServidorWeb primeiro = novoServidor();
        String criada;
        try {
            HttpResponse<String> resposta = ClienteTeste.logado(primeiro, "ana@empresa.com", Usuario.Papel.ADMIN)
                    .post("/api/conciliacoes", form("cobrancas", COBRANCAS, "extrato", EXTRATO,
                            "nomeCobrancas", "minhas-cobrancas.csv", "nomeExtrato", "banco.csv",
                            "dataReferencia", "2026-11-27", "tolerancia", "0,05"));
            assertEquals(201, resposta.statusCode(), resposta.body());
            criada = resposta.body();
        } finally {
            primeiro.parar();
        }
        String id = ClienteTeste.campo(criada, "id");
        assertTrue(Files.isDirectory(dados.resolve("conciliacoes").resolve(id)));

        ServidorWeb segundo = novoServidor();
        try {
            ClienteTeste cliente = ClienteTeste.logado(segundo, "ana@empresa.com", Usuario.Papel.ADMIN);
            assertTrue(cliente.get("/api/conciliacoes").body().contains("\"id\":\"" + id + "\""));
            // O resultado recalculado (com tolerância e autor) é idêntico ao devolvido na criação.
            assertEquals(criada, cliente.get("/api/conciliacoes/" + id).body());
        } finally {
            segundo.parar();
        }
    }

    @Test
    void listaDoHistoricoUsaOsMetadadosSemReprocessarOsCsvs() throws Exception {
        ServidorWeb primeiro = novoServidor();
        String id;
        try {
            String criada = ClienteTeste.logado(primeiro, "ana@empresa.com", Usuario.Papel.ADMIN)
                    .post("/api/conciliacoes", form("cobrancas", COBRANCAS, "extrato", EXTRATO)).body();
            id = ClienteTeste.campo(criada, "id");
        } finally {
            primeiro.parar();
        }
        Path pasta = dados.resolve("conciliacoes").resolve(id);
        assertTrue(Files.readString(pasta.resolve("conciliacao.properties")).contains("contagem.divergentes=1"));
        // Se a lista dependesse dos CSVs, este arquivo inválido tiraria a conciliação do histórico.
        Files.writeString(pasta.resolve("cobrancas.csv"), "arquivo estragado");

        ServidorWeb segundo = novoServidor();
        try {
            String lista = ClienteTeste.logado(segundo, "ana@empresa.com", Usuario.Papel.ADMIN).get("/api/conciliacoes").body();
            assertTrue(lista.contains("\"contagens\":{\"conciliadas\":1,\"divergentes\":1,\"orfas\":0,\"pendentes\":0}"), lista);
        } finally {
            segundo.parar();
        }
    }

    @Test
    void pastaCorrompidaEIgnorada() throws Exception {
        Path corrompida = Files.createDirectories(dados.resolve("conciliacoes").resolve("deadbeef"));
        Files.writeString(corrompida.resolve("conciliacao.properties"), "id=deadbeef\n");

        ServidorWeb servidor = novoServidor();
        try {
            ClienteTeste cliente = ClienteTeste.logado(servidor, "ana@empresa.com", Usuario.Papel.ADMIN);
            assertEquals("{\"conciliacoes\":[]}", cliente.get("/api/conciliacoes").body());
        } finally {
            servidor.parar();
        }
    }

    @Test
    void migraConciliacoesDoLayoutAntigo() throws Exception {
        Path antiga = Files.createDirectories(dados.resolve("abcd1234"));
        Files.writeString(antiga.resolve("cobrancas.csv"), COBRANCAS);
        Files.writeString(antiga.resolve("extrato.csv"), EXTRATO);
        Files.writeString(antiga.resolve("conciliacao.properties"), """
                id=abcd1234
                criadaEm=2026-11-28T18:07:15
                dataReferencia=2026-11-28
                tolerancia=0
                arquivoCobrancas=cobrancas.csv
                arquivoExtrato=extrato.csv
                """);

        ServidorWeb servidor = novoServidor();
        try {
            ClienteTeste cliente = ClienteTeste.logado(servidor, "ana@empresa.com", Usuario.Papel.ADMIN);
            String conciliacao = cliente.get("/api/conciliacoes/abcd1234").body();
            assertTrue(conciliacao.contains("\"criadaPor\":null"), conciliacao);
        } finally {
            servidor.parar();
        }
        assertFalse(Files.exists(antiga));
        assertTrue(Files.isDirectory(dados.resolve("conciliacoes").resolve("abcd1234")));
    }

    @Test
    void emMemoriaNadaEGravado() throws Exception {
        ServidorWeb servidor = new ServidorWeb(0, null);
        servidor.iniciar();
        try {
            ClienteTeste cliente = ClienteTeste.logado(servidor, "ana@empresa.com", Usuario.Papel.ADMIN);
            assertEquals(201, cliente.post("/api/conciliacoes", form("cobrancas", COBRANCAS, "extrato", EXTRATO)).statusCode());
        } finally {
            servidor.parar();
        }
        try (var arquivos = Files.list(dados)) {
            assertFalse(arquivos.findAny().isPresent());
        }
    }
}
