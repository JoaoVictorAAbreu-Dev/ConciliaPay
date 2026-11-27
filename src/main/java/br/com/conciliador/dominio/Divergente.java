package br.com.conciliador.dominio;

import br.com.conciliador.validacao.ValidadorConciliacao;

import java.math.BigDecimal;

/**
 * Cobrança casada pelo identificador e meio, porém com valor divergente.
 * {@code diferenca} corresponde a {@code transacao.valor().subtract(cobranca.valor())}.
 */
public record Divergente(Cobranca cobranca, Transacao transacao, BigDecimal diferenca) {

    public Divergente {
        ValidadorConciliacao.validarObrigatorio(cobranca, "cobranca");
        ValidadorConciliacao.validarObrigatorio(transacao, "transacao");
        ValidadorConciliacao.validarObrigatorio(diferenca, "diferenca");
    }
}
