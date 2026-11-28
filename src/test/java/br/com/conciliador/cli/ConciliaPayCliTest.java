package br.com.conciliador.cli;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConciliaPayCliTest {

    /** "Hoje" fixo: 27/11/2026. */
    private static final Clock HOJE = Clock.fixed(Instant.parse("2026-11-27T12:00:00Z"), ZoneOffset.UTC);

    @TempDir
    Path pasta;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    private int executar(String... args) {
        return new ConciliaPayCli(HOJE).executar(args,
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));
    }

    private String saida() {
        return out.toString(StandardCharsets.UTF_8);
    }

    private String erro() {
        return err.toString(StandardCharsets.UTF_8);
    }

    private Path arquivo(String nome, String conteudo) throws IOException {
        Path caminho = pasta.resolve(nome);
        Files.writeString(caminho, conteudo, StandardCharsets.UTF_8);
        return caminho;
    }

    private Path cobrancasValidas() throws IOException {
        return arquivo("cobrancas.csv", """
                id;valor;meio;data_vencimento;identificador
                C1;150.00;PIX;2026-11-20;txid-123
                C2;200.00;BOLETO;2026-11-20;34191.00001
                """);
    }

    private Path extratoValido() throws IOException {
        return arquivo("extrato.csv", """
                id;valor;meio;data_pagamento;identificador
                T1;150.00;PIX;2026-11-22;txid-123
                T2;190.00;BOLETO;2026-11-20;34191.00001
                """);
    }

    @Test
    void deveConciliarArquivosEImprimirResumo() throws IOException {
        int codigo = executar(cobrancasValidas().toString(), extratoValido().toString());

        assertEquals(ConciliaPayCli.SUCESSO, codigo, erro());
        assertTrue(saida().contains("Conciliadas:    1"), saida());
        assertTrue(saida().contains("Divergentes:    1"), saida());
        assertEquals("", erro());
    }

    @Test
    void deveGravarCsvDeSaidaQuandoSolicitado() throws IOException {
        Path destino = pasta.resolve("resultado.csv");

        int codigo = executar(cobrancasValidas().toString(), extratoValido().toString(), "--saida", destino.toString());

        assertEquals(ConciliaPayCli.SUCESSO, codigo, erro());
        List<String> linhas = Files.readAllLines(destino, StandardCharsets.UTF_8);
        assertEquals(3, linhas.size());
        assertTrue(linhas.get(1).startsWith("CONCILIADA;C1;T1"), linhas.get(1));
        assertTrue(linhas.get(2).startsWith("DIVERGENTE;C2;T2"), linhas.get(2));
        assertTrue(saida().contains("gravado em " + destino), saida());
    }

    @Test
    void toleranciaDeveConciliarDiferencaDeCentavos() throws IOException {
        Path extratoComCentavos = arquivo("extrato.csv", """
                id;valor;meio;data_pagamento;identificador
                T1;149,98;PIX;2026-11-20;txid-123
                """);

        assertEquals(ConciliaPayCli.SUCESSO, executar(cobrancasValidas().toString(), extratoComCentavos.toString(),
                "--tolerancia", "0,05"), erro());
        assertTrue(saida().contains("Conciliadas:    1"), saida());
        assertTrue(saida().contains("1 dentro da tolerância"), saida());
    }

    @Test
    void deveRecusarToleranciaInvalida() {
        assertEquals(ConciliaPayCli.ERRO_USO, executar("a.csv", "b.csv", "--tolerancia", "-1"));
        assertEquals(ConciliaPayCli.ERRO_USO, executar("a.csv", "b.csv", "--tolerancia", "abc"));
        assertEquals(ConciliaPayCli.ERRO_USO, executar("a.csv", "b.csv", "--tolerancia", "0.001"));
        assertEquals(ConciliaPayCli.ERRO_USO, executar("a.csv", "b.csv", "--tolerancia"));
        assertTrue(erro().contains("tolerância inválida"), erro());
    }

    @Test
    void usaHojeComoDataDeReferenciaPadrao() throws IOException {
        executar(cobrancasValidas().toString(), arquivo("vazio.csv", "id;valor;meio;data_pagamento;identificador\n").toString());

        assertTrue(saida().contains("Data de referência: 2026-11-27"), saida());
        assertTrue(saida().contains("vencida há 7 dias"), saida());
    }

    @Test
    void dataDeReferenciaInformadaMudaASituacaoDasPendencias() throws IOException {
        Path vazio = arquivo("vazio.csv", "id;valor;meio;data_pagamento;identificador\n");

        assertEquals(ConciliaPayCli.SUCESSO,
                executar(cobrancasValidas().toString(), vazio.toString(), "--data-referencia", "15/11/2026"), erro());
        assertTrue(saida().contains("Data de referência: 2026-11-15"), saida());
        assertTrue(saida().contains("vence em 5 dias"), saida());
        assertFalse(saida().contains("Inadimplência por faixa"), saida());
    }

    @Test
    void deveRecusarDataDeReferenciaInvalida() {
        assertEquals(ConciliaPayCli.ERRO_USO, executar("a.csv", "b.csv", "--data-referencia", "31/02/2026"));
        assertTrue(erro().contains("data de referência inválida"), erro());
    }

    @Test
    void deveMostrarAjuda() {
        assertEquals(ConciliaPayCli.SUCESSO, executar("--ajuda"));
        assertTrue(saida().startsWith("Uso:"), saida());
    }

    @Test
    void deveRetornarErroDeUsoComArgumentosInvalidos() {
        assertEquals(ConciliaPayCli.ERRO_USO, executar());
        assertEquals(ConciliaPayCli.ERRO_USO, executar("so-um.csv"));
        assertEquals(ConciliaPayCli.ERRO_USO, executar("a.csv", "b.csv", "--saida"));
        assertEquals(ConciliaPayCli.ERRO_USO, executar("a.csv", "b.csv", "--xyz"));
        assertTrue(erro().contains("Uso:"), erro());
    }

    @Test
    void naoDeveSobrescreverArquivoDeEntrada() throws IOException {
        Path cobrancas = cobrancasValidas();
        Path extrato = extratoValido();
        String conteudoOriginal = Files.readString(extrato, StandardCharsets.UTF_8);

        assertEquals(ConciliaPayCli.ERRO_USO, executar(cobrancas.toString(), extrato.toString(), "-o", extrato.toString()));
        assertEquals(ConciliaPayCli.ERRO_USO, executar(cobrancas.toString(), extrato.toString(),
                "-o", pasta.resolve("sub").resolve("..").resolve("cobrancas.csv").toString()));

        assertEquals(conteudoOriginal, Files.readString(extrato, StandardCharsets.UTF_8));
        assertTrue(erro().contains("não pode ser um dos arquivos de entrada"), erro());
    }

    @Test
    void naoDeveSobrescreverEntradaPorLinkSimbolico() throws IOException {
        Path extrato = extratoValido();
        Path link;
        try {
            link = Files.createSymbolicLink(pasta.resolve("link.csv"), extrato);
        } catch (UnsupportedOperationException | IOException e) {
            org.junit.jupiter.api.Assumptions.abort("sistema sem suporte a links simbólicos");
            return;
        }

        assertEquals(ConciliaPayCli.ERRO_USO, executar(cobrancasValidas().toString(), extrato.toString(), "-o", link.toString()));
    }

    @Test
    void deveRecusarSaidaInformadaDuasVezes() {
        assertEquals(ConciliaPayCli.ERRO_USO, executar("a.csv", "b.csv", "-o", "x.csv", "--saida", "y.csv"));
        assertTrue(erro().contains("mais de uma vez"), erro());
    }

    @Test
    void deveInformarArquivoInexistente() throws IOException {
        Path inexistente = pasta.resolve("nao-existe.csv");

        int codigo = executar(cobrancasValidas().toString(), inexistente.toString());

        assertEquals(ConciliaPayCli.ERRO_ARQUIVO, codigo);
        assertTrue(erro().contains("arquivo não encontrado"), erro());
        assertTrue(erro().contains("nao-existe.csv"), erro());
    }

    @Test
    void deveDiferenciarErroDeGravacaoDeArquivoDeEntradaInexistente() throws IOException {
        Path destino = pasta.resolve("pasta-inexistente").resolve("resultado.csv");

        int codigo = executar(cobrancasValidas().toString(), extratoValido().toString(), "--saida", destino.toString());

        assertEquals(ConciliaPayCli.ERRO_ARQUIVO, codigo);
        assertTrue(erro().contains("não foi possível gravar o resultado"), erro());
        assertFalse(erro().contains("arquivo não encontrado"), erro());
    }

    @Test
    void deveInformarLinhaComErroSemGravarSaida() throws IOException {
        Path extratoRuim = arquivo("extrato.csv", """
                id;valor;meio;data_pagamento;identificador
                T1;150.00;PIX;2026-11-22;txid-123
                T2;abc;BOLETO;2026-11-20;34191.00001
                """);
        Path destino = pasta.resolve("resultado.csv");

        int codigo = executar(cobrancasValidas().toString(), extratoRuim.toString(), "-o", destino.toString());

        assertEquals(ConciliaPayCli.ERRO_ARQUIVO, codigo);
        assertTrue(erro().contains("linha 3"), erro());
        assertTrue(erro().contains("valor inválido 'abc'"), erro());
        assertFalse(Files.exists(destino));
    }
}
