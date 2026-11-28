package br.com.conciliador.arquivo;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

/**
 * Interpretação de datas informadas pelo usuário: {@code aaaa-mm-dd} ou {@code dd/mm/aaaa}.
 * Datas inexistentes (ex.: 31/02) são rejeitadas.
 */
public final class Datas {

    public static final String FORMATOS_ACEITOS = "aaaa-mm-dd ou dd/mm/aaaa";

    private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);

    private Datas() {
    }

    /**
     * @throws DateTimeParseException quando o texto não está em um dos formatos aceitos ou a data não existe
     */
    public static LocalDate interpretar(String texto) {
        String limpo = texto.strip();
        return limpo.contains("/") ? LocalDate.parse(limpo, DATA_BR) : LocalDate.parse(limpo);
    }
}
