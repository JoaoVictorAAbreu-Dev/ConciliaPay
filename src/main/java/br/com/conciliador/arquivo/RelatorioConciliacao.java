package br.com.conciliador.arquivo;

import br.com.conciliador.dominio.Alerta;
import br.com.conciliador.dominio.Casamento;
import br.com.conciliador.dominio.Cobranca;
import br.com.conciliador.dominio.Conciliada;
import br.com.conciliador.dominio.Divergente;
import br.com.conciliador.dominio.FaixaVencimento;
import br.com.conciliador.dominio.Orfa;
import br.com.conciliador.dominio.Pendente;
import br.com.conciliador.dominio.ResultadoConciliacao;
import br.com.conciliador.dominio.Transacao;
import br.com.conciliador.validacao.ValidadorConciliacao;

import java.io.IOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Gera relatórios a partir de um {@link ResultadoConciliacao}: um resumo legível e uma exportação CSV.
 */
public final class RelatorioConciliacao {

    public static final String CABECALHO_CSV = String.join(";",
            "status", "id_cobranca", "id_transacao", "meio", "identificador",
            "valor_esperado", "valor_recebido", "diferenca",
            "data_vencimento", "data_pagamento", "pago_atrasado", "dias_atraso", "observacao");

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");

    private final LocalDate dataReferencia;

    /** Relatório com data de referência de hoje (usada para classificar pendências vencidas). */
    public RelatorioConciliacao() {
        this(LocalDate.now());
    }

    /**
     * @param dataReferencia data usada para dizer se uma cobrança pendente está vencida e há quantos dias
     */
    public RelatorioConciliacao(LocalDate dataReferencia) {
        ValidadorConciliacao.validarData(dataReferencia, "dataReferencia");
        this.dataReferencia = dataReferencia;
    }

    public LocalDate dataReferencia() {
        return dataReferencia;
    }

