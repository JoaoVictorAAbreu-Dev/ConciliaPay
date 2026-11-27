package br.com.conciliador.dominio;

import br.com.conciliador.validacao.ValidadorConciliacao;

/**
 * Cobrança interna ainda sem transação correspondente no extrato.
 */
public record Pendente(Cobranca cobranca) {

    public Pendente {
        ValidadorConciliacao.validarObrigatorio(cobranca, "cobranca");
    }
}
