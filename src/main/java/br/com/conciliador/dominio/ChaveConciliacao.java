package br.com.conciliador.dominio;

import br.com.conciliador.validacao.ValidadorConciliacao;

/**
 * Chave exata de casamento entre cobrança e transação bancária.
 */
public record ChaveConciliacao(MeioPagamento meio, String identificador) {

    public ChaveConciliacao {
        ValidadorConciliacao.validarMeio(meio);
        ValidadorConciliacao.validarTextoObrigatorio(identificador, "identificador");
    }
}
