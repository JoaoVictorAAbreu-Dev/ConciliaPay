package br.com.conciliador.validacao;

/**
 * Exceção lançada quando entradas do domínio ou da conciliação violam regras de validação.
 */
public class ValidacaoConciliacaoException extends RuntimeException {

    public ValidacaoConciliacaoException(String mensagem) {
        super(mensagem);
    }
}
