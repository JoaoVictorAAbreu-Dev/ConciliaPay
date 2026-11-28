package br.com.conciliador.dominio;

import br.com.conciliador.validacao.ValidadorConciliacao;

/**
 * Cobrança quitada por uma transação de mesma chave, com valor igual ou dentro da tolerância configurada.
 */
public record Conciliada(Cobranca cobranca, Transacao transacao) implements Casamento {

    public Conciliada {
        ValidadorConciliacao.validarObrigatorio(cobranca, "cobranca");
        ValidadorConciliacao.validarObrigatorio(transacao, "transacao");
        ValidadorConciliacao.validarMesmaChave(cobranca.chave(), transacao.chave());
    }

    /** Verdadeiro quando o valor não é idêntico e só foi aceito pela tolerância. */
    public boolean dentroDaTolerancia() {
        return diferenca().signum() != 0;
    }
}
