package br.com.conciliador.web;

import br.com.conciliador.web.conta.RepositorioUsuarios;
import br.com.conciliador.web.conta.RotasConta;
import br.com.conciliador.web.conta.Senhas;
import br.com.conciliador.web.conta.Usuario;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Cliente HTTP dos testes da API. Guarda o cookie de sessão à mão, porque o {@code CookieManager}
 * do JDK não reenvia cookies {@code Secure} por HTTP.
 */
final class ClienteTeste {

    static final String SENHA = "senha-de-teste-123";

    private final HttpClient http = HttpClient.newHttpClient();
    private final ServidorWeb servidor;
    private String token;
    private String origem;

    ClienteTeste(ServidorWeb servidor) {
        this.servidor = servidor;
    }

    /** Cria (se preciso) um usuário e entra com ele. */
    static ClienteTeste logado(ServidorWeb servidor, String email, Usuario.Papel papel) throws Exception {
        RepositorioUsuarios usuarios = servidor.usuarios();
        if (usuarios.porEmail(email).isEmpty()) {
            usuarios.criar(email, "Usuária " + email.substring(0, email.indexOf('@')), papel, SENHA);
        }
        ClienteTeste cliente = new ClienteTeste(servidor);
        HttpResponse<String> resposta = cliente.entrar(email, SENHA);
        if (resposta.statusCode() != 200) {
            throw new AssertionError("login falhou: " + resposta.body());
        }
        return cliente;
    }

    HttpResponse<String> entrar(String email, String senha) throws Exception {
        HttpResponse<String> resposta = post("/api/sessao", form("email", email, "senha", senha));
        resposta.headers().firstValue("Set-Cookie").ifPresent(cookie -> {
            String valor = cookie.substring(cookie.indexOf('=') + 1, cookie.indexOf(';'));
            token = valor.isEmpty() ? null : valor;
        });
        return resposta;
    }

    ClienteTeste comOrigem(String origem) {
        this.origem = origem;
        return this;
    }

    String token() {
        return token;
    }

    void usarToken(String token) {
        this.token = token;
    }

    HttpResponse<String> get(String caminho) throws Exception {
        return enviar(base(caminho).GET());
    }

    HttpResponse<String> delete(String caminho) throws Exception {
        return enviar(base(caminho).DELETE());
    }

    HttpResponse<String> post(String caminho, String formulario) throws Exception {
        return enviar(base(caminho).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(formulario)));
    }

    HttpResponse<String> postTexto(String caminho, String texto) throws Exception {
        return enviar(base(caminho).header("Content-Type", "text/csv")
                .POST(HttpRequest.BodyPublishers.ofString(texto, StandardCharsets.UTF_8)));
    }

    HttpResponse<String> put(String caminho, String formulario) throws Exception {
        return enviar(base(caminho).header("Content-Type", "application/x-www-form-urlencoded")
                .PUT(HttpRequest.BodyPublishers.ofString(formulario)));
    }

    HttpResponse<String> patch(String caminho, String formulario) throws Exception {
        return enviar(base(caminho).header("Content-Type", "application/x-www-form-urlencoded")
                .method("PATCH", HttpRequest.BodyPublishers.ofString(formulario)));
    }

    static String form(String... chavesEValores) {
        Map<String, String> campos = new LinkedHashMap<>();
        for (int i = 0; i < chavesEValores.length; i += 2) {
            campos.put(chavesEValores[i], chavesEValores[i + 1]);
        }
        return campos.entrySet().stream()
                .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "="
                        + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }

    /** Extrai o valor de um campo de texto simples do JSON (suficiente para os testes). */
    static String campo(String json, String nome) {
        String chave = "\"" + nome + "\":\"";
        int inicio = json.indexOf(chave) + chave.length();
        return json.substring(inicio, json.indexOf('"', inicio));
    }

    private HttpRequest.Builder base(String caminho) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + servidor.porta() + caminho));
        if (token != null) {
            builder.header("Cookie", RotasConta.COOKIE + "=" + token);
        }
        if (origem != null) {
            builder.header("Origin", origem);
        }
        return builder;
    }

    private HttpResponse<String> enviar(HttpRequest.Builder builder) throws Exception {
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }
}
