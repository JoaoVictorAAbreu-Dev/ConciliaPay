package br.com.conciliador.servico;

import br.com.conciliador.dominio.Alerta;
import br.com.conciliador.dominio.Boleto;
import br.com.conciliador.dominio.Cobranca;
import br.com.conciliador.dominio.MeioPagamento;
import br.com.conciliador.dominio.TipoAlerta;
import br.com.conciliador.dominio.Transacao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Confere os boletos das cobranças e do extrato e gera {@link Alerta}s.
 *
 * <ul>
 *     <li>Cobranças e transações: dígitos verificadores inválidos.</li>
 *     <li>Apenas cobranças: valor e vencimento embutidos no código diferentes dos cadastrados.
 *     Transações não são comparadas, porque o valor pago pode incluir juros, multa ou desconto.</li>
 * </ul>
 */
final class InspecaoBoletos {

    private InspecaoBoletos() {
    }

    static List<Alerta> inspecionar(List<Cobranca> cobrancas, List<Transacao> transacoes) {
        List<Alerta> alertas = new ArrayList<>();
        for (Cobranca cobranca : cobrancas) {
            boleto(cobranca.meio(), cobranca.identificador())
                    .ifPresent(boleto -> inspecionarCobranca(cobranca, boleto, alertas));
        }
        for (Transacao transacao : transacoes) {
            boleto(transacao.meio(), transacao.identificador())
                    .filter(boleto -> !boleto.digitosValidos())
                    .ifPresent(boleto -> alertas.add(digitoInvalido("transação", transacao.id())));
        }
        return alertas;
    }

    private static Optional<Boleto> boleto(MeioPagamento meio, String identificador) {
        return meio == MeioPagamento.BOLETO ? Boleto.interpretar(identificador) : Optional.empty();
    }

    private static void inspecionarCobranca(Cobranca cobranca, Boleto boleto, List<Alerta> alertas) {
        if (!boleto.digitosValidos()) {
            // com dígito errado, valor e vencimento extraídos também não são confiáveis
            alertas.add(digitoInvalido("cobrança", cobranca.id()));
            return;
        }
        boleto.valor()
                .filter(valor -> valor.compareTo(cobranca.valor()) != 0)
                .ifPresent(valor -> alertas.add(new Alerta(TipoAlerta.BOLETO_VALOR_DIVERGENTE, cobranca.id(),
                        "cobrança " + cobranca.id() + ": valor no código do boleto (" + valor(valor)
                                + ") difere do valor da cobrança (" + valor(cobranca.valor()) + ").")));
        boleto.vencimentoMaisProximoDe(cobranca.dataVencimento())
                .filter(vencimento -> !vencimento.equals(cobranca.dataVencimento()))
                .ifPresent(vencimento -> alertas.add(new Alerta(TipoAlerta.BOLETO_VENCIMENTO_DIVERGENTE, cobranca.id(),
                        "cobrança " + cobranca.id() + ": vencimento no código do boleto (" + data(vencimento)
                                + ") difere do vencimento da cobrança (" + data(cobranca.dataVencimento()) + ").")));
    }

    private static Alerta digitoInvalido(String origem, String id) {
        return new Alerta(TipoAlerta.BOLETO_DIGITO_INVALIDO, id,
                origem + " " + id + ": dígitos verificadores do boleto não conferem (possível erro de digitação).");
    }

    private static String valor(BigDecimal valor) {
        return valor.setScale(Math.max(2, valor.scale())).toPlainString();
    }

    private static String data(LocalDate data) {
        return data.toString();
    }
}