    /**
     * Resumo em texto: totais por categoria seguidos do detalhamento do que exige atenção
     * (alertas, divergentes, pagamentos em atraso, órfãs, pendentes e inadimplência por faixa).
     */
    public String gerarResumo(ResultadoConciliacao resultado) {
        ValidadorConciliacao.validarObrigatorio(resultado, "resultado");

        List<Conciliada> conciliadas = resultado.conciliadas();
        List<Conciliada> atrasadas = conciliadas.stream().filter(Conciliada::pagoAtrasado).toList();
        long naTolerancia = conciliadas.stream().filter(Conciliada::dentroDaTolerancia).count();
        List<Divergente> divergentes = resultado.divergentes();
        List<Orfa> orfas = resultado.orfas();
        List<Pendente> pendentes = resultado.pendentes();
        List<Pendente> vencidas = pendentes.stream().filter(p -> p.vencida(dataReferencia)).toList();
        List<Alerta> alertas = resultado.alertas();

        StringBuilder sb = new StringBuilder();
        sb.append("=== Resultado da conciliação ===\n");
        sb.append("Data de referência: ").append(dataReferencia).append('\n');
        linhaTotal(sb, "Conciliadas", conciliadas.size(),
                "recebido R$ " + moeda(somar(conciliadas, c -> c.transacao().valor()))
                        + observacoes(atrasadas.isEmpty() ? null : atrasadas.size() + " em atraso",
                                      naTolerancia == 0 ? null : naTolerancia + " dentro da tolerância"));
        linhaTotal(sb, "Divergentes", divergentes.size(),
                "diferença líquida R$ " + moeda(somar(divergentes, Divergente::diferenca)));
        linhaTotal(sb, "Órfãs", orfas.size(),
                "recebido sem cobrança R$ " + moeda(somar(orfas, o -> o.transacao().valor())));
        linhaTotal(sb, "Pendentes", pendentes.size(),
                "a receber R$ " + moeda(somar(pendentes, p -> p.cobranca().valor()))
                        + observacoes(vencidas.isEmpty() ? null : vencidas.size() + (vencidas.size() == 1 ? " vencida" : " vencidas") + ", R$ "
                                + moeda(somar(vencidas, p -> p.cobranca().valor()))));
        if (!alertas.isEmpty()) {
            linhaTotal(sb, "Alertas", alertas.size(), "revisar os dados abaixo");
        }

        if (!alertas.isEmpty()) {
            sb.append("\nAlertas\n");
            for (Alerta alerta : alertas) {
                sb.append("  ").append(alerta.mensagem()).append('\n');
            }
        }

        if (!divergentes.isEmpty()) {
            sb.append("\nDivergentes\n");
            for (Divergente d : divergentes) {
                sb.append(String.format(PT_BR, "  %s <- %s  %s %s  esperado %s  recebido %s  diferença %s (%s)%n",
                        d.cobranca().id(), d.transacao().id(), d.cobranca().meio(), d.cobranca().identificador(),
                        moeda(d.cobranca().valor()), moeda(d.transacao().valor()), moeda(d.diferenca()),
                        d.tipo().descricao()));
            }
        }
        if (!atrasadas.isEmpty()) {
            sb.append("\nPagas em atraso\n");
            for (Conciliada c : atrasadas) {
                sb.append(String.format(PT_BR, "  %s <- %s  venceu %s  pago %s  (%s)%n",
                        c.cobranca().id(), c.transacao().id(),
                        c.cobranca().dataVencimento(), c.transacao().dataPagamento(), dias(c.diasAtraso())));
            }
        }
        if (!orfas.isEmpty()) {
            sb.append("\nÓrfãs (no extrato, sem cobrança)\n");
            for (Orfa o : orfas) {
                Transacao t = o.transacao();
                sb.append(String.format(PT_BR, "  %s  %s %s  R$ %s  em %s  (%s)%n",
                        t.id(), t.meio(), t.identificador(), moeda(t.valor()), t.dataPagamento(),
                        o.motivo().descricao()));
            }
        }
        if (!pendentes.isEmpty()) {
            sb.append("\nPendentes (cobrança sem pagamento)\n");
            for (Pendente p : pendentes) {
                Cobranca c = p.cobranca();
                sb.append(String.format(PT_BR, "  %s  %s %s  R$ %s  vence %s  (%s)%n",
                        c.id(), c.meio(), c.identificador(), moeda(c.valor()), c.dataVencimento(), situacao(p)));
            }
        }
        if (!vencidas.isEmpty()) {
            sb.append("\nInadimplência por faixa\n");
            Map<FaixaVencimento, List<Pendente>> porFaixa = vencidas.stream().collect(Collectors.groupingBy(
                    p -> p.faixa(dataReferencia), () -> new EnumMap<>(FaixaVencimento.class), Collectors.toList()));
            porFaixa.forEach((faixa, itens) -> sb.append(String.format(PT_BR, "  %-16s %4d   R$ %s%n",
                    faixa.descricao(), itens.size(), moeda(somar(itens, p -> p.cobranca().valor())))));
        }
        return sb.toString();
    }

