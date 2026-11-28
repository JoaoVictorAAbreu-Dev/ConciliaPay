package br.com.conciliador.dominio;

import br.com.conciliador.validacao.ValidacaoConciliacaoException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PendenteTest {

    private static final LocalDate VENCIMENTO = LocalDate.of(2026, 11, 20);
    private final Pendente pendente = new Pendente(
            new Cobranca("C1", BigDecimal.TEN, MeioPagamento.PIX, VENCIMENTO, "tx-1"));

    @ParameterizedTest(name = "{0} dias após o vencimento -> {1}")
    @CsvSource({
            "-5, A_VENCER",
            "0, A_VENCER",
            "1, ATE_30_DIAS",
            "30, ATE_30_DIAS",
            "31, DE_31_A_60_DIAS",
            "60, DE_31_A_60_DIAS",
            "61, DE_61_A_90_DIAS",
            "90, DE_61_A_90_DIAS",
            "91, ACIMA_DE_90_DIAS",
            "400, ACIMA_DE_90_DIAS"
    })
    void classificaNaFaixaPelosDiasAposOVencimento(int dias, FaixaVencimento esperada) {
        assertEquals(esperada, pendente.faixa(VENCIMENTO.plusDays(dias)));
    }

    @Test
    void venceHojeAindaNaoEstaVencida() {
        assertFalse(pendente.vencida(VENCIMENTO));
        assertEquals(0, pendente.diasVencida(VENCIMENTO));
        assertEquals(0, pendente.diasParaVencer(VENCIMENTO));
    }

    @Test
    void contaDiasVencidaEDiasParaVencer() {
        assertTrue(pendente.vencida(VENCIMENTO.plusDays(1)));
        assertEquals(7, pendente.diasVencida(VENCIMENTO.plusDays(7)));
        assertEquals(0, pendente.diasParaVencer(VENCIMENTO.plusDays(7)));
        assertEquals(3, pendente.diasParaVencer(VENCIMENTO.minusDays(3)));
        assertEquals(0, pendente.diasVencida(VENCIMENTO.minusDays(3)));
    }

    @Test
    void exigeDataDeReferencia() {
        assertThrows(ValidacaoConciliacaoException.class, () -> pendente.faixa(null));
    }
}
