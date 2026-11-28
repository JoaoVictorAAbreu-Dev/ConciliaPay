package br.com.conciliador.dominio;

/**
 * Sentido da divergência de valor entre o recebido e o esperado.
 */
public enum TipoDivergencia {
    PAGO_A_MENOR("pago a menor"),
    PAGO_A_MAIOR("pago a maior");

    private final String descricao;

    TipoDivergencia(String descricao) {
        this.descricao = descricao;
    }

    public String descricao() {
        return descricao;
    }
}
