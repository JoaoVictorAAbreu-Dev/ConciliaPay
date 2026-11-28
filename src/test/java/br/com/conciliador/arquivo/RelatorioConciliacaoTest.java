package br.com.conciliador.arquivo;

import br.com.conciliador.dominio.Cobranca;
import br.com.conciliador.dominio.MeioPagamento;
import br.com.conciliador.dominio.ResultadoConciliacao;
import br.com.conciliador.dominio.Transacao;
import br.com.conciliador.servico.MotorConciliacao;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RelatorioConciliacaoTest {

    private static final LocalDate VENCIMENTO = LocalDate.of(2026, 11, 20);

    private final RelatorioConciliacao relatorio = new RelatorioConciliacao();

    private ResultadoConciliacao resultadoComTodasAsCategorias() {
        List<Cobranca> cobrancas = List.of(
                new Cobranca("C1", new BigDecimal("1500.00"), MeioPagamento.PIX, VENCIMENTO, "pix-1"),
                new Cobranca("C2", new BigDecimal("200.00"), MeioPagamento.BOLETO, VENCIMENTO, "bol-2"),
                new Cobranca("C3", new BigDecimal("80.00"), MeioPagamento.PIX, VENCIMENTO, "pix-3")
        );
        List<Transacao> extrato = List.of(
                new Transacao("T1", new BigDecimal("1500.00"), MeioPagamento.PIX, VENCIMENTO.plusDays(3), "pix-1"),
                new Transacao("T2", new BigDecimal("190.00"), MeioPagamento.BOLETO, VENCIMENTO, "bol-2"),
                new Transacao("T9", new BigDecimal("42.00"), MeioPagamento.PIX, VENCIMENTO, "desconhecido")
        );
        return new MotorConciliacao().conciliar(cobrancas, extrato);
    }

    @Test
    void resumoDeveTrazerTotaisEDetalhes() {
        String resumo = relatorio.gerarResumo(resultadoComTodasAsCategorias());

        assertTrue(resumo.contains("Conciliadas:    1   recebido R$ 1.500,00 (1 em atraso)"), resumo);
        assertTrue(resumo.contains("Divergentes:    1   diferença líquida R$ -10,00"), resumo);
        assertTrue(resumo.contains("Órfãs:          1   recebido sem cobrança R$ 42,00"), resumo);
        assertTrue(resumo.contains("Pendentes:      1   a receber R$ 80,00"), resumo);

        assertTrue(resumo.contains("C2 <- T2  BOLETO bol-2  esperado 200,00  recebido 190,00  diferença -10,00 (pago a menor)"), resumo);
        assertTrue(resumo.contains("C1 <- T1  venceu 2026-11-20  pago 2026-11-23  (3 dias)"), resumo);
        assertTrue(resumo.contains("T9  PIX desconhecido  R$ 42,00  em 2026-11-20  (sem cobrança correspondente)"), resumo);
        assertTrue(resumo.contains("C3  PIX pix-3  R$ 80,00  vence 2026-11-20"), resumo);
    }

    @Test
    void resumoDeResultadoVazioNaoTemSecoesDeDetalhe() {
        String resumo = relatorio.gerarResumo(new ResultadoConciliacao(List.of(), List.of(), List.of(), List.of()));

        assertTrue(resumo.contains("Conciliadas:    0"), resumo);
        assertTrue(!resumo.contains("\nDivergentes\n") && !resumo.contains("Pendentes ("), resumo);
    }

    @Test
    void csvDeveConterUmaLinhaPorRegistro() throws IOException {
        StringWriter saida = new StringWriter();
        relatorio.exportarCsv(resultadoComTodasAsCategorias(), saida);

        List<String> linhas = saida.toString().lines().toList();
        assertEquals(List.of(
                RelatorioConciliacao.CABECALHO_CSV,
                "CONCILIADA;C1;T1;PIX;pix-1;1500.00;1500.00;0.00;2026-11-20;2026-11-23;true;3;",
                "DIVERGENTE;C2;T2;BOLETO;bol-2;200.00;190.00;-10.00;2026-11-20;2026-11-20;false;0;PAGO_A_MENOR",
                "ORFA;;T9;PIX;desconhecido;;42.00;;;2026-11-20;;;SEM_COBRANCA",
                "PENDENTE;C3;;PIX;pix-3;80.00;;;2026-11-20;;;;"
        ), linhas);
    }

    @Test
    void csvDeveEscaparSeparadorEAspasNoIdentificador() throws IOException {
        Cobranca cobranca = new Cobranca("C1", new BigDecimal("10.00"), MeioPagamento.PIX, VENCIMENTO, "a;b\"c");
        ResultadoConciliacao resultado = new MotorConciliacao().conciliar(List.of(cobranca), List.of());

        StringWriter saida = new StringWriter();
        relatorio.exportarCsv(resultado, saida);

        assertEquals("PENDENTE;C1;;PIX;\"a;b\"\"c\";10.00;;;2026-11-20;;;;", saida.toString().lines().toList().get(1));
    }

    @Test
    void csvDeveNeutralizarFormulasDePlanilhaSemAlterarValoresNegativos() throws IOException {
        Cobranca cobranca = new Cobranca("=1+1", new BigDecimal("10.00"), MeioPagamento.PIX, VENCIMENTO, "@SUM(A1)");
        Transacao transacao = new Transacao("+T1", new BigDecimal("5.00"), MeioPagamento.PIX, VENCIMENTO, "@SUM(A1)");
        ResultadoConciliacao resultado = new MotorConciliacao().conciliar(List.of(cobranca), List.of(transacao));

        StringWriter saida = new StringWriter();
        relatorio.exportarCsv(resultado, saida);

        assertEquals("DIVERGENTE;'=1+1;'+T1;PIX;'@SUM(A1);10.00;5.00;-5.00;2026-11-20;2026-11-20;false;0;PAGO_A_MENOR",
                saida.toString().lines().toList().get(1));
    }

    @Test
    void textoSemCaracteresEspeciaisNaoEAlterado() {
        assertEquals("34191.79001 01043", RelatorioConciliacao.texto("34191.79001 01043"));
        assertEquals("txid-a1", RelatorioConciliacao.texto("txid-a1"));
    }

    @Test
    void csvExportadoTemMesmaQuantidadeDeColunasEmTodasAsLinhas() throws IOException {
        StringWriter saida = new StringWriter();
        relatorio.exportarCsv(resultadoComTodasAsCategorias(), saida);

        long colunasCabecalho = RelatorioConciliacao.CABECALHO_CSV.split(";", -1).length;
        saida.toString().lines().forEach(linha ->
                assertEquals(colunasCabecalho, linha.split(";", -1).length, linha));
    }
}
