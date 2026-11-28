package br.com.conciliador.servico;

import br.com.conciliador.dominio.Cobranca;
import br.com.conciliador.dominio.Conciliada;
import br.com.conciliador.dominio.MeioPagamento;
import br.com.conciliador.dominio.MotivoOrfa;
import br.com.conciliador.dominio.Orfa;
import br.com.conciliador.dominio.ResultadoConciliacao;
import br.com.conciliador.dominio.Transacao;
import br.com.conciliador.validacao.ValidacaoConciliacaoException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegrasNegocioConciliacaoTest {

    private static final LocalDate VENCIMENTO = LocalDate.of(2026, 11, 20);

    private static Cobranca cobranca(String id, String valor, String identificador) {
        return new Cobranca(id, new BigDecimal(valor), MeioPagamento.PIX, VENCIMENTO, identificador);
    }

    private static Transacao transacao(String id, String valor, String identificador) {
        return new Transacao(id, new BigDecimal(valor), MeioPagamento.PIX, VENCIMENTO, identificador);
    }

    private static List<String> pares(List<Conciliada> conciliadas) {
        return conciliadas.stream().map(c -> c.cobranca().id() + "-" + c.transacao().id()).toList();
    }

    @Nested
    class CasamentoPeloMelhorValor {

        @Test
        void valorExatoNaoDeveSerRoubadoPorCobrancaAnteriorDaMesmaChave() {
            // antes: C1 pegava T1 (primeira da fila) e as duas viravam divergência
            ResultadoConciliacao resultado = new MotorConciliacao().conciliar(
                    List.of(cobranca("C1", "100.00", "contrato-9"), cobranca("C2", "150.00", "contrato-9")),
                    List.of(transacao("T1", "150.00", "contrato-9"), transacao("T2", "100.00", "contrato-9"))
            );

            assertEquals(List.of("C1-T2", "C2-T1"), pares(resultado.conciliadas()));
            assertTrue(resultado.divergentes().isEmpty());
        }

        @Test
        void cobrancaComValorExatoTemPrioridadeSobreAPrimeiraDaLista() {
            ResultadoConciliacao resultado = new MotorConciliacao().conciliar(
                    List.of(cobranca("C1", "100.00", "contrato-9"), cobranca("C2", "150.00", "contrato-9")),
                    List.of(transacao("T1", "150.00", "contrato-9"))
            );

            assertEquals(List.of("C2-T1"), pares(resultado.conciliadas()));
            assertEquals("C1", resultado.pendentes().get(0).cobranca().id());
            assertTrue(resultado.divergentes().isEmpty());
        }

        @Test
        void semValorExatoAPrimeiraTransacaoDisponivelViraDivergencia() {
            ResultadoConciliacao resultado = new MotorConciliacao().conciliar(
                    List.of(cobranca("C1", "100.00", "tx")),
                    List.of(transacao("T1", "90.00", "tx"), transacao("T2", "99.00", "tx"))
            );

            assertEquals("T1", resultado.divergentes().get(0).transacao().id());
            assertEquals("T2", resultado.orfas().get(0).transacao().id());
        }
    }

    @Nested
    class Tolerancia {

        private final MotorConciliacao motor = new MotorConciliacao(new BigDecimal("0.05"));

        @Test
        void diferencaDentroDaToleranciaInclusiveEhConciliada() {
            ResultadoConciliacao resultado = motor.conciliar(
                    List.of(cobranca("C1", "100.00", "a"), cobranca("C2", "100.00", "b"), cobranca("C3", "100.00", "c")),
                    List.of(transacao("T1", "99.95", "a"), transacao("T2", "100.05", "b"), transacao("T3", "100.06", "c"))
            );

            assertEquals(List.of("C1-T1", "C2-T2"), pares(resultado.conciliadas()));
            assertTrue(resultado.conciliadas().stream().allMatch(Conciliada::dentroDaTolerancia));
            assertEquals("C3", resultado.divergentes().get(0).cobranca().id());
        }

        @Test
        void escolheATransacaoDeMenorDiferenca() {
            ResultadoConciliacao resultado = motor.conciliar(
                    List.of(cobranca("C1", "100.00", "a")),
                    List.of(transacao("T1", "100.04", "a"), transacao("T2", "99.99", "a"))
            );

            assertEquals(List.of("C1-T2"), pares(resultado.conciliadas()));
        }

        @Test
        void valorExatoTemPrioridadeSobreValorDentroDaTolerancia() {
            ResultadoConciliacao resultado = motor.conciliar(
                    List.of(cobranca("C1", "100.00", "a"), cobranca("C2", "100.03", "a")),
                    List.of(transacao("T1", "100.03", "a"))
            );

            assertEquals(List.of("C2-T1"), pares(resultado.conciliadas()));
            assertEquals("C1", resultado.pendentes().get(0).cobranca().id());
        }

        @Test
        void semToleranciaCentavoDeDiferencaEhDivergencia() {
            ResultadoConciliacao resultado = new MotorConciliacao().conciliar(
                    List.of(cobranca("C1", "100.00", "a")), List.of(transacao("T1", "99.99", "a")));

            assertEquals(1, resultado.divergentes().size());
        }

        @Test
        void toleranciaNegativaOuNulaEhRejeitada() {
            assertThrows(ValidacaoConciliacaoException.class, () -> new MotorConciliacao(new BigDecimal("-0.01")));
            assertThrows(ValidacaoConciliacaoException.class, () -> new MotorConciliacao(null));
        }
    }

    @Nested
    class MotivoDaOrfa {

        @Test
        void classificaDuplicidadeMeioTrocadoESemCobranca() {
            List<Cobranca> cobrancas = List.of(
                    cobranca("C1", "50.00", "tx-pago"),
                    new Cobranca("C2", new BigDecimal("80.00"), MeioPagamento.BOLETO, VENCIMENTO, "id-cruzado")
            );
            List<Transacao> extrato = List.of(
                    transacao("T1", "50.00", "tx-pago"),
                    transacao("T2", "50.00", "tx-pago"),
                    transacao("T3", "80.00", "id-cruzado"),
                    transacao("T4", "10.00", "nunca-cobrado")
            );

            List<Orfa> orfas = new MotorConciliacao().conciliar(cobrancas, extrato).orfas();

            assertEquals(List.of(MotivoOrfa.PAGAMENTO_DUPLICADO, MotivoOrfa.MEIO_DIVERGENTE, MotivoOrfa.SEM_COBRANCA),
                    orfas.stream().map(Orfa::motivo).toList());
            assertEquals(List.of("T2", "T3", "T4"), orfas.stream().map(o -> o.transacao().id()).toList());
        }
    }

    @Test
    void boletoPagoPeloCodigoDeBarrasCasaComCobrancaEmitidaPelaLinhaDigitavel() {
        Cobranca cobranca = new Cobranca("C1", new BigDecimal("200.00"), MeioPagamento.BOLETO, VENCIMENTO,
                "34191.79001 01043.510047 91020.150008 3 96610000020000");
        Transacao pagamento = new Transacao("T1", new BigDecimal("200.00"), MeioPagamento.BOLETO, VENCIMENTO,
                "34193966100000200001790001043510049102015000");

        ResultadoConciliacao resultado = new MotorConciliacao().conciliar(List.of(cobranca), List.of(pagamento));

        assertEquals(List.of("C1-T1"), pares(resultado.conciliadas()));
    }
}
