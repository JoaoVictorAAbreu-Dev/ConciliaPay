package br.com.conciliador.dominio;

import br.com.conciliador.validacao.ValidadorConciliacao;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Cobrança interna ainda sem transação correspondente no extrato.
 * A situação de vencimento depende de uma data de referência (normalmente a data do extrato ou hoje).
 */
public record Pendente(Cobranca cobranca) {

    public Pendente {
        ValidadorConciliacao.validarObrigatorio(cobranca, "cobranca");
    }

    /** Dias corridos desde o vencimento até {@code referencia}; zero se ainda não venceu. */
    public long diasVencida(LocalDate referencia) {
        ValidadorConciliacao.validarData(referencia, "referencia");
        return Math.max(0, ChronoUnit.DAYS.between(cobranca.dataVencimento(), referencia));
    }

    /** Dias que faltam para o vencimento; zero se vence hoje ou já venceu. */
    public long diasParaVencer(LocalDate referencia) {
        ValidadorConciliacao.validarData(referencia, "referencia");
        return Math.max(0, ChronoUnit.DAYS.between(referencia, cobranca.dataVencimento()));
    }

    public boolean vencida(LocalDate referencia) {
        return diasVencida(referencia) > 0;
    }

    public FaixaVencimento faixa(LocalDate referencia) {
        return FaixaVencimento.de(diasVencida(referencia));
    }
}
