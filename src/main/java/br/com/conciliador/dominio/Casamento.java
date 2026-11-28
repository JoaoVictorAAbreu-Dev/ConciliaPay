package br.com.conciliador.dominio;

import java.math.BigDecimal;
import java.time.temporal.ChronoUnit;

/**
 * Par cobrança/transação associado pela mesma {@link ChaveConciliacao}.
 * Diferença e atraso são sempre derivados dos dados, nunca informados de fora.
 */
public sealed interface Casamento permits Conciliada, Divergente {

    Cobranca cobranca();

    Transacao transacao();

    /** Valor recebido menos o valor esperado: negativo quando pago a menor, positivo quando pago a maior. */
    default BigDecimal diferenca() {
        return transacao().valor().subtract(cobranca().valor());
    }

    /** Dias corridos entre o vencimento e o pagamento; zero quando pago em dia ou adiantado. */
    default long diasAtraso() {
        return Math.max(0, ChronoUnit.DAYS.between(cobranca().dataVencimento(), transacao().dataPagamento()));
    }

    default boolean pagoAtrasado() {
        return diasAtraso() > 0;
    }
}
