package br.com.conciliador.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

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

    private final HttpClient cliente = HttpClient.newHttpClient();

    @Test
    void historicoSobreviveAoReinicioComOMesmoResultado() throws Exception {
        ServidorWeb primeiro = new ServidorWeb(0, null, dados);
        primeiro.iniciar();
        String criada;
        try {
            HttpResponse<String> resposta = conciliar(primeiro, "tolerancia=0,05");
            assertEquals(201, resposta.statusCode(), resposta.body());
            criada = resposta.body();
        } finally {
            primeiro.parar();
        }
        String id = criada.substring(criada.indexOf("\"id\":\"") + 6, criada.indexOf("\"id\":\"") + 14);
        assertTrue(Files.isDirectory(dados.resolve(id)));

        ServidorWeb segundo = new ServidorWeb(0, null, dados);
        segundo.iniciar();
        try {
            assertTrue(get(segundo, "/api/conciliacoes").contains("\"id\":\"" + id + "\""));
            // O resultado recalculado é idêntico ao devolvido na criação.
            assertEquals(criada, get(segundo, "/api/conciliacoes/" + id));
        } finally {
            segundo.parar();
        }
    }

    @Test
    void pastaCorrompidaEIgnorada() throws Exception {
        Files.createDirectories(dados.resolve("deadbeef"));
        Files.writeString(dados.resolve("deadbeef").resolve("conciliacao.properties"), "id=deadbeef\n");

        ServidorWeb servidor = new ServidorWeb(0, null, dados);
        servidor.iniciar();
        try {
            assertEquals("{\"conciliacoes\":[]}", get(servidor, "/api/conciliacoes"));
        } finally {
            servidor.parar();
        }
    }

    @Test
    void semDiretorioDeDadosNadaEGravado() throws Exception {
        ServidorWeb servidor = new ServidorWeb(0, null);
        servidor.iniciar();
        try {
            assertEquals(201, conciliar(servidor, "").statusCode());
        } finally {
            servidor.parar();
        }
        try (var arquivos = Files.list(dados)) {
            assertFalse(arquivos.findAny().isPresent());
        }
    }

    private HttpResponse<String> conciliar(ServidorWeb servidor, String extra) throws Exception {
        String formulario = "cobrancas=" + URLEncoder.encode(COBRANCAS, StandardCharsets.UTF_8)
                + "&extrato=" + URLEncoder.encode(EXTRATO, StandardCharsets.UTF_8)
                + "&nomeCobrancas=minhas-cobrancas.csv&nomeExtrato=banco.csv&dataReferencia=2026-11-27&" + extra;
        HttpRequest requisicao = HttpRequest.newBuilder(uri(servidor, "/api/conciliacoes"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(formulario))
                .build();
        return cliente.send(requisicao, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private String get(ServidorWeb servidor, String caminho) throws Exception {
        return cliente.send(HttpRequest.newBuilder(uri(servidor, caminho)).GET().build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)).body();
    }

    private static URI uri(ServidorWeb servidor, String caminho) {
        return URI.create("http://localhost:" + servidor.porta() + caminho);
    }
}
