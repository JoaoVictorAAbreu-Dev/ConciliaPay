package br.com.conciliador.arquivo;

import br.com.conciliador.dominio.Cobranca;
import br.com.conciliador.dominio.MeioPagamento;
import br.com.conciliador.dominio.Transacao;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LeitorCsvTest {

    private final LeitorCsv leitor = new LeitorCsv();

    private List<Cobranca> cobrancas(String csv) throws IOException {
        return leitor.lerCobrancas(new StringReader(csv), "cobrancas.csv");
    }

    private List<Transacao> transacoes(String csv) throws IOException {
        return leitor.lerTransacoes(new StringReader(csv), "extrato.csv");
    }

    private ArquivoInvalidoException erroCobrancas(String csv) {
        return assertThrows(ArquivoInvalidoException.class, () -> cobrancas(csv));
    }

    @Test
    void deveLerCobrancasComPontoEVirgula() throws IOException {
        List<Cobranca> lidas = cobrancas("""
                id;valor;meio;data_vencimento;identificador
                C1;150.00;PIX;2026-11-20;txid-123
                C2;200.00;BOLETO;2026-11-21;34191.00001
                """);

        assertEquals(List.of(
                new Cobranca("C1", new BigDecimal("150.00"), MeioPagamento.PIX, LocalDate.of(2026, 11, 20), "txid-123"),
                new Cobranca("C2", new BigDecimal("200.00"), MeioPagamento.BOLETO, LocalDate.of(2026, 11, 21), "34191.00001")
        ), lidas);
    }

    @Test
    void deveLerTransacoesComVirgulaEColunasForaDeOrdem() throws IOException {
        List<Transacao> lidas = transacoes("""
                identificador,data_pagamento,meio,valor,id
                txid-123,2026-11-22,pix,150.00,T1
                """);

        assertEquals(List.of(
                new Transacao("T1", new BigDecimal("150.00"), MeioPagamento.PIX, LocalDate.of(2026, 11, 22), "txid-123")
        ), lidas);
    }

    @Test
    void deveAceitarFormatoBrasileiroDeValorEData() throws IOException {
        List<Cobranca> lidas = cobrancas("""
                id;valor;meio;data_vencimento;identificador
                C1;1.234,56;Boleto;20/11/2026;bol-1
                C2;0,5;PIX;01/12/2026;pix-2
                """);

        assertEquals(0, new BigDecimal("1234.56").compareTo(lidas.get(0).valor()));
        assertEquals(LocalDate.of(2026, 11, 20), lidas.get(0).dataVencimento());
        assertEquals(0, new BigDecimal("0.5").compareTo(lidas.get(1).valor()));
    }

    @Test
    void deveIgnorarBomLinhasEmBrancoEEspacos() throws IOException {
        List<Cobranca> lidas = cobrancas("﻿\nid ; valor ; meio ; data_vencimento ; identificador\n\n"
                + " C1 ; 10.00 ; PIX ; 2026-11-20 ; tx-1 \n\n");

        assertEquals(1, lidas.size());
        assertEquals("C1", lidas.get(0).id());
        assertEquals("tx-1", lidas.get(0).identificador());
    }

    @Test
    void deveLerCsvDoExcelEmWindows1252(@TempDir Path pasta) throws IOException {
        Path arquivo = pasta.resolve("cobrancas.csv");
        Files.write(arquivo, "id;valor;meio;data_vencimento;identificador\r\nC01;150,00;PIX;20/11/2026;cobrança-001\r\n"
                .getBytes(LeitorCsv.WINDOWS_1252));

        List<Cobranca> lidas = leitor.lerCobrancas(arquivo);

        assertEquals("cobrança-001", lidas.getFirst().identificador());
    }

    @Test
    void utf8ValidoContinuaSendoLidoComoUtf8() {
        byte[] utf8 = "\uFEFFid;ação".getBytes(StandardCharsets.UTF_8);

        assertEquals("\uFEFFid;ação", LeitorCsv.decodificar(utf8));
    }

    @Test
    void deveLerArquivoDoDisco(@TempDir Path pasta) throws IOException {
        Path arquivo = pasta.resolve("extrato.csv");
        Files.writeString(arquivo, """
                id;valor;meio;data_pagamento;identificador
                T1;99.90;BOLETO;2026-11-20;código-ção
                """, StandardCharsets.UTF_8);

        List<Transacao> lidas = leitor.lerTransacoes(arquivo);

        assertEquals("código-ção", lidas.get(0).identificador());
    }

    @Test
    void deveRejeitarArquivoVazio() {
        ArquivoInvalidoException ex = erroCobrancas("");
        assertTrue(ex.getMessage().contains("vazio"));
    }

    @Test
    void deveRejeitarColunaObrigatoriaAusente() {
        ArquivoInvalidoException ex = erroCobrancas("""
                id;valor;meio;identificador
                C1;10.00;PIX;tx-1
                """);
        assertTrue(ex.getMessage().contains("data_vencimento"), ex.getMessage());
        assertEquals(1, ex.linha());
    }

    @Test
    void naoDeveAceitarColunaDeDataDeTransacaoEmCobrancas() {
        ArquivoInvalidoException ex = erroCobrancas("""
                id;valor;meio;data_pagamento;identificador
                C1;10.00;PIX;2026-11-20;tx-1
                """);
        assertTrue(ex.getMessage().contains("data_vencimento"), ex.getMessage());
    }

    @Test
    void deveRejeitarQuantidadeErradaDeCamposInformandoALinha() {
        ArquivoInvalidoException ex = erroCobrancas("""
                id;valor;meio;data_vencimento;identificador
                C1;10.00;PIX;2026-11-20;tx-1
                C2;10.00;PIX;2026-11-20
                """);
        assertEquals(3, ex.linha());
        assertEquals("cobrancas.csv", ex.origem());
        assertTrue(ex.getMessage().startsWith("cobrancas.csv, linha 3:"), ex.getMessage());
    }

    @Test
    void deveRejeitarValorInvalido() {
        assertTrue(erroCobrancas("""
                id;valor;meio;data_vencimento;identificador
                C1;dez;PIX;2026-11-20;tx-1
                """).getMessage().contains("valor inválido 'dez'"));

        assertTrue(erroCobrancas("""
                id;valor;meio;data_vencimento;identificador
                C1;1,2,3;PIX;2026-11-20;tx-1
                """).getMessage().contains("valor inválido"));
    }

    @Test
    void deveRejeitarMilharSemVirgulaPorSerAmbiguo() {
        // antes era lido como 1.50 (ponto decimal) e a conciliação saía 1000x errada
        ArquivoInvalidoException ex = erroCobrancas("""
                id;valor;meio;data_vencimento;identificador
                C1;1.500;PIX;2026-11-20;tx-1
                """);
        assertTrue(ex.getMessage().contains("ambíguo"), ex.getMessage());
    }

    @Test
    void deveAceitarPontoDecimalEFormatoBrNoMesmoArquivo() throws IOException {
        List<Cobranca> lidas = cobrancas("""
                id;valor;meio;data_vencimento;identificador
                C1;150.00;PIX;2026-11-20;tx-1
                C2;1.500,00;PIX;2026-11-20;tx-2
                C3;1500;PIX;2026-11-20;tx-3
                C4;1.50;PIX;2026-11-20;tx-4
                """);

        assertEquals(0, new BigDecimal("150").compareTo(lidas.get(0).valor()));
        assertEquals(0, new BigDecimal("1500").compareTo(lidas.get(1).valor()));
        assertEquals(0, new BigDecimal("1500").compareTo(lidas.get(2).valor()));
        assertEquals(0, new BigDecimal("1.5").compareTo(lidas.get(3).valor()));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"1e3", "1E+3", "+5", "10.005", "10,005", "1.2.3", ".5", "5.", "1.23,4"})
    void deveRejeitarFormatosDeValorQueOBigDecimalAceitariaOuQueTemMaisDeDuasCasas(String valor) {
        ArquivoInvalidoException ex = erroCobrancas(
                "id;valor;meio;data_vencimento;identificador\nC1;" + valor + ";PIX;2026-11-20;tx-1\n");
        assertTrue(ex.getMessage().contains("valor"), ex.getMessage());
    }

    @Test
    void deveRejeitarCamposEntreAspasComMensagemClara() {
        ArquivoInvalidoException ex = erroCobrancas("""
                "id";"valor";"meio";"data_vencimento";"identificador"
                "C1";"10.00";"PIX";"2026-11-20";"tx-1"
                """);
        assertEquals(1, ex.linha());
        assertTrue(ex.getMessage().contains("aspas"), ex.getMessage());
    }

    @Test
    void deveRejeitarValorNegativoComNumeroDaLinha() {
        ArquivoInvalidoException ex = erroCobrancas("""
                id;valor;meio;data_vencimento;identificador
                C1;-5,00;PIX;2026-11-20;tx-1
                """);
        assertEquals(2, ex.linha());
        assertTrue(ex.getMessage().contains("negativo"), ex.getMessage());
    }

    @Test
    void deveRejeitarMeioDesconhecido() {
        ArquivoInvalidoException ex = erroCobrancas("""
                id;valor;meio;data_vencimento;identificador
                C1;10.00;CARTAO;2026-11-20;tx-1
                """);
        assertTrue(ex.getMessage().contains("CARTAO"), ex.getMessage());
    }

    @Test
    void deveRejeitarDataInexistente() {
        ArquivoInvalidoException ex = erroCobrancas("""
                id;valor;meio;data_vencimento;identificador
                C1;10.00;PIX;31/02/2026;tx-1
                """);
        assertTrue(ex.getMessage().contains("data inválida"), ex.getMessage());
    }

    @Test
    void deveRejeitarCampoObrigatorioVazio() {
        ArquivoInvalidoException ex = erroCobrancas("""
                id;valor;meio;data_vencimento;identificador
                C1;10.00;PIX;2026-11-20;
                """);
        assertTrue(ex.getMessage().contains("identificador"), ex.getMessage());
    }

    @Test
    void deveRejeitarIdRepetido() {
        ArquivoInvalidoException ex = erroCobrancas("""
                id;valor;meio;data_vencimento;identificador
                C1;10.00;PIX;2026-11-20;tx-1
                C1;20.00;PIX;2026-11-20;tx-2
                """);
        assertEquals(3, ex.linha());
        assertTrue(ex.getMessage().contains("repetido"), ex.getMessage());
    }
}
