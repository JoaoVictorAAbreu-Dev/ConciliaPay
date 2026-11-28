package br.com.conciliador.dominio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class ChaveConciliacaoTest {

    /** Par válido gerado pelas regras FEBRABAN (DVs de campo módulo 10 e DV geral módulo 11). */
    private static final String CODIGO_BARRAS_BANCARIO = "34193966100000200001790001043510049102015000";
    private static final String LINHA_DIGITAVEL_BANCARIA = "34191.79001 01043.510047 91020.150008 3 96610000020000";

    private static final String CODIGO_BARRAS_ARRECADACAO = "84620000001803280042999912312026000000000010";
    private static final String LINHA_DIGITAVEL_ARRECADACAO = "846200000012 803280042992 991231202607 000000000109";

    private static ChaveConciliacao boleto(String identificador) {
        return new ChaveConciliacao(MeioPagamento.BOLETO, identificador);
    }

    @Test
    void linhaDigitavelBancariaDeveSerConvertidaParaCodigoDeBarras() {
        assertEquals(CODIGO_BARRAS_BANCARIO, boleto(LINHA_DIGITAVEL_BANCARIA).identificador());
        assertEquals(boleto(CODIGO_BARRAS_BANCARIO), boleto(LINHA_DIGITAVEL_BANCARIA));
    }

    @Test
    void linhaDigitavelDeArrecadacaoDeveSerConvertidaParaCodigoDeBarras() {
        assertEquals(CODIGO_BARRAS_ARRECADACAO, boleto(LINHA_DIGITAVEL_ARRECADACAO).identificador());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "34191790010104351004791020150008396610000020000",
            "34191.79001.01043.510047.91020.150008.3.96610000020000",
            "  34191-79001 01043-510047 91020-150008 3 96610000020000  "
    })
    void formatacaoDaLinhaDigitavelNaoDeveImportar(String formatada) {
        assertEquals(boleto(LINHA_DIGITAVEL_BANCARIA), boleto(formatada));
    }

    @Test
    void identificadorNumericoDeOutroTamanhoFicaSoComOsDigitos() {
        assertEquals("3419179001", boleto("34191.79001").identificador());
        assertEquals(boleto("34191.79001"), boleto("3419179001"));
    }

    @Test
    void identificadorDeBoletoNaoNumericoEComparadoComoEsta() {
        assertEquals("bol-03", boleto("bol-03").identificador());
        assertNotEquals(boleto("bol-03"), boleto("bol-3"));
    }

    @Test
    void txidPixDiferenciaMaiusculasEIgnoraEspacosNasPontas() {
        assertEquals(new ChaveConciliacao(MeioPagamento.PIX, "txid-ABC"), new ChaveConciliacao(MeioPagamento.PIX, " txid-ABC "));
        assertNotEquals(new ChaveConciliacao(MeioPagamento.PIX, "txid-ABC"), new ChaveConciliacao(MeioPagamento.PIX, "txid-abc"));
    }

    @Test
    void pixNaoRemoveFormatacaoNumerica() {
        assertNotEquals(new ChaveConciliacao(MeioPagamento.PIX, "123.456"), new ChaveConciliacao(MeioPagamento.PIX, "123456"));
    }
}