    /**
     * Exporta todas as linhas do resultado em CSV separado por {@code ;}.
     * Valores usam ponto decimal e datas ISO, para facilitar a importação em outras ferramentas.
     * Campos de texto são escapados por {@link #texto(String)}.
     */
    public void exportarCsv(ResultadoConciliacao resultado, Writer destino) throws IOException {
        ValidadorConciliacao.validarObrigatorio(resultado, "resultado");
        ValidadorConciliacao.validarObrigatorio(destino, "destino");

        destino.write(CABECALHO_CSV);
        destino.write('\n');
        for (Conciliada c : resultado.conciliadas()) {
            escreverLinha(destino, casamento("CONCILIADA", c, c.dentroDaTolerancia() ? "DENTRO_DA_TOLERANCIA" : ""));
        }
        for (Divergente d : resultado.divergentes()) {
            escreverLinha(destino, casamento("DIVERGENTE", d, d.tipo().name()));
        }
        for (Orfa o : resultado.orfas()) {
            Transacao t = o.transacao();
            escreverLinha(destino, List.of("ORFA", "", texto(t.id()), t.meio().name(), texto(t.identificador()),
                    "", valor(t.valor()), "", "", data(t.dataPagamento()), "", "", o.motivo().name()));
        }
        for (Pendente p : resultado.pendentes()) {
            Cobranca c = p.cobranca();
            escreverLinha(destino, List.of("PENDENTE", texto(c.id()), "", c.meio().name(), texto(c.identificador()),
                    valor(c.valor()), "", "", data(c.dataVencimento()), "", "",
                    String.valueOf(p.diasVencida(dataReferencia)), p.faixa(dataReferencia).name()));
        }
        destino.flush();
    }

    /** "vencida há 3 dias", "vence hoje" ou "vence em 5 dias", em relação à data de referência. */
    private String situacao(Pendente pendente) {
        long vencidaHa = pendente.diasVencida(dataReferencia);
        if (vencidaHa > 0) {
            return "vencida há " + dias(vencidaHa);
        }
        long faltam = pendente.diasParaVencer(dataReferencia);
        return faltam == 0 ? "vence hoje" : "vence em " + dias(faltam);
    }

    private static String dias(long quantidade) {
        return quantidade + (quantidade == 1 ? " dia" : " dias");
    }

    private static List<String> casamento(String status, Casamento casamento, String observacao) {
        Cobranca c = casamento.cobranca();
        Transacao t = casamento.transacao();
        return List.of(status, texto(c.id()), texto(t.id()), c.meio().name(), texto(c.identificador()),
                valor(c.valor()), valor(t.valor()), valor(casamento.diferenca()),
                data(c.dataVencimento()), data(t.dataPagamento()),
                String.valueOf(casamento.pagoAtrasado()), String.valueOf(casamento.diasAtraso()), observacao);
    }

    private static void escreverLinha(Writer destino, List<String> campos) throws IOException {
        destino.write(String.join(";", campos));
        destino.write('\n');
    }

    private static String valor(BigDecimal valor) {
        return valor.toPlainString();
    }

    /**
     * Prepara um campo de texto livre para o CSV: neutraliza fórmulas de planilha (campos iniciados
     * por = + - @ ou tabulação, que o Excel executaria) e aplica aspas no padrão RFC 4180 quando o
     * campo contém separador, aspas ou quebra de linha.
     */
    static String texto(String valor) {
        String seguro = valor;
        if (!seguro.isEmpty() && "=+-@\t\r".indexOf(seguro.charAt(0)) >= 0) {
            seguro = "'" + seguro;
        }
        if (seguro.contains(";") || seguro.contains("\"") || seguro.contains("\n") || seguro.contains("\r")) {
            seguro = "\"" + seguro.replace("\"", "\"\"") + "\"";
        }
        return seguro;
    }

    private static String data(LocalDate data) {
        return data.toString();
    }

    /** Junta as observações não nulas entre parênteses, ex.: " (1 em atraso, 2 dentro da tolerância)". */
    private static String observacoes(String... itens) {
        List<String> presentes = Arrays.stream(itens).filter(Objects::nonNull).toList();
        return presentes.isEmpty() ? "" : " (" + String.join(", ", presentes) + ")";
    }

    private static void linhaTotal(StringBuilder sb, String rotulo, int quantidade, String detalhe) {
        sb.append(String.format(PT_BR, "%-12s %4d   %s%n", rotulo + ":", quantidade, detalhe));
    }

    private static <T> BigDecimal somar(List<T> itens, Function<T, BigDecimal> valor) {
        return itens.stream().map(valor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String moeda(BigDecimal valor) {
        return String.format(PT_BR, "%,.2f", valor);
    }
}
