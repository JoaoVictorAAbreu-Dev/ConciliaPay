package br.com.conciliador.dominio;

import br.com.conciliador.validacao.ValidadorConciliacao;

/**
 * Transação recebida no extrato sem cobrança disponível correspondente.
 */
public record Orfa(Transacao transacao, MotivoOrfa motivo) {

    public Orfa {
        ValidadorConciliacao.validarObrigatorio(transacao, "transacao");
        ValidadorConciliacao.validarObrigatorio(motivo, "motivo");
    }
}
