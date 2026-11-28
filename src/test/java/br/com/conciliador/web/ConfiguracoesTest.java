package br.com.conciliador.web;

import br.com.conciliador.web.conta.Usuario;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static br.com.conciliador.web.ClienteTeste.form;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfiguracoesTest {

    @TempDir
    Path dados;

    private ServidorWeb servidor;

    @BeforeEach
    void iniciar() throws Exception {
        servidor = new ServidorWeb(new ServidorWeb.Opcoes(0, null, dados, true, false));
        servidor.iniciar();
    }

    @AfterEach
    void parar() {
        servidor.parar();
    }

    @Test
    void toleranciaPadraoComecaEmZero() throws Exception {
        ClienteTeste operador = ClienteTeste.logado(servidor, "op@empresa.com", Usuario.Papel.OPERADOR);

        assertEquals("{\"toleranciaPadrao\":\"0.00\"}", operador.get("/api/configuracoes").body());
    }

    @Test
    void adminAlteraEOValorSobreviveAoReinicio() throws Exception {
        ClienteTeste admin = ClienteTeste.logado(servidor, "admin@empresa.com", Usuario.Papel.ADMIN);

        var resposta = admin.post("/api/configuracoes", form("toleranciaPadrao", "0,05"));
        assertEquals(405, resposta.statusCode(), "só PUT altera");

        resposta = putConfiguracao(admin, "0,05");
        assertEquals(200, resposta.statusCode(), resposta.body());
        assertEquals("{\"toleranciaPadrao\":\"0.05\"}", resposta.body());
        assertTrue(Files.readString(dados.resolve("auditoria.log")).contains("CONFIGURACAO_ALTERADA\ttoleranciaPadrao=0.05"));

        servidor.parar();
        servidor = new ServidorWeb(new ServidorWeb.Opcoes(0, null, dados, true, false));
        servidor.iniciar();
        ClienteTeste depois = ClienteTeste.logado(servidor, "admin@empresa.com", Usuario.Papel.ADMIN);
        assertEquals("{\"toleranciaPadrao\":\"0.05\"}", depois.get("/api/configuracoes").body());
    }

    @Test
    void operadorNaoAltera() throws Exception {
        ClienteTeste operador = ClienteTeste.logado(servidor, "op@empresa.com", Usuario.Papel.OPERADOR);

        assertEquals(403, putConfiguracao(operador, "1").statusCode());
    }

    @Test
    void valorInvalidoERecusado() throws Exception {
        ClienteTeste admin = ClienteTeste.logado(servidor, "admin@empresa.com", Usuario.Papel.ADMIN);

        assertEquals(400, putConfiguracao(admin, "-0,01").statusCode());
        assertEquals(400, putConfiguracao(admin, "abc").statusCode());
        assertEquals(400, putConfiguracao(admin, "0,001").statusCode());
    }

    private static java.net.http.HttpResponse<String> putConfiguracao(ClienteTeste cliente, String valor) throws Exception {
        return cliente.put("/api/configuracoes", form("toleranciaPadrao", valor));
    }
}
