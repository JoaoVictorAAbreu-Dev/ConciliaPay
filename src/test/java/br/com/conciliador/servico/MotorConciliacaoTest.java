package br.com.conciliador.servico;

import br.com.conciliador.dominio.Cobranca;
import br.com.conciliador.dominio.MeioPagamento;
import br.com.conciliador.dominio.ResultadoConciliacao;
import br.com.conciliador.dominio.Transacao;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MotorConciliacaoTest {

    private static final LocalDate VENCIMENTO = LocalDate.of(2026, 11, 20);
    private final MotorConciliacao motor = new MotorConciliacao();

    @Test
    void deveConciliarPorMeioEIdentificadorExatosComValorIgual() {
        var cobrancaPix = new Cobranca("C1", new BigDecimal("150.00"), MeioPagamento.PIX, VENCIMENTO, "txid-001");
        var cobrancaBoleto = new Cobranca("C2", new BigDecimal("200.0"), MeioPagamento.BOLETO, VENCIMENTO, "34191.79001");

        var transacaoPix = new Transacao("T1", new BigDecimal("150.00"), MeioPagamento.PIX, VENCIMENTO.minusDays(1), "txid-001");
        var transacaoBoleto = new Transacao("T2", new BigDecimal("200.00"), MeioPagamento.BOLETO, VENCIMENTO, "34191.79001");

        ResultadoConciliacao resultado = motor.conciliar(
                List.of(cobrancaPix, cobrancaBoleto),
                List.of(transacaoPix, transacaoBoleto)
        );

        assertEquals(2, resultado.conciliadas().size());
        assertTrue(resultado.divergentes().isEmpty());
        assertTrue(resultado.orfas().isEmpty());
        assertTrue(resultado.pendentes().isEmpty());
        assertFalse(resultado.conciliadas().get(0).pagoAtrasado());
        assertFalse(resultado.conciliadas().get(1).pagoAtrasado());
    }

    @Test
    void naoDeveCasarQuandoMeioForDiferenteMesmoComIdentificadorIgual() {
        var cobranca = new Cobranca("C1", new BigDecimal("100.00"), MeioPagamento.PIX, VENCIMENTO, "id-comum");
        var transacao = new Transacao("T1", new BigDecimal("100.00"), MeioPagamento.BOLETO, VENCIMENTO, "id-comum");

        ResultadoConciliacao resultado = motor.conciliar(List.of(cobranca), List.of(transacao));

        assertTrue(resultado.conciliadas().isEmpty());
        assertTrue(resultado.divergentes().isEmpty());
        assertEquals(1, resultado.pendentes().size());
        assertEquals(1, resultado.orfas().size());
        assertEquals("C1", resultado.pendentes().get(0).cobranca().id());
        assertEquals("T1", resultado.orfas().get(0).transacao().id());
    }

    @Test
    void deveMarcarPagoAtrasadoQuandoPagamentoForAposVencimento() {
        var cobranca = new Cobranca("C1", new BigDecimal("89.90"), MeioPagamento.BOLETO, VENCIMENTO, "cod-atraso");
        var transacao = new Transacao("T1", new BigDecimal("89.90"), MeioPagamento.BOLETO, VENCIMENTO.plusDays(1), "cod-atraso");

        ResultadoConciliacao resultado = motor.conciliar(List.of(cobranca), List.of(transacao));

        assertEquals(1, resultado.conciliadas().size());
        assertTrue(resultado.conciliadas().get(0).pagoAtrasado());
    }

    @Test
    void deveClassificarComoDivergenteComDiferencaCalculadaQuandoValorForDiferente() {
        var cobrancaMenor = new Cobranca("C1", new BigDecimal("100.00"), MeioPagamento.PIX, VENCIMENTO, "tx-menor");
        var cobrancaMaior = new Cobranca("C2", new BigDecimal("100.00"), MeioPagamento.PIX, VENCIMENTO, "tx-maior");

        var pagoMenor = new Transacao("T1", new BigDecimal("92.50"), MeioPagamento.PIX, VENCIMENTO, "tx-menor");
        var pagoMaior = new Transacao("T2", new BigDecimal("115.25"), MeioPagamento.PIX, VENCIMENTO, "tx-maior");

        ResultadoConciliacao resultado = motor.conciliar(
                List.of(cobrancaMenor, cobrancaMaior),
                List.of(pagoMenor, pagoMaior)
        );

        assertTrue(resultado.conciliadas().isEmpty());
        assertEquals(2, resultado.divergentes().size());
        assertEquals(0, new BigDecimal("-7.50").compareTo(resultado.divergentes().get(0).diferenca()));
        assertEquals(0, new BigDecimal("15.25").compareTo(resultado.divergentes().get(1).diferenca()));
    }

    @Test
    void deveConciliarCobrancaETransacaoComValorZero() {
        var cobranca = new Cobranca("C0", BigDecimal.ZERO, MeioPagamento.PIX, VENCIMENTO, "tx-cortesia");
        var transacao = new Transacao("T0", new BigDecimal("0.00"), MeioPagamento.PIX, VENCIMENTO, "tx-cortesia");

        ResultadoConciliacao resultado = motor.conciliar(List.of(cobranca), List.of(transacao));

        assertEquals(1, resultado.conciliadas().size());
        assertFalse(resultado.conciliadas().get(0).pagoAtrasado());
    }

    @Test
    void deveClassificarSegundaTransacaoComMesmoIdentificadorComoOrfa() {
        var cobranca = new Cobranca("C1", new BigDecimal("50.00"), MeioPagamento.PIX, VENCIMENTO, "tx-duplicado");
        var primeiraTransacao = new Transacao("T1", new BigDecimal("50.00"), MeioPagamento.PIX, VENCIMENTO, "tx-duplicado");
        var segundaTransacao = new Transacao("T2", new BigDecimal("50.00"), MeioPagamento.PIX, VENCIMENTO, "tx-duplicado");

        ResultadoConciliacao resultado = motor.conciliar(
                List.of(cobranca),
                List.of(primeiraTransacao, segundaTransacao)
        );

        assertEquals(1, resultado.conciliadas().size());
        assertEquals("T1", resultado.conciliadas().get(0).transacao().id());
        assertEquals(1, resultado.orfas().size());
        assertEquals("T2", resultado.orfas().get(0).transacao().id());
        assertTrue(resultado.pendentes().isEmpty());
    }

    @Test
    void naoDevePermitirQueMesmaTransacaoSejaUsadaEmDuasCobrancas() {
        var primeiraCobranca = new Cobranca("C1", new BigDecimal("120.00"), MeioPagamento.BOLETO, VENCIMENTO, "cod-dup");
        var segundaCobranca = new Cobranca("C2", new BigDecimal("120.00"), MeioPagamento.BOLETO, VENCIMENTO, "cod-dup");
        var unicaTransacao = new Transacao("T1", new BigDecimal("120.00"), MeioPagamento.BOLETO, VENCIMENTO, "cod-dup");

        ResultadoConciliacao resultado = motor.conciliar(
                List.of(primeiraCobranca, segundaCobranca),
                List.of(unicaTransacao)
        );

        assertEquals(1, resultado.conciliadas().size());
        assertEquals("C1", resultado.conciliadas().get(0).cobranca().id());
        assertEquals("T1", resultado.conciliadas().get(0).transacao().id());
        assertEquals(1, resultado.pendentes().size());
        assertEquals("C2", resultado.pendentes().get(0).cobranca().id());
        assertTrue(resultado.orfas().isEmpty());
    }

    @Test
    void deveTratarExtratoVazioECobrancasVazias() {
        var cobranca = new Cobranca("C1", new BigDecimal("75.00"), MeioPagamento.PIX, VENCIMENTO, "tx-pendente");
        var transacao = new Transacao("T1", new BigDecimal("75.00"), MeioPagamento.PIX, VENCIMENTO, "tx-orfa");

        ResultadoConciliacao extratoVazio = motor.conciliar(List.of(cobranca), List.of());
        assertTrue(extratoVazio.conciliadas().isEmpty());
        assertTrue(extratoVazio.divergentes().isEmpty());
        assertTrue(extratoVazio.orfas().isEmpty());
        assertEquals(1, extratoVazio.pendentes().size());

        ResultadoConciliacao cobrancasVazias = motor.conciliar(List.of(), List.of(transacao));
        assertTrue(cobrancasVazias.conciliadas().isEmpty());
        assertTrue(cobrancasVazias.divergentes().isEmpty());
        assertTrue(cobrancasVazias.pendentes().isEmpty());
        assertEquals(1, cobrancasVazias.orfas().size());
    }

    @Test
    void deveRetornarListasImutaveisNoResultado() {
        ResultadoConciliacao resultado = motor.conciliar(List.of(), List.of());

        assertThrows(UnsupportedOperationException.class, () -> resultado.conciliadas().clear());
        assertThrows(UnsupportedOperationException.class, () -> resultado.divergentes().clear());
        assertThrows(UnsupportedOperationException.class, () -> resultado.orfas().clear());
        assertThrows(UnsupportedOperationException.class, () -> resultado.pendentes().clear());
    }
}
