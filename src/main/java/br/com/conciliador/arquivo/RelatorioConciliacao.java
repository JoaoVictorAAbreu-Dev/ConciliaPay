package br.com.conciliador.arquivo;

import br.com.conciliador.dominio.Cobranca;
import br.com.conciliador.dominio.Conciliada;
import br.com.conciliador.dominio.Divergente;
import br.com.conciliador.dominio.Orfa;
import br.com.conciliador.dominio.Pendente;
import br.com.conciliador.dominio.ResultadoConciliacao;
import br.com.conciliador.dominio.Transacao;
import br.com.conciliador.validacao.ValidadorConciliacao;

import java.io.IOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Gera relatórios a partir de um {@link ResultadoConciliacao}: um resumo legível e uma exportação CSV.
 */
public final class RelatorioConciliacao {

    public static final String CABECALHO_CSV = String.join(";",
            "status", "id_cobranca", "id_transacao", "meio", "identificador",
            "valor_esperado", "valor_recebido", "diferenca",
            "data_vencimento", "data_pagamento", "pago_atrasado");

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");

    /**
     * Resumo em texto: totais por categoria seguidos do detalhamento do que exige atenção
     * (divergentes, órfãs, pendentes e pagamentos em atraso).
     */
    public String gerarResumo(ResultadoConciliacao resultado) {
        ValidadorConciliacao.validarObrigatorio(resultado, "resultado");

        List<Conciliada> conciliadas = resultado.conciliadas();
        List<Conciliada> atrasadas = conciliadas.stream().filter(Conciliada::pagoAtrasado).toList();
        List<Divergente> divergentes = resultado.divergentes();
        List<Orfa> orfas = resultado.orfas();
        List<Pendente> pendentes = resultado.pendentes();

        StringBuilder sb = new StringBuilder();
        sb.append("=== Resultado da conciliação ===\n");
        linhaTotal(sb, "Conciliadas", conciliadas.size(),
                "recebido R$ " + moeda(somar(conciliadas, c -> c.transacao().valor()))
                        + (atrasadas.isEmpty() ? "" : " (" + atrasadas.size() + " em atraso)"));
        linhaTotal(sb, "Divergentes", divergentes.size(),
                "diferença líquida R$ " + moeda(somar(divergentes, Divergente::diferenca)));
        linhaTotal(sb, "Órfãs", orfas.size(),
                "recebido sem cobrança R$ " + moeda(somar(orfas, o -> o.transacao().valor())));
        linhaTotal(sb, "Pendentes", pendentes.size(),
                "a receber R$ " + moeda(somar(pendentes, p -> p.cobranca().valor())));

        if (!divergentes.isEmpty()) {
            sb.append("\nDivergentes\n");
            for (Divergente d : divergentes) {
                sb.append(String.format(PT_BR, "  %s <- %s  %s %s  esperado %s  recebido %s  diferença %s%n",
                        d.cobranca().id(), d.transacao().id(), d.cobranca().meio(), d.cobranca().identificador(),
                        moeda(d.cobranca().valor()), moeda(d.transacao().valor()), moeda(d.diferenca())));
            }
        }
        if (!atrasadas.isEmpty()) {
            sb.append("\nPagas em atraso\n");
            for (Conciliada c : atrasadas) {
                sb.append(String.format(PT_BR, "  %s <- %s  venceu %s  pago %s%n",
                        c.cobranca().id(), c.transacao().id(),
                        c.cobranca().dataVencimento(), c.transacao().dataPagamento()));
            }
        }
        if (!orfas.isEmpty()) {
            sb.append("\nÓrfãs (no extrato, sem cobrança)\n");
            for (Orfa o : orfas) {
                Transacao t = o.transacao();
                sb.append(String.format(PT_BR, "  %s  %s %s  R$ %s  em %s%n",
                        t.id(), t.meio(), t.identificador(), moeda(t.valor()), t.dataPagamento()));
            }
        }
        if (!pendentes.isEmpty()) {
            sb.append("\nPendentes (cobrança sem pagamento)\n");
            for (Pendente p : pendentes) {
                Cobranca c = p.cobranca();
                sb.append(String.format(PT_BR, "  %s  %s %s  R$ %s  vence %s%n",
                        c.id(), c.meio(), c.identificador(), moeda(c.valor()), c.dataVencimento()));
            }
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
            linhaCsv(destino, "CONCILIADA", c.cobranca(), c.transacao(), BigDecimal.ZERO, c.pagoAtrasado());
        }
        for (Divergente d : resultado.divergentes()) {
            boolean atrasado = d.transacao().dataPagamento().isAfter(d.cobranca().dataVencimento());
            linhaCsv(destino, "DIVERGENTE", d.cobranca(), d.transacao(), d.diferenca(), atrasado);
        }
        for (Orfa o : resultado.orfas()) {
            linhaCsv(destino, "ORFA", null, o.transacao(), null, null);
        }
        for (Pendente p : resultado.pendentes()) {
            linhaCsv(destino, "PENDENTE", p.cobranca(), null, null, null);
        }
        destino.flush();
    }

    private static void linhaCsv(
            Writer destino,
            String status,
            Cobranca c,
            Transacao t,
            BigDecimal diferenca,
            Boolean pagoAtrasado
    ) throws IOException {
        String linha = String.join(";",
                status,
                c == null ? "" : texto(c.id()),
                t == null ? "" : texto(t.id()),
                (c != null ? c.meio() : t.meio()).name(),
                texto(c != null ? c.identificador() : t.identificador()),
                c == null ? "" : c.valor().toPlainString(),
                t == null ? "" : t.valor().toPlainString(),
                diferenca == null ? "" : diferenca.toPlainString(),
                data(c == null ? null : c.dataVencimento()),
                data(t == null ? null : t.dataPagamento()),
                pagoAtrasado == null ? "" : pagoAtrasado.toString());
        destino.write(linha);
        destino.write('\n');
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
        return data == null ? "" : data.toString();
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
