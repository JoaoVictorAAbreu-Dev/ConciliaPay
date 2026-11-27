package br.com.conciliador.dominio;

import br.com.conciliador.validacao.ValidadorConciliacao;

/**
 * Cobrança casada exatamente com uma transação de mesmo valor.
 */
public record Conciliada(Cobranca cobranca, Transacao transacao, boolean pagoAtrasado) {

    public Conciliada {
        ValidadorConciliacao.validarObrigatorio(cobranca, "cobranca");
        ValidadorConciliacao.validarObrigatorio(transacao, "transacao");
    }
}
