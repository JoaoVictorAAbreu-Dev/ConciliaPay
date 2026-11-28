package br.com.conciliador.dominio;

/**
 * Faixa de inadimplência de uma cobrança pendente, pelos dias corridos desde o vencimento.
 * Vencer hoje ainda é {@link #A_VENCER}; o atraso começa no dia seguinte ao vencimento.
 */
public enum FaixaVencimento {
    A_VENCER("a vencer", 0, 0),
    ATE_30_DIAS("1 a 30 dias", 1, 30),
    DE_31_A_60_DIAS("31 a 60 dias", 31, 60),
    DE_61_A_90_DIAS("61 a 90 dias", 61, 90),
    ACIMA_DE_90_DIAS("mais de 90 dias", 91, Long.MAX_VALUE);

    private final String descricao;
    private final long diasMinimo;
    private final long diasMaximo;

    FaixaVencimento(String descricao, long diasMinimo, long diasMaximo) {
        this.descricao = descricao;
        this.diasMinimo = diasMinimo;
        this.diasMaximo = diasMaximo;
    }

    public static FaixaVencimento de(long diasVencida) {
        for (FaixaVencimento faixa : values()) {
            if (diasVencida >= faixa.diasMinimo && diasVencida <= faixa.diasMaximo) {
                return faixa;
            }
        }
        throw new IllegalArgumentException("Dias vencida não pode ser negativo: " + diasVencida);
    }

    public String descricao() {
        return descricao;
    }

    public boolean vencida() {
        return this != A_VENCER;
    }
}
