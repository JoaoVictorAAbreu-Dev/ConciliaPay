package br.com.conciliador.validacao;

import br.com.conciliador.dominio.Cobranca;
import br.com.conciliador.dominio.MeioPagamento;
import br.com.conciliador.dominio.Transacao;
import br.com.conciliador.servico.MotorConciliacao;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ValidacaoDominioTest {

    private static final LocalDate DATA_BASE = LocalDate.of(2026, 11, 20);
    private final MotorConciliacao motor = new MotorConciliacao();

    @Test
    void deveRejeitarValorNegativoEmCobrancaETransacao() {
        var valorNegativo = new BigDecimal("-0.01");

        ValidacaoConciliacaoException exCobranca = assertThrows(
                ValidacaoConciliacaoException.class,
                () -> new Cobranca("C1", valorNegativo, MeioPagamento.PIX, DATA_BASE, "tx-1")
        );
        assertTrue(exCobranca.getMessage().contains("negativo"));

        ValidacaoConciliacaoException exTransacao = assertThrows(
                ValidacaoConciliacaoException.class,
                () -> new Transacao("T1", valorNegativo, MeioPagamento.BOLETO, DATA_BASE, "34191.00000")
        );
        assertTrue(exTransacao.getMessage().contains("negativo"));
    }

    @Test
    void devePermitirValorZeroEmCobrancaETransacao() {
        var cobrancaZero = assertDoesNotThrow(
                () -> new Cobranca("C0", BigDecimal.ZERO, MeioPagamento.PIX, DATA_BASE, "tx-zero")
        );
        var transacaoZero = assertDoesNotThrow(
                () -> new Transacao("T0", new BigDecimal("0.00"), MeioPagamento.PIX, DATA_BASE, "tx-zero")
        );

        assertEquals(0, cobrancaZero.valor().compareTo(BigDecimal.ZERO));
        assertEquals(0, transacaoZero.valor().compareTo(BigDecimal.ZERO));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t\n"})
    void deveRejeitarIdentificadorNuloOuVazio(String identificadorInvalido) {
        assertThrows(
                ValidacaoConciliacaoException.class,
                () -> new Cobranca("C1", new BigDecimal("10.00"), MeioPagamento.PIX, DATA_BASE, identificadorInvalido)
        );
        assertThrows(
                ValidacaoConciliacaoException.class,
                () -> new Transacao("T1", new BigDecimal("10.00"), MeioPagamento.BOLETO, DATA_BASE, identificadorInvalido)
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    void deveRejeitarIdNuloOuVazio(String idInvalido) {
        assertThrows(
                ValidacaoConciliacaoException.class,
                () -> new Cobranca(idInvalido, new BigDecimal("10.00"), MeioPagamento.PIX, DATA_BASE, "tx-1")
        );
        assertThrows(
                ValidacaoConciliacaoException.class,
                () -> new Transacao(idInvalido, new BigDecimal("10.00"), MeioPagamento.PIX, DATA_BASE, "tx-1")
        );
    }

    @Test
    void deveRejeitarCamposObrigatoriosNulos() {
        assertThrows(
                ValidacaoConciliacaoException.class,
                () -> new Cobranca("C1", null, MeioPagamento.PIX, DATA_BASE, "tx-1")
        );
        assertThrows(
                ValidacaoConciliacaoException.class,
                () -> new Cobranca("C1", BigDecimal.TEN, null, DATA_BASE, "tx-1")
        );
        assertThrows(
                ValidacaoConciliacaoException.class,
                () -> new Cobranca("C1", BigDecimal.TEN, MeioPagamento.PIX, null, "tx-1")
        );
        assertThrows(
                ValidacaoConciliacaoException.class,
                () -> new Transacao("T1", null, MeioPagamento.BOLETO, DATA_BASE, "cod-1")
        );
        assertThrows(
                ValidacaoConciliacaoException.class,
                () -> new Transacao("T1", BigDecimal.TEN, null, DATA_BASE, "cod-1")
        );
        assertThrows(
                ValidacaoConciliacaoException.class,
                () -> new Transacao("T1", BigDecimal.TEN, MeioPagamento.BOLETO, null, "cod-1")
        );
    }

    @Test
    void deveRejeitarListasNulasOuComElementosNulosNaConciliacao() {
        var cobrancaValida = new Cobranca("C1", BigDecimal.TEN, MeioPagamento.PIX, DATA_BASE, "tx-1");
        var transacaoValida = new Transacao("T1", BigDecimal.TEN, MeioPagamento.PIX, DATA_BASE, "tx-1");

        assertThrows(
                ValidacaoConciliacaoException.class,
                () -> motor.conciliar(null, List.of(transacaoValida))
        );
        assertThrows(
                ValidacaoConciliacaoException.class,
                () -> motor.conciliar(List.of(cobrancaValida), null)
        );
        assertThrows(
                ValidacaoConciliacaoException.class,
                () -> motor.conciliar(Arrays.asList(cobrancaValida, null), List.of(transacaoValida))
        );
        assertThrows(
                ValidacaoConciliacaoException.class,
                () -> motor.conciliar(List.of(cobrancaValida), Arrays.asList(transacaoValida, null))
        );
    }
}
