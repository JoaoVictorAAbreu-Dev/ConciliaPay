package br.com.conciliador.dominio;

import br.com.conciliador.validacao.ValidacaoConciliacaoException;
import br.com.conciliador.validacao.ValidadorConciliacao;

/**
 * Cobrança casada pela chave, porém com valor diferente do esperado (fora da tolerância).
 * {@link #diferenca()} corresponde a {@code transacao.valor() - cobranca.valor()}.
 */
public record Divergente(Cobranca cobranca, Transacao transacao) implements Casamento {

    public Divergente {
        ValidadorConciliacao.validarObrigatorio(cobranca, "cobranca");
        ValidadorConciliacao.validarObrigatorio(transacao, "transacao");
        ValidadorConciliacao.validarMesmaChave(cobranca.chave(), transacao.chave());
        if (transacao.valor().compareTo(cobranca.valor()) == 0) {
            throw new ValidacaoConciliacaoException(
                    "Divergência exige valores diferentes (cobrança " + cobranca.id() + ", transação " + transacao.id() + ")."
            );
        }
    }

    public TipoDivergencia tipo() {
        return diferenca().signum() < 0 ? TipoDivergencia.PAGO_A_MENOR : TipoDivergencia.PAGO_A_MAIOR;
    }
}
