package br.com.conciliador.dominio;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Amostras geradas pelas regras FEBRABAN (DVs de campo módulo 10, DV geral módulo 11 no bancário;
 * módulo 10 ou 11 conforme o identificador de valor na arrecadação).
 */
class BoletoTest {

    /** Itaú, R$ 200,00, vencimento 20/11/2026 (fator 1636 na contagem reiniciada em 2025). */
    static final String CODIGO_BANCARIO = "34195163600000200001790001043510049102015000";
    static final String LINHA_BANCARIA = "34191.79001 01043.510047 91020.150008 5 16360000020000";

    /** Arrecadação, identificador de valor 6 (módulo 10), R$ 150,75. */
    static final String CODIGO_ARRECADACAO_MOD10 = "82650000001507500001234567890123456789012345";
    static final String LINHA_ARRECADACAO_MOD10 = "826500000011 507500001239 456789012345 567890123456";

    /** Arrecadação, identificador de valor 8 (módulo 11), R$ 150,75. */
    static final String CODIGO_ARRECADACAO_MOD11 = "82850000001507500001234567890123456789012345";
    static final String LINHA_ARRECADACAO_MOD11 = "828500000019 507500001234 456789012341 567890123457";

    private static Boleto boleto(String identificador) {
        return Boleto.interpretar(identificador).orElseThrow();
    }

    @Nested
    class Bancario {

        @Test
        void linhaDigitavelECodigoDeBarrasValidos() {
            Boleto pelaLinha = boleto(LINHA_BANCARIA);
            Boleto peloCodigo = boleto(CODIGO_BANCARIO);

            assertEquals(Boleto.Tipo.BANCARIO, pelaLinha.tipo());
            assertEquals(CODIGO_BANCARIO, pelaLinha.codigoBarras());
            assertTrue(pelaLinha.digitosValidos());
            assertTrue(peloCodigo.digitosValidos());
        }

        @Test
        void qualquerDigitoTrocadoNaLinhaDigitavelEhDetectado() {
            String digitos = LINHA_BANCARIA.replaceAll("\\D", "");
            for (int i = 0; i < digitos.length(); i++) {
                char trocado = (char) ('0' + (digitos.charAt(i) - '0' + 1) % 10);
                String comErro = digitos.substring(0, i) + trocado + digitos.substring(i + 1);

                assertFalse(boleto(comErro).digitosValidos(), "erro na posição " + (i + 1) + " não detectado");
            }
        }

        @Test
        void digitoTrocadoNoCodigoDeBarrasEhDetectado() {
            String comErro = CODIGO_BANCARIO.substring(0, 20) + "9" + CODIGO_BANCARIO.substring(21);
            assertFalse(boleto(comErro).digitosValidos());
        }

        @Test
        void extraiValor() {
            assertEquals(0, new BigDecimal("200.00").compareTo(boleto(LINHA_BANCARIA).valor().orElseThrow()));
        }

        @Test
        void extraiVencimentoNaContagemReiniciadaEm2025() {
            assertEquals(Optional.of(LocalDate.of(2026, 11, 20)),
                    boleto(LINHA_BANCARIA).vencimentoMaisProximoDe(LocalDate.of(2026, 11, 1)));
        }

        @Test
        void mesmoFatorPodeSerLidoNaContagemOriginalQuandoAReferenciaEhAntiga() {
            // fator 1636 também é 31/03/2002 na contagem original (base 07/10/1997)
            assertEquals(Optional.of(LocalDate.of(2002, 3, 31)),
                    boleto(LINHA_BANCARIA).vencimentoMaisProximoDe(LocalDate.of(2002, 1, 1)));
        }

        @Test
        void fatoresConhecidosDaFebraban() {
            assertEquals(Optional.of(LocalDate.of(2000, 7, 3)), comFator("1000").vencimentoMaisProximoDe(LocalDate.of(2000, 1, 1)));
            assertEquals(Optional.of(LocalDate.of(2025, 2, 21)), comFator("9999").vencimentoMaisProximoDe(LocalDate.of(2025, 1, 1)));
            assertEquals(Optional.of(LocalDate.of(2025, 2, 22)), comFator("1000").vencimentoMaisProximoDe(LocalDate.of(2025, 3, 1)));
        }

        @Test
        void fatorZeroEValorZeroNaoSaoInformados() {
            Boleto semVencimentoNemValor = boleto("34190" + "0000" + "0000000000" + "1790001043510049102015000");

            assertTrue(semVencimentoNemValor.vencimentoMaisProximoDe(LocalDate.of(2026, 1, 1)).isEmpty());
            assertTrue(semVencimentoNemValor.valor().isEmpty());
        }

        /** Código com o fator informado; o DV não importa para a extração de data. */
        private Boleto comFator(String fator) {
            return boleto("34190" + fator + "0000020000" + "1790001043510049102015000");
        }
    }

    @Nested
    class Arrecadacao {

        @Test
        void validaComModulo10ParaIdentificadorDeValor6() {
            Boleto boleto = boleto(LINHA_ARRECADACAO_MOD10);

            assertEquals(Boleto.Tipo.ARRECADACAO, boleto.tipo());
            assertEquals(CODIGO_ARRECADACAO_MOD10, boleto.codigoBarras());
            assertTrue(boleto.digitosValidos());
            assertEquals(0, new BigDecimal("150.75").compareTo(boleto.valor().orElseThrow()));
            assertTrue(boleto.vencimentoMaisProximoDe(LocalDate.of(2026, 1, 1)).isEmpty());
        }

        @Test
        void validaComModulo11ParaIdentificadorDeValor8() {
            assertTrue(boleto(LINHA_ARRECADACAO_MOD11).digitosValidos());
            assertTrue(boleto(CODIGO_ARRECADACAO_MOD11).digitosValidos());
        }

        @Test
        void digitoTrocadoEhDetectado() {
            String digitos = LINHA_ARRECADACAO_MOD10.replaceAll("\\D", "");
            String comErro = digitos.substring(0, 5) + (digitos.charAt(5) == '9' ? '0' : '9') + digitos.substring(6);

            assertFalse(boleto(comErro).digitosValidos());
        }

        @Test
        void identificadorDeValorPorReferenciaNaoTemValorMonetario() {
            // 3º dígito 7 = valor de referência
            assertTrue(boleto("827" + CODIGO_ARRECADACAO_MOD10.substring(3)).valor().isEmpty());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"bol-03", "34191.79001", "123", "txid-abc",
            "88888888888888888888888888888888888888888888888" /* 47 dígitos iniciados por 8 */})
    void identificadorSemFormatoDeBoletoNaoEhInterpretado(String identificador) {
        assertTrue(Boleto.interpretar(identificador).isEmpty());
    }
}
