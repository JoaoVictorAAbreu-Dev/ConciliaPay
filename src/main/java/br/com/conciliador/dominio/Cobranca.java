package br.com.conciliador.dominio;

import br.com.conciliador.validacao.ValidadorConciliacao;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Representa uma cobrança interna aguardando pagamento.
 */
public record Cobranca(
        String id,
        BigDecimal valor,
        MeioPagamento meio,
        LocalDate dataVencimento,
        String identificador
) {

    public Cobranca {
        ValidadorConciliacao.validarRegistroFinanceiro(
                id,
                valor,
                meio,
                dataVencimento,
                "dataVencimento",
                identificador
        );
    }

    public ChaveConciliacao chave() {
        return new ChaveConciliacao(meio, identificador);
    }
}
