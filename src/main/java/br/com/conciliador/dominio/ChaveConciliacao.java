package br.com.conciliador.dominio;

import br.com.conciliador.validacao.ValidadorConciliacao;

/**
 * Chave de casamento entre cobrança e transação bancária: meio de pagamento + identificador normalizado.
 *
 * @see IdentificadorPagamento regras de normalização por meio de pagamento
 */
public record ChaveConciliacao(MeioPagamento meio, String identificador) {

    public ChaveConciliacao {
        ValidadorConciliacao.validarMeio(meio);
        ValidadorConciliacao.validarTextoObrigatorio(identificador, "identificador");
        identificador = IdentificadorPagamento.normalizar(meio, identificador);
    }
}
