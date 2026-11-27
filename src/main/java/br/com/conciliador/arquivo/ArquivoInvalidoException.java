package br.com.conciliador.arquivo;

/**
 * Exceção lançada quando um arquivo de entrada não pode ser interpretado.
 * A mensagem sempre indica a origem e, quando aplicável, a linha do problema.
 */
public class ArquivoInvalidoException extends RuntimeException {

    private final String origem;
    private final int linha;

    public ArquivoInvalidoException(String origem, int linha, String mensagem) {
        super(origem + ", linha " + linha + ": " + mensagem);
        this.origem = origem;
        this.linha = linha;
    }

    public String origem() {
        return origem;
    }

    public int linha() {
        return linha;
    }
}
