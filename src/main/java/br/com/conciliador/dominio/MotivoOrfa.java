package br.com.conciliador.dominio;

/**
 * Por que uma transação do extrato ficou sem cobrança correspondente.
 */
public enum MotivoOrfa {
    /** Existe cobrança com a mesma chave, mas ela já foi quitada por outra transação. */
    PAGAMENTO_DUPLICADO("pagamento duplicado"),
    /** Existe cobrança com o mesmo identificador, mas em outro meio de pagamento (ex.: Pix x Boleto). */
    MEIO_DIVERGENTE("meio de pagamento diferente da cobrança"),
    /** Nenhuma cobrança com este identificador. */
    SEM_COBRANCA("sem cobrança correspondente");

    private final String descricao;

    MotivoOrfa(String descricao) {
        this.descricao = descricao;
    }

    public String descricao() {
        return descricao;
    }
}
