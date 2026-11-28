package br.com.conciliador;

import br.com.conciliador.dominio.Cobranca;
import br.com.conciliador.dominio.Conciliada;
import br.com.conciliador.dominio.Divergente;
import br.com.conciliador.dominio.MeioPagamento;
import br.com.conciliador.dominio.MotivoOrfa;
import br.com.conciliador.dominio.Orfa;
import br.com.conciliador.dominio.ResultadoConciliacao;
import br.com.conciliador.dominio.Transacao;
import br.com.conciliador.servico.MotorConciliacao;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConciliacaoIntegracaoTest {

    private static final LocalDate BASE = LocalDate.of(2026, 11, 15);

    @Test
    void deveProcessarExtratoMistoComMaisDeVinteRegistros() {
        List<Cobranca> cobrancas = List.of(
                // 6 conciliadas em dia (PIX e BOLETO, incluindo valor zero e escala diferente)
                new Cobranca("C01", new BigDecimal("100.00"), MeioPagamento.PIX, BASE, "pix-01"),
                new Cobranca("C02", new BigDecimal("250.50"), MeioPagamento.PIX, BASE, "pix-02"),
                new Cobranca("C03", new BigDecimal("300.0"), MeioPagamento.BOLETO, BASE, "bol-03"),
                new Cobranca("C04", new BigDecimal("49.90"), MeioPagamento.BOLETO, BASE, "bol-04"),
                new Cobranca("C05", BigDecimal.ZERO, MeioPagamento.PIX, BASE, "pix-05"),
                new Cobranca("C06", new BigDecimal("1200.00"), MeioPagamento.BOLETO, BASE, "bol-06"),
                // 4 conciliadas com pagamento atrasado
                new Cobranca("C07", new BigDecimal("80.00"), MeioPagamento.PIX, BASE, "pix-07"),
                new Cobranca("C08", new BigDecimal("175.25"), MeioPagamento.BOLETO, BASE, "bol-08"),
                new Cobranca("C09", new BigDecimal("410.00"), MeioPagamento.PIX, BASE, "pix-09"),
                new Cobranca("C10", new BigDecimal("95.00"), MeioPagamento.BOLETO, BASE, "bol-10"),
                // 4 divergentes (a menor e a maior)
                new Cobranca("C11", new BigDecimal("500.00"), MeioPagamento.PIX, BASE, "pix-11"),
                new Cobranca("C12", new BigDecimal("200.00"), MeioPagamento.BOLETO, BASE, "bol-12"),
                new Cobranca("C13", new BigDecimal("330.00"), MeioPagamento.PIX, BASE, "pix-13"),
                new Cobranca("C14", new BigDecimal("150.00"), MeioPagamento.BOLETO, BASE, "bol-14"),
                // 1 cobrança com mesmo identificador de C01 (apenas 1 transação pix-01 existe -> C15 fica pendente)
                new Cobranca("C15", new BigDecimal("100.00"), MeioPagamento.PIX, BASE, "pix-01"),
                // 4 cobranças pendentes (sem transação correspondente, incluindo C19 com meio diferente da T21)
                new Cobranca("C16", new BigDecimal("60.00"), MeioPagamento.PIX, BASE, "pix-16"),
                new Cobranca("C17", new BigDecimal("70.00"), MeioPagamento.BOLETO, BASE, "bol-17"),
                new Cobranca("C18", new BigDecimal("85.00"), MeioPagamento.PIX, BASE, "pix-18"),
                new Cobranca("C19", new BigDecimal("90.00"), MeioPagamento.PIX, BASE, "id-cruzado")
        );

        // Extrato bancário com 22 transações misturadas
        List<Transacao> extrato = List.of(
                new Transacao("T01", new BigDecimal("100.00"), MeioPagamento.PIX, BASE.minusDays(1), "pix-01"),
                new Transacao("T02", new BigDecimal("250.50"), MeioPagamento.PIX, BASE, "pix-02"),
                new Transacao("T03", new BigDecimal("300.00"), MeioPagamento.BOLETO, BASE, "bol-03"),
                new Transacao("T04", new BigDecimal("49.90"), MeioPagamento.BOLETO, BASE.minusDays(2), "bol-04"),
                new Transacao("T05", new BigDecimal("0.00"), MeioPagamento.PIX, BASE, "pix-05"),
                new Transacao("T06", new BigDecimal("1200.00"), MeioPagamento.BOLETO, BASE, "bol-06"),
                new Transacao("T07", new BigDecimal("80.00"), MeioPagamento.PIX, BASE.plusDays(1), "pix-07"),
                new Transacao("T08", new BigDecimal("175.25"), MeioPagamento.BOLETO, BASE.plusDays(3), "bol-08"),
                new Transacao("T09", new BigDecimal("410.00"), MeioPagamento.PIX, BASE.plusDays(5), "pix-09"),
                new Transacao("T10", new BigDecimal("95.00"), MeioPagamento.BOLETO, BASE.plusDays(2), "bol-10"),
                new Transacao("T11", new BigDecimal("450.00"), MeioPagamento.PIX, BASE, "pix-11"),
                new Transacao("T12", new BigDecimal("210.50"), MeioPagamento.BOLETO, BASE, "bol-12"),
                new Transacao("T13", new BigDecimal("329.99"), MeioPagamento.PIX, BASE.plusDays(1), "pix-13"),
                new Transacao("T14", new BigDecimal("155.00"), MeioPagamento.BOLETO, BASE, "bol-14"),
                // Órfãs: pagamento duplicado em pix-02, meio cruzado em id-cruzado e 6 transações sem cobrança
                new Transacao("T15", new BigDecimal("250.50"), MeioPagamento.PIX, BASE, "pix-02"),
                new Transacao("T16", new BigDecimal("90.00"), MeioPagamento.BOLETO, BASE, "id-cruzado"),
                new Transacao("T17", new BigDecimal("19.90"), MeioPagamento.PIX, BASE, "orfa-17"),
                new Transacao("T18", new BigDecimal("29.90"), MeioPagamento.BOLETO, BASE, "orfa-18"),
                new Transacao("T19", new BigDecimal("39.90"), MeioPagamento.PIX, BASE, "orfa-19"),
                new Transacao("T20", new BigDecimal("49.90"), MeioPagamento.BOLETO, BASE, "orfa-20"),
                new Transacao("T21", new BigDecimal("59.90"), MeioPagamento.PIX, BASE, "orfa-21"),
                new Transacao("T22", new BigDecimal("69.90"), MeioPagamento.BOLETO, BASE, "orfa-22")
        );

        assertTrue(extrato.size() >= 20);

        MotorConciliacao motor = new MotorConciliacao();
        ResultadoConciliacao resultado = motor.conciliar(cobrancas, extrato);

        assertEquals(10, resultado.conciliadas().size());
        assertEquals(4, resultado.divergentes().size());
        assertEquals(5, resultado.pendentes().size());
        assertEquals(8, resultado.orfas().size());

        // T15 duplica o pagamento de pix-02, T16 usa meio diferente da cobrança C19, as demais não têm cobrança
        Map<MotivoOrfa, List<String>> orfasPorMotivo = resultado.orfas().stream().collect(Collectors.groupingBy(
                Orfa::motivo, Collectors.mapping(o -> o.transacao().id(), Collectors.toList())));
        assertEquals(List.of("T15"), orfasPorMotivo.get(MotivoOrfa.PAGAMENTO_DUPLICADO));
        assertEquals(List.of("T16"), orfasPorMotivo.get(MotivoOrfa.MEIO_DIVERGENTE));
        assertEquals(6, orfasPorMotivo.get(MotivoOrfa.SEM_COBRANCA).size());

        long atrasadas = resultado.conciliadas().stream().filter(Conciliada::pagoAtrasado).count();
        long emDia = resultado.conciliadas().stream().filter(c -> !c.pagoAtrasado()).count();
        assertEquals(4, atrasadas);
        assertEquals(6, emDia);

        // Verifica que nenhuma transação foi reutilizada em mais de uma cobrança
        Set<String> idsTransacoesCasadas = new HashSet<>();
        for (Conciliada c : resultado.conciliadas()) {
            assertTrue(idsTransacoesCasadas.add(c.transacao().id()));
        }
        for (Divergente d : resultado.divergentes()) {
            assertTrue(idsTransacoesCasadas.add(d.transacao().id()));
        }
        assertEquals(14, idsTransacoesCasadas.size());

        // Verifica conservação de totais
        assertEquals(
                cobrancas.size(),
                resultado.conciliadas().size() + resultado.divergentes().size() + resultado.pendentes().size()
        );
        assertEquals(
                extrato.size(),
                resultado.conciliadas().size() + resultado.divergentes().size() + resultado.orfas().size()
        );
    }
}
