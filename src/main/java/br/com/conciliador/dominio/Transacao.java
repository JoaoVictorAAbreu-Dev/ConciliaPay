package br.com.conciliador.dominio;

import br.com.conciliador.validacao.ValidadorConciliacao;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Representa uma transação recebida no extrato bancário.
 */
public record Transacao(
        String id,
        BigDecimal valor,
        MeioPagamento meio,
        LocalDate dataPagamento,
        String identificador
) {

    public Transacao {
        ValidadorConciliacao.validarRegistroFinanceiro(
                id,
                valor,
                meio,
                dataPagamento,
                "dataPagamento",
                identificador
        );
    }

    public ChaveConciliacao chave() {
        return new ChaveConciliacao(meio, identificador);
    }
}
