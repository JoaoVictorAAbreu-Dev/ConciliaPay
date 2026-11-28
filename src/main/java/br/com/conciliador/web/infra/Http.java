package br.com.conciliador.web.infra;

import com.sun.net.httpserver.HttpExchange;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Utilitários HTTP compartilhados pelas rotas do {@link ServidorWeb}. */
public final class Http {

    private Http() {
    }

    /** Erro de requisição com o status HTTP correspondente; vira {@code {"erro":{"mensagem":...}}}. */
    public static final class Erro extends RuntimeException {
        public final int status;

        public Erro(int status, String mensagem) {
            super(mensagem);
            this.status = status;
        }
    }

    public static void exigirMetodo(HttpExchange troca, String... permitidos) {
        String metodo = troca.getRequestMethod();
        if (!List.of(permitidos).contains(metodo)) {
            throw new Erro(405, "Método " + metodo + " não permitido.");
        }
    }

    public static byte[] lerCorpo(HttpExchange troca, int limite) throws IOException {
        try (InputStream entrada = troca.getRequestBody()) {
            ByteArrayOutputStream saida = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int lidos;
            while ((lidos = entrada.read(buffer)) != -1) {
                if (saida.size() + lidos > limite) {
                    throw new Erro(413, "Arquivo maior que 10 MB.");
                }
                saida.write(buffer, 0, lidos);
            }
            return saida.toByteArray();
        }
    }

    /** Corpo {@code application/x-www-form-urlencoded}. */
    public static Map<String, String> formulario(HttpExchange troca, int limite) throws IOException {
        return decodificarFormulario(new String(lerCorpo(troca, limite), StandardCharsets.US_ASCII));
    }

    public static Map<String, String> decodificarFormulario(String bruto) {
        Map<String, String> campos = new HashMap<>();
        if (bruto == null || bruto.isEmpty()) {
            return campos;
        }
        for (String par : bruto.split("&")) {
            int igual = par.indexOf('=');
            String chave = igual < 0 ? par : par.substring(0, igual);
            String valor = igual < 0 ? "" : par.substring(igual + 1);
            try {
                campos.put(URLDecoder.decode(chave, StandardCharsets.UTF_8), URLDecoder.decode(valor, StandardCharsets.UTF_8));
            } catch (IllegalArgumentException e) {
                throw new Erro(400, "Formulário mal formado.");
            }
        }
        return campos;
    }

    public static String obrigatorio(Map<String, String> campos, String nome) {
        String valor = campos.get(nome);
        if (valor == null || valor.isBlank()) {
            throw new Erro(400, "Campo '" + nome + "' é obrigatório.");
        }
        return valor;
    }

    public static Optional<String> cookie(HttpExchange troca, String nome) {
        for (String cabecalho : troca.getRequestHeaders().getOrDefault("Cookie", List.of())) {
            for (String par : cabecalho.split(";")) {
                int igual = par.indexOf('=');
                if (igual > 0 && par.substring(0, igual).strip().equals(nome)) {
                    return Optional.of(par.substring(igual + 1).strip());
                }
            }
        }
        return Optional.empty();
    }

    public static void responderJson(HttpExchange troca, int status, Object corpo) throws IOException {
        responder(troca, status, "application/json; charset=utf-8", Json.escrever(corpo).getBytes(StandardCharsets.UTF_8));
    }

    public static void responderVazio(HttpExchange troca) throws IOException {
        troca.sendResponseHeaders(204, -1);
    }

    public static void responder(HttpExchange troca, int status, String tipo, byte[] corpo) throws IOException {
        troca.getResponseHeaders().set("Content-Type", tipo);
        troca.sendResponseHeaders(status, corpo.length == 0 ? -1 : corpo.length);
        try (OutputStream saida = troca.getResponseBody()) {
            saida.write(corpo);
        }
    }
}
