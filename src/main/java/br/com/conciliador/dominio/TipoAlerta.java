package br.com.conciliador.dominio;

/**
 * Categorias de {@link Alerta}.
 */
public enum TipoAlerta {
    /** Dígitos verificadores do boleto não conferem: provável erro de digitação. */
    BOLETO_DIGITO_INVALIDO,
    /** Valor embutido no código do boleto difere do valor da cobrança. */
    BOLETO_VALOR_DIVERGENTE,
    /** Vencimento embutido no código do boleto difere do vencimento da cobrança. */
    BOLETO_VENCIMENTO_DIVERGENTE
}
