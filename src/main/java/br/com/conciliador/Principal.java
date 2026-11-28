package br.com.conciliador;

import br.com.conciliador.web.conta.AdminUsuarios;

import br.com.conciliador.cli.ConciliaPayCli;
import br.com.conciliador.web.ServidorWeb;

import java.util.Arrays;

/**
 * Ponto de entrada do jar.
 *
 * <ul>
 *     <li>{@code java -jar app.jar servidor [pasta-do-frontend]}: sobe a interface web;</li>
 *     <li>{@code java -jar app.jar usuarios ...}: administra as contas da interface web;</li>
 *     <li>qualquer outra coisa segue para a linha de comando de conciliação ({@link ConciliaPayCli}).</li>
 * </ul>
 */
public final class Principal {

    private Principal() {
    }

    public static void main(String[] args) throws Exception {
        String comando = args.length > 0 ? args[0] : "";
        String[] resto = args.length > 0 ? Arrays.copyOfRange(args, 1, args.length) : args;
        switch (comando) {
            case "servidor" -> ServidorWeb.main(resto);
            case "usuarios" -> AdminUsuarios.main(resto);
            default -> ConciliaPayCli.main(args);
        }
    }
}
