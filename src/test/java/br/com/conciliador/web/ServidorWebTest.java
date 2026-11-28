package br.com.conciliador.web;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServidorWebTest {

    private static final String COBRANCAS = """
            id;valor;meio;data_vencimento;identificador
            C01;150,00;PIX;20/11/2026;txid-a1b2c3
            C02;200,00;BOLETO;20/11/2026;34191.79001 01043.510047 91020.150008 5 16360000020000
            C03;1.250,90;PIX;25/11/2026;txid-d4e5f6
            C05;320,00;PIX;30/11/2026;txid-g7h8i9
            """;

    private static final String EXTRATO = """
            id;valor;meio;data_pagamento;identificador
            T01;150,00;PIX;19/11/2026;txid-a1b2c3
            T02;190,00;BOLETO;20/11/2026;34191.79001 01043.510047 91020.150008 5 16360000020000
            T03;1.250,90;PIX;27/11/2026;txid-d4e5f6
            T05;75,00;PIX;26/11/2026;txid-desconhecido
            """;

    @TempDir
    Path estatico;

    private ServidorWeb servidor;
    private final HttpClient cliente = HttpClient.newHttpClient();

    @BeforeEach
    void iniciar() throws IOException {
        Files.writeString(estatico.resolve("index.html"), "<html>app</html>");
        servidor = new ServidorWeb(0, estatico);
        servidor.iniciar();
    }

    @AfterEach
    void parar() {
        servidor.parar();
    }

    @Test
    void validaArquivoEContaRegistros() throws Exception {
        HttpResponse<String> resposta = post("/api/arquivos/validar?tipo=cobrancas&nome=cobrancas.csv",
                "text/csv", COBRANCAS);

        assertEquals(200, resposta.statusCode());
        assertEquals("{\"arquivo\":\"cobrancas.csv\",\"registros\":4}", normalizar(resposta.body()));
    }

    @Test
    void erroDeArquivoInformaLinhaEDetalhe() throws Exception {
        String invalido = "id;valor;meio;data_pagamento;identificador\nT01;10,00;PIX;19/11/2026;x\nT02;abc;PIX;19/11/2026;y\n";

        HttpResponse<String> resposta = post("/api/arquivos/validar?tipo=extrato&nome=extrato.csv", "text/csv", invalido);

        assertEquals(422, resposta.statusCode());
        assertTrue(resposta.body().contains("\"arquivo\":\"extrato.csv\""), resposta.body());
        assertTrue(resposta.body().contains("\"linha\":3"), resposta.body());
        assertTrue(resposta.body().contains("\"detalhe\":\"valor inválido 'abc'"), resposta.body());
    }

    @Test
    void conciliaGuardaNoHistoricoEExportaCsv() throws Exception {
        String formulario = "cobrancas=" + codificar(COBRANCAS) + "&extrato=" + codificar(EXTRATO)
                + "&nomeCobrancas=cobrancas.csv&nomeExtrato=extrato.csv&dataReferencia=2026-11-27";

        HttpResponse<String> criada = post("/api/conciliacoes", "application/x-www-form-urlencoded", formulario);

        assertEquals(201, criada.statusCode(), criada.body());
        String corpo = criada.body();
        assertTrue(corpo.contains("\"conciliadas\":{\"quantidade\":2,\"total\":\"1400.90\",\"emAtraso\":1}"), corpo);
        assertTrue(corpo.contains("\"divergentes\":{\"quantidade\":1,\"total\":\"-10.00\"}"), corpo);
        assertTrue(corpo.contains("\"orfas\":{\"quantidade\":1,\"total\":\"75.00\"}"), corpo);
        assertTrue(corpo.contains("\"pendentes\":{\"quantidade\":1,\"total\":\"320.00\",\"vencidas\":0}"), corpo);

        String id = corpo.substring(corpo.indexOf("\"id\":\"") + 6, corpo.indexOf("\"id\":\"") + 14);
        HttpResponse<String> historico = get("/api/conciliacoes");
        assertTrue(historico.body().contains("\"id\":\"" + id + "\""), historico.body());

        HttpResponse<String> csv = get("/api/conciliacoes/" + id + "/csv");
        assertEquals(200, csv.statusCode());
        assertTrue(csv.body().startsWith("status;id_cobranca;id_transacao"), csv.body());
        assertTrue(csv.headers().firstValue("Content-Disposition").orElse("").contains("attachment"));
    }

    @Test
    void saudeRespondeOk() throws Exception {
        HttpResponse<String> resposta = get("/api/saude");

        assertEquals(200, resposta.statusCode());
        assertEquals("{\"status\":\"ok\"}", resposta.body());
    }

    @Test
    void conciliacaoInexistenteResponde404() throws Exception {
        assertEquals(404, get("/api/conciliacoes/naoexiste").statusCode());
    }

    @Test
    void rotasDaSpaCaemNoIndex() throws Exception {
        HttpResponse<String> resposta = get("/historico");

        assertEquals(200, resposta.statusCode());
        assertEquals("<html>app</html>", resposta.body());
    }

    @Test
    void naoServeArquivosForaDaPastaEstatica() throws Exception {
        Files.writeString(estatico.getParent().resolve("segredo.txt"), "segredo");

        HttpResponse<String> resposta = get("/..%2Fsegredo.txt");

        assertEquals("<html>app</html>", resposta.body());
    }

    private HttpResponse<String> get(String caminho) throws Exception {
        return cliente.send(HttpRequest.newBuilder(uri(caminho)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String caminho, String tipo, String corpo) throws Exception {
        HttpRequest requisicao = HttpRequest.newBuilder(uri(caminho))
                .header("Content-Type", tipo)
                .POST(HttpRequest.BodyPublishers.ofString(corpo, StandardCharsets.UTF_8))
                .build();
        return cliente.send(requisicao, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private URI uri(String caminho) {
        return URI.create("http://localhost:" + servidor.porta() + caminho);
    }

    private static String codificar(String texto) {
        return URLEncoder.encode(texto, StandardCharsets.UTF_8);
    }

    private static String normalizar(String json) {
        return json.replace(" ", "");
    }
}
