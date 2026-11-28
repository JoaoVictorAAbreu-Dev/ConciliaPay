package br.com.conciliador.web;

import br.com.conciliador.web.conta.Usuario;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;

import static br.com.conciliador.web.ClienteTeste.form;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServidorWebTest {

    static final String COBRANCAS = """
            id;valor;meio;data_vencimento;identificador
            C01;150,00;PIX;20/11/2026;txid-a1b2c3
            C02;200,00;BOLETO;20/11/2026;34191.79001 01043.510047 91020.150008 5 16360000020000
            C03;1.250,90;PIX;25/11/2026;txid-d4e5f6
            C05;320,00;PIX;30/11/2026;txid-g7h8i9
            """;

    static final String EXTRATO = """
            id;valor;meio;data_pagamento;identificador
            T01;150,00;PIX;19/11/2026;txid-a1b2c3
            T02;190,00;BOLETO;20/11/2026;34191.79001 01043.510047 91020.150008 5 16360000020000
            T03;1.250,90;PIX;27/11/2026;txid-d4e5f6
            T05;75,00;PIX;26/11/2026;txid-desconhecido
            """;

    @TempDir
    Path estatico;

    private ServidorWeb servidor;
    private ClienteTeste cliente;

    @BeforeEach
    void iniciar() throws Exception {
        Files.writeString(estatico.resolve("index.html"), "<html>app</html>");
        servidor = new ServidorWeb(0, estatico);
        servidor.iniciar();
        cliente = ClienteTeste.logado(servidor, "operadora@empresa.com", Usuario.Papel.OPERADOR);
    }

    @AfterEach
    void parar() {
        servidor.parar();
    }

    @Test
    void validaArquivoEContaRegistros() throws Exception {
        HttpResponse<String> resposta = cliente.postTexto("/api/arquivos/validar?tipo=cobrancas&nome=cobrancas.csv", COBRANCAS);

        assertEquals(200, resposta.statusCode());
        assertEquals("{\"arquivo\":\"cobrancas.csv\",\"registros\":4}", resposta.body());
    }

    @Test
    void erroDeArquivoInformaLinhaEDetalhe() throws Exception {
        String invalido = "id;valor;meio;data_pagamento;identificador\nT01;10,00;PIX;19/11/2026;x\nT02;abc;PIX;19/11/2026;y\n";

        HttpResponse<String> resposta = cliente.postTexto("/api/arquivos/validar?tipo=extrato&nome=extrato.csv", invalido);

        assertEquals(422, resposta.statusCode());
        assertTrue(resposta.body().contains("\"arquivo\":\"extrato.csv\""), resposta.body());
        assertTrue(resposta.body().contains("\"linha\":3"), resposta.body());
        assertTrue(resposta.body().contains("\"detalhe\":\"valor inválido 'abc'"), resposta.body());
    }

    @Test
    void conciliaGuardaNoHistoricoComAutorEExportaCsv() throws Exception {
        HttpResponse<String> criada = cliente.post("/api/conciliacoes", form(
                "cobrancas", COBRANCAS, "extrato", EXTRATO, "nomeCobrancas", "cobrancas.csv",
                "nomeExtrato", "extrato.csv", "dataReferencia", "2026-11-27"));

        assertEquals(201, criada.statusCode(), criada.body());
        String corpo = criada.body();
        assertTrue(corpo.contains("\"criadaPor\":\"Usuária operadora\""), corpo);
        assertTrue(corpo.contains("\"tolerancia\":\"0.00\""), corpo);
        assertTrue(corpo.contains("\"conciliadas\":{\"quantidade\":2,\"total\":\"1400.90\",\"emAtraso\":1}"), corpo);
        assertTrue(corpo.contains("\"divergentes\":{\"quantidade\":1,\"total\":\"-10.00\"}"), corpo);
        assertTrue(corpo.contains("\"orfas\":{\"quantidade\":1,\"total\":\"75.00\"}"), corpo);
        assertTrue(corpo.contains("\"pendentes\":{\"quantidade\":1,\"total\":\"320.00\",\"vencidas\":0}"), corpo);

        String id = ClienteTeste.campo(corpo, "id");
        assertTrue(cliente.get("/api/conciliacoes").body().contains("\"id\":\"" + id + "\""));

        HttpResponse<String> csv = cliente.get("/api/conciliacoes/" + id + "/csv");
        assertEquals(200, csv.statusCode());
        assertTrue(csv.body().startsWith("status;id_cobranca;id_transacao"), csv.body());
        assertTrue(csv.headers().firstValue("Content-Disposition").orElse("").contains("attachment"));
    }

    @Test
    void toleranciaInformadaConciliaDiferencaPequena() throws Exception {
        HttpResponse<String> criada = cliente.post("/api/conciliacoes", form(
                "cobrancas", COBRANCAS, "extrato", EXTRATO.replace("T02;190,00", "T02;199,95"),
                "tolerancia", "0,05", "dataReferencia", "2026-11-27"));

        assertEquals(201, criada.statusCode(), criada.body());
        assertTrue(criada.body().contains("\"tolerancia\":\"0.05\""), criada.body());
        assertTrue(criada.body().contains("\"divergentes\":{\"quantidade\":0"), criada.body());
    }

    @Test
    void toleranciaInvalidaResponde400() throws Exception {
        HttpResponse<String> resposta = cliente.post("/api/conciliacoes", form(
                "cobrancas", COBRANCAS, "extrato", EXTRATO, "tolerancia", "-1"));

        assertEquals(400, resposta.statusCode());
    }

    @Test
    void arquivosDeQuaseDezMegasCabemMesmoComCodificacaoDoFormulario() throws Exception {
        // Barras viram %2F (3 bytes) no formulário: dois CSVs de ~8 MB passam de 30 MB codificados.
        String codigo = "/".repeat(200);
        StringBuilder cobrancas = new StringBuilder("id;valor;meio;data_vencimento;identificador\n");
        StringBuilder extrato = new StringBuilder("id;valor;meio;data_pagamento;identificador\n");
        for (int i = 0; cobrancas.length() < 8_000_000; i++) {
            cobrancas.append("C").append(i).append(";1.00;BOLETO;2026-11-20;X").append(i).append(codigo).append('\n');
            extrato.append("T").append(i).append(";1.00;BOLETO;2026-11-20;X").append(i).append(codigo).append('\n');
        }

        HttpResponse<String> resposta = cliente.post("/api/conciliacoes",
                form("cobrancas", cobrancas.toString(), "extrato", extrato.toString()));

        assertEquals(201, resposta.statusCode(), resposta.body().substring(0, Math.min(200, resposta.body().length())));
    }

    @Test
    void arquivoDeAssetInexistenteResponde404EIndexNaoFicaEmCache() throws Exception {
        HttpResponse<String> asset = cliente.get("/assets/index-versao-antiga.js");
        HttpResponse<String> index = cliente.get("/historico");

        assertEquals(404, asset.statusCode(), "um JS que sumiu não pode voltar como HTML");
        assertEquals("no-cache", index.headers().firstValue("Cache-Control").orElse(""));
    }

    @Test
    void saudeRespondeOkSemLogin() throws Exception {
        HttpResponse<String> resposta = new ClienteTeste(servidor).get("/api/saude");

        assertEquals(200, resposta.statusCode());
        assertEquals("{\"status\":\"ok\"}", resposta.body());
    }

    @Test
    void respostasLevamCabecalhosDeSeguranca() throws Exception {
        for (HttpResponse<String> resposta : java.util.List.of(cliente.get("/api/conciliacoes"), cliente.get("/historico"))) {
            var cabecalhos = resposta.headers();
            assertEquals(ServidorWeb.POLITICA_DE_CONTEUDO, cabecalhos.firstValue("Content-Security-Policy").orElse(""));
            assertEquals("nosniff", cabecalhos.firstValue("X-Content-Type-Options").orElse(""));
            assertEquals("DENY", cabecalhos.firstValue("X-Frame-Options").orElse(""));
            assertEquals("no-referrer", cabecalhos.firstValue("Referrer-Policy").orElse(""));
        }
        assertEquals("no-store", cliente.get("/api/conciliacoes").headers().firstValue("Cache-Control").orElse(""));
    }

    @Test
    void conciliacaoInexistenteResponde404() throws Exception {
        assertEquals(404, cliente.get("/api/conciliacoes/naoexiste").statusCode());
    }

    @Test
    void rotasDaSpaCaemNoIndexSemLogin() throws Exception {
        HttpResponse<String> resposta = new ClienteTeste(servidor).get("/historico");

        assertEquals(200, resposta.statusCode());
        assertEquals("<html>app</html>", resposta.body());
    }

    @Test
    void naoServeArquivosForaDaPastaEstatica() throws Exception {
        Files.writeString(estatico.getParent().resolve("segredo.txt"), "segredo");

        HttpResponse<String> resposta = cliente.get("/..%2Fsegredo.txt");

        assertEquals("<html>app</html>", resposta.body());
    }
}
