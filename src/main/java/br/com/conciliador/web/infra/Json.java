package br.com.conciliador.web.infra;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;

/**
 * Serializador JSON mínimo para a API web (evita dependências externas).
 *
 * <p>Aceita {@link Map} (objeto), {@link Collection} (lista), {@link CharSequence}, {@link Number},
 * {@link Boolean}, {@link Enum} e {@code null}. {@link BigDecimal} sai como texto com
 * {@code toPlainString()} para não perder precisão monetária no navegador.</p>
 */
public final class Json {

    private Json() {
    }

    public static String escrever(Object valor) {
        StringBuilder sb = new StringBuilder();
        escrever(valor, sb);
        return sb.toString();
    }

    private static void escrever(Object valor, StringBuilder sb) {
        switch (valor) {
            case null -> sb.append("null");
            case Map<?, ?> mapa -> {
                sb.append('{');
                boolean primeiro = true;
                for (Map.Entry<?, ?> entrada : mapa.entrySet()) {
                    if (!primeiro) {
                        sb.append(',');
                    }
                    primeiro = false;
                    texto(String.valueOf(entrada.getKey()), sb);
                    sb.append(':');
                    escrever(entrada.getValue(), sb);
                }
                sb.append('}');
            }
            case Collection<?> lista -> {
                sb.append('[');
                boolean primeiro = true;
                for (Object item : lista) {
                    if (!primeiro) {
                        sb.append(',');
                    }
                    primeiro = false;
                    escrever(item, sb);
                }
                sb.append(']');
            }
            case BigDecimal decimal -> texto(decimal.toPlainString(), sb);
            case Number numero -> sb.append(numero);
            case Boolean booleano -> sb.append(booleano);
            case Enum<?> constante -> texto(constante.name(), sb);
            default -> texto(valor.toString(), sb);
        }
    }

    private static void texto(String texto, StringBuilder sb) {
        sb.append('"');
        for (int i = 0; i < texto.length(); i++) {
            char c = texto.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                default -> {
                    if (c < 0x20 || c == ' ' || c == ' ') {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
    }
}
