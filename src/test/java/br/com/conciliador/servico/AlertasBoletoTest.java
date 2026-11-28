package br.com.conciliador.servico;

import br.com.conciliador.dominio.Alerta;
import br.com.conciliador.dominio.Cobranca;
import br.com.conciliador.dominio.MeioPagamento;
import br.com.conciliador.dominio.ResultadoConciliacao;
import br.com.conciliador.dominio.TipoAlerta;
import br.com.conciliador.dominio.Transacao;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AlertasBoletoTest {

    /** Boleto válido de R$ 200,00 com vencimento em 20/11/2026. */
    private static final String LINHA_VALIDA = "34191.79001 01043.510047 91020.150008 5 16360000020000";
    /** A mesma linha com o 3º dígito trocado (3419 -> 3429). */
    private static final String LINHA_COM_ERRO = "34291.79001 01043.510047 91020.150008 5 16360000020000";
    private static final LocalDate VENCIMENTO = LocalDate.of(2026, 11, 20);

    private final MotorConciliacao motor = new MotorConciliacao();

    private static Cobranca cobranca(String valor, LocalDate vencimento, String linha) {
        return new Cobranca("C1", new BigDecimal(valor), MeioPagamento.BOLETO, vencimento, linha);
    }

    private static Transacao transacao(String valor, String linha) {
        return new Transacao("T1", new BigDecimal(valor), MeioPagamento.BOLETO, VENCIMENTO, linha);
    }

    private List<TipoAlerta> tipos(ResultadoConciliacao resultado) {
        return resultado.alertas().stream().map(Alerta::tipo).toList();
    }

    @Test
    void boletoValidoECoerenteNaoGeraAlerta() {
        ResultadoConciliacao resultado = motor.conciliar(
                List.of(cobranca("200.00", VENCIMENTO, LINHA_VALIDA)), List.of(transacao("200.00", LINHA_VALIDA)));

        assertTrue(resultado.alertas().isEmpty());
        assertEquals(1, resultado.conciliadas().size());
    }

    @Test
    void cobrancaComValorDiferenteDoBoletoGeraAlerta() {
        ResultadoConciliacao resultado = motor.conciliar(List.of(cobranca("210.00", VENCIMENTO, LINHA_VALIDA)), List.of());

        assertEquals(List.of(TipoAlerta.BOLETO_VALOR_DIVERGENTE), tipos(resultado));
        Alerta alerta = resultado.alertas().get(0);
        assertEquals("C1", alerta.registro());
        assertTrue(alerta.mensagem().contains("200.00") && alerta.mensagem().contains("210.00"), alerta.mensagem());
    }

    @Test
    void cobrancaComVencimentoDiferenteDoBoletoGeraAlerta() {
        ResultadoConciliacao resultado = motor.conciliar(
                List.of(cobranca("200.00", VENCIMENTO.plusDays(1), LINHA_VALIDA)), List.of());

        assertEquals(List.of(TipoAlerta.BOLETO_VENCIMENTO_DIVERGENTE), tipos(resultado));
        assertTrue(resultado.alertas().get(0).mensagem().contains("2026-11-20"));
    }

    @Test
    void digitoInvalidoGeraSoUmAlertaPorqueValorEVencimentoNaoSaoConfiaveis() {
        ResultadoConciliacao resultado = motor.conciliar(List.of(cobranca("999.00", VENCIMENTO, LINHA_COM_ERRO)), List.of());

        assertEquals(List.of(TipoAlerta.BOLETO_DIGITO_INVALIDO), tipos(resultado));
        assertTrue(resultado.alertas().get(0).mensagem().contains("erro de digitação"));
    }

    @Test
    void transacaoComDigitoInvalidoGeraAlertaMasValorPagoDiferenteNao() {
        ResultadoConciliacao comErro = motor.conciliar(List.of(), List.of(transacao("200.00", LINHA_COM_ERRO)));
        ResultadoConciliacao comJuros = motor.conciliar(List.of(), List.of(transacao("204.50", LINHA_VALIDA)));

        assertEquals(List.of(TipoAlerta.BOLETO_DIGITO_INVALIDO), tipos(comErro));
        assertTrue(comErro.alertas().get(0).mensagem().startsWith("transação T1"));
        assertTrue(comJuros.alertas().isEmpty());
    }

    @Test
    void alertaNaoImpedeAConciliacao() {
        ResultadoConciliacao resultado = motor.conciliar(
                List.of(cobranca("200.00", VENCIMENTO, LINHA_COM_ERRO)), List.of(transacao("200.00", LINHA_COM_ERRO)));

        assertEquals(1, resultado.conciliadas().size());
        assertEquals(2, resultado.alertas().size());
    }

    @Test
    void identificadoresQueNaoSaoBoletoNaoGeramAlerta() {
        Cobranca codigoInterno = new Cobranca("C1", BigDecimal.TEN, MeioPagamento.BOLETO, VENCIMENTO, "bol-03");
        Cobranca pixNumerico = new Cobranca("C2", BigDecimal.TEN, MeioPagamento.PIX, VENCIMENTO, LINHA_COM_ERRO);

        assertTrue(motor.conciliar(List.of(codigoInterno, pixNumerico), List.of()).alertas().isEmpty());
    }
}
