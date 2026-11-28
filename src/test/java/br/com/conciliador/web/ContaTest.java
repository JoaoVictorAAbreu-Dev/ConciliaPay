package br.com.conciliador.web;

import br.com.conciliador.web.conta.LimiteTentativas;
import br.com.conciliador.web.conta.Senhas;
import br.com.conciliador.web.conta.Usuario;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;

import static br.com.conciliador.web.ClienteTeste.SENHA;
import static br.com.conciliador.web.ClienteTeste.form;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContaTest {

    @TempDir
    Path dados;

    private ServidorWeb servidor;
    private ClienteTeste admin;

    @BeforeEach
    void iniciar() throws Exception {
        servidor = new ServidorWeb(new ServidorWeb.Opcoes(0, null, dados, true, false));
        servidor.iniciar();
        admin = ClienteTeste.logado(servidor, "admin@empresa.com", Usuario.Papel.ADMIN);
    }

    @AfterEach
    void parar() {
        servidor.parar();
    }

    @Test
    void semLoginAsRotasRespondem401() throws Exception {
        ClienteTeste anonimo = new ClienteTeste(servidor);

        assertEquals(401, anonimo.get("/api/conciliacoes").statusCode());
        assertEquals(401, anonimo.get("/api/sessao").statusCode());
        assertEquals(401, anonimo.postTexto("/api/arquivos/validar?tipo=cobrancas", "x").statusCode());
    }

    @Test
    void loginDevolveUsuarioECookieProtegido() throws Exception {
        HttpResponse<String> resposta = new ClienteTeste(servidor).entrar("ADMIN@empresa.com ", SENHA);

        assertEquals(200, resposta.statusCode());
        assertTrue(resposta.body().contains("\"email\":\"admin@empresa.com\""), resposta.body());
        assertFalse(resposta.body().contains("pbkdf2"), "o hash da senha não pode sair na API");
        String cookie = resposta.headers().firstValue("Set-Cookie").orElseThrow();
        assertTrue(cookie.contains("HttpOnly"), cookie);
        assertTrue(cookie.contains("SameSite=Strict"), cookie);
        assertTrue(cookie.contains("Secure"), cookie);
    }

    @Test
    void senhaErradaEEmailInexistenteTemAMesmaResposta() throws Exception {
        HttpResponse<String> senhaErrada = new ClienteTeste(servidor).entrar("admin@empresa.com", "outra-senha-qualquer");
        HttpResponse<String> semConta = new ClienteTeste(servidor).entrar("ninguem@empresa.com", "outra-senha-qualquer");

        assertEquals(401, senhaErrada.statusCode());
        assertEquals(senhaErrada.body(), semConta.body());
    }

    @Test
    void bloqueiaDepoisDeCincoSenhasErradas() throws Exception {
        ClienteTeste atacante = new ClienteTeste(servidor);
        for (int i = 0; i < LimiteTentativas.MAXIMO_FALHAS; i++) {
            assertEquals(401, atacante.entrar("admin@empresa.com", "chute-" + i + "-xxxxx").statusCode());
        }

        HttpResponse<String> comSenhaCerta = atacante.entrar("admin@empresa.com", SENHA);

        assertEquals(429, comSenhaCerta.statusCode());
        assertTrue(comSenhaCerta.body().contains("Tente de novo em 15 minutos"), comSenhaCerta.body());
    }

    @Test
    void sairInvalidaASessao() throws Exception {
        String token = admin.token();
        assertEquals(204, admin.delete("/api/sessao").statusCode());

        ClienteTeste reaproveitando = new ClienteTeste(servidor);
        reaproveitando.usarToken(token);
        assertEquals(401, reaproveitando.get("/api/conciliacoes").statusCode());
    }

    @Test
    void origemDeOutroSiteERecusada() throws Exception {
        HttpResponse<String> resposta = admin.comOrigem("https://site-malicioso.example")
                .post("/api/conciliacoes", form("cobrancas", "x", "extrato", "y"));

        assertEquals(403, resposta.statusCode());
    }

    @Test
    void origemDoProprioServidorEAceita() throws Exception {
        HttpResponse<String> resposta = admin.comOrigem("http://localhost:" + servidor.porta())
                .post("/api/sessao/senha", form("senhaAtual", SENHA, "novaSenha", "nova-senha-segura"));

        assertEquals(204, resposta.statusCode(), resposta.body());
    }

    @Test
    void operadorNaoAdministraUsuarios() throws Exception {
        ClienteTeste operador = ClienteTeste.logado(servidor, "op@empresa.com", Usuario.Papel.OPERADOR);

        assertEquals(403, operador.get("/api/usuarios").statusCode());
        assertEquals(403, operador.post("/api/usuarios", form("email", "x@empresa.com", "nome", "X", "senha", SENHA)).statusCode());
    }

    @Test
    void adminCriaUsuarioQueConsegueEntrar() throws Exception {
        HttpResponse<String> criado = admin.post("/api/usuarios",
                form("email", "Bia@Empresa.com", "nome", "Bia", "papel", "OPERADOR", "senha", "senha-inicial-123"));

        assertEquals(201, criado.statusCode(), criado.body());
        assertTrue(admin.get("/api/usuarios").body().contains("bia@empresa.com"));
        assertEquals(200, new ClienteTeste(servidor).entrar("bia@empresa.com", "senha-inicial-123").statusCode());
    }

    @Test
    void senhaCurtaEEmailRepetidoSaoRecusados() throws Exception {
        assertEquals(400, admin.post("/api/usuarios", form("email", "c@empresa.com", "nome", "C", "senha", "curta")).statusCode());
        assertEquals(400, admin.post("/api/usuarios", form("email", "admin@empresa.com", "nome", "D", "senha", SENHA)).statusCode());
    }

    @Test
    void desativarDerrubaSessoesEImpedeLogin() throws Exception {
        ClienteTeste operador = ClienteTeste.logado(servidor, "op@empresa.com", Usuario.Papel.OPERADOR);
        String id = servidor.usuarios().porEmail("op@empresa.com").orElseThrow().id();

        assertEquals(200, admin.patch("/api/usuarios/" + id, form("ativo", "false")).statusCode());

        assertEquals(401, operador.get("/api/conciliacoes").statusCode());
        assertEquals(401, new ClienteTeste(servidor).entrar("op@empresa.com", SENHA).statusCode());
    }

    @Test
    void senhaRedefinidaForaDaTelaTambemDerrubaSessoes() throws Exception {
        // Ex.: "usuarios redefinir-senha" pelo terminal com o servidor no ar.
        ClienteTeste operador = ClienteTeste.logado(servidor, "op@empresa.com", Usuario.Papel.OPERADOR);
        Usuario op = servidor.usuarios().porEmail("op@empresa.com").orElseThrow();

        servidor.usuarios().atualizar(op.comHash(Senhas.gerarHash("senha-nova-do-terminal")));

        assertEquals(401, operador.get("/api/conciliacoes").statusCode());
    }

    @Test
    void valorDeAtivoInvalidoNaoDesativaNinguem() throws Exception {
        ClienteTeste.logado(servidor, "op@empresa.com", Usuario.Papel.OPERADOR);
        String id = servidor.usuarios().porEmail("op@empresa.com").orElseThrow().id();

        assertEquals(400, admin.patch("/api/usuarios/" + id, form("ativo", "sim")).statusCode());
        assertTrue(servidor.usuarios().porId(id).orElseThrow().ativo());
    }

    @Test
    void adminNaoDesativaAPropriaConta() throws Exception {
        String id = servidor.usuarios().porEmail("admin@empresa.com").orElseThrow().id();

        HttpResponse<String> resposta = admin.patch("/api/usuarios/" + id, form("ativo", "false"));

        assertEquals(400, resposta.statusCode());
    }

    @Test
    void naoDeixaOSistemaSemAdministrador() {
        Usuario unico = servidor.usuarios().porEmail("admin@empresa.com").orElseThrow();

        IllegalArgumentException erro = org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> servidor.usuarios().atualizar(unico.comPapel(Usuario.Papel.OPERADOR)));
        assertTrue(erro.getMessage().contains("administrador"));
    }

    @Test
    void trocarSenhaExigeASenhaAtualEDerrubaOutrasSessoes() throws Exception {
        ClienteTeste outroNavegador = ClienteTeste.logado(servidor, "admin@empresa.com", Usuario.Papel.ADMIN);

        assertEquals(400, admin.post("/api/sessao/senha", form("senhaAtual", "errada-errada", "novaSenha", "nova-senha-123")).statusCode());
        assertEquals(204, admin.post("/api/sessao/senha", form("senhaAtual", SENHA, "novaSenha", "nova-senha-123")).statusCode());

        assertEquals(200, admin.get("/api/sessao").statusCode(), "a sessão que trocou a senha continua");
        assertEquals(401, outroNavegador.get("/api/sessao").statusCode());
        assertEquals(401, new ClienteTeste(servidor).entrar("admin@empresa.com", SENHA).statusCode());
        assertEquals(200, new ClienteTeste(servidor).entrar("admin@empresa.com", "nova-senha-123").statusCode());
    }

    @Test
    void usuariosEAuditoriaFicamEmDisco() throws Exception {
        admin.post("/api/usuarios", form("email", "bia@empresa.com", "nome", "Bia", "senha", "senha-inicial-123"));
        new ClienteTeste(servidor).entrar("bia@empresa.com", "senha-errada-xx");

        String usuarios = Files.readString(dados.resolve("usuarios.properties"));
        assertTrue(usuarios.contains("bia@empresa.com"));
        assertFalse(usuarios.contains("senha-inicial-123"), "a senha não pode ser gravada em texto puro");

        String auditoria = Files.readString(dados.resolve("auditoria.log"));
        assertTrue(auditoria.contains("\tLOGIN\t"), auditoria);
        assertTrue(auditoria.contains("\tUSUARIO_CRIADO\tbia@empresa.com"), auditoria);
        assertTrue(auditoria.contains("bia@empresa.com\t127.0.0.1\tLOGIN_FALHA"), auditoria);

        servidor.parar();
        servidor = new ServidorWeb(new ServidorWeb.Opcoes(0, null, dados, true, false));
        servidor.iniciar();
        assertNotNull(servidor.usuarios().porEmail("bia@empresa.com").orElse(null));
    }
}
