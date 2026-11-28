package br.com.conciliador.dominio;

import br.com.conciliador.validacao.ValidacaoConciliacaoException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CasamentoTest {

    private static final LocalDate VENCIMENTO = LocalDate.of(2026, 11, 20);

    private static Cobranca cobranca(String valor) {
        return new Cobranca("C1", new BigDecimal(valor), MeioPagamento.PIX, VENCIMENTO, "tx-1");
    }

    private static Transacao transacao(String valor, LocalDate pagamento) {
        return new Transacao("T1", new BigDecimal(valor), MeioPagamento.PIX, pagamento, "tx-1");
    }

    @Test
    void atrasoEDiferencaSaoDerivadosDosDados() {
        Conciliada emDia = new Conciliada(cobranca("10.00"), transacao("10.00", VENCIMENTO));
        Conciliada adiantada = new Conciliada(cobranca("10.00"), transacao("10.00", VENCIMENTO.minusDays(5)));
        Conciliada atrasada = new Conciliada(cobranca("10.00"), transacao("10.00", VENCIMENTO.plusDays(12)));

        assertEquals(0, emDia.diasAtraso());
        assertFalse(emDia.pagoAtrasado());
        assertEquals(0, adiantada.diasAtraso());
        assertEquals(12, atrasada.diasAtraso());
        assertTrue(atrasada.pagoAtrasado());
        assertEquals(0, BigDecimal.ZERO.compareTo(emDia.diferenca()));
        assertFalse(emDia.dentroDaTolerancia());
    }

    @Test
    void conciliadaComCentavosDeDiferencaEstaDentroDaTolerancia() {
        Conciliada conciliada = new Conciliada(cobranca("10.00"), transacao("9.98", VENCIMENTO));

        assertTrue(conciliada.dentroDaTolerancia());
        assertEquals(0, new BigDecimal("-0.02").compareTo(conciliada.diferenca()));
    }

    @Test
    void divergenteInformaOSentidoDaDiferenca() {
        assertEquals(TipoDivergencia.PAGO_A_MENOR, new Divergente(cobranca("10.00"), transacao("9.00", VENCIMENTO)).tipo());
        assertEquals(TipoDivergencia.PAGO_A_MAIOR, new Divergente(cobranca("10.00"), transacao("11.00", VENCIMENTO)).tipo());
    }

    @Test
    void divergenteNaoPodeTerValoresIguais() {
        assertThrows(ValidacaoConciliacaoException.class,
                () -> new Divergente(cobranca("10.00"), transacao("10.0", VENCIMENTO)));
    }

    @Test
    void naoPodeCasarCobrancaETransacaoDeChavesDiferentes() {
        Transacao outraChave = new Transacao("T1", BigDecimal.TEN, MeioPagamento.PIX, VENCIMENTO, "tx-2");
        Transacao outroMeio = new Transacao("T1", BigDecimal.TEN, MeioPagamento.BOLETO, VENCIMENTO, "tx-1");

        assertThrows(ValidacaoConciliacaoException.class, () -> new Conciliada(cobranca("10"), outraChave));
        assertThrows(ValidacaoConciliacaoException.class, () -> new Conciliada(cobranca("10"), outroMeio));
        assertThrows(ValidacaoConciliacaoException.class, () -> new Divergente(cobranca("9"), outraChave));
    }
}
