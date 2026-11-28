package br.com.conciliador.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdminUsuariosTest {

    static {
        Senhas.iteracoes = 1_000;
    }

    @TempDir
    Path dados;

    private final ByteArrayOutputStream saida = new ByteArrayOutputStream();
    private final ByteArrayOutputStream erros = new ByteArrayOutputStream();

    private int rodar(List<String> senhasDigitadas, String... args) {
        Deque<String> fila = new ArrayDeque<>(senhasDigitadas);
        AdminUsuarios admin = new AdminUsuarios(
                new RepositorioUsuarios(dados.resolve("usuarios.properties")),
                prompt -> fila.pollFirst(),
                new PrintStream(saida, true, StandardCharsets.UTF_8),
                new PrintStream(erros, true, StandardCharsets.UTF_8));
        return admin.executar(args);
    }

    @Test
    void criaOPrimeiroAdministrador() {
        int codigo = rodar(List.of("senha-forte-123", "senha-forte-123"),
                "criar", "--email", "Ana@Empresa.com", "--nome", "Ana Souza", "--admin");

        assertEquals(0, codigo, erros.toString());
        Usuario ana = new RepositorioUsuarios(dados.resolve("usuarios.properties")).porEmail("ana@empresa.com").orElseThrow();
        assertTrue(ana.admin());
        assertTrue(Senhas.confere("senha-forte-123", ana.hashSenha()));
    }

    @Test
    void recusaSenhasDiferentesOuCurtas() {
        assertEquals(1, rodar(List.of("senha-forte-123", "outra-senha-123"), "criar", "--email", "a@e.com", "--nome", "A"));
        assertEquals(1, rodar(List.of("curta"), "criar", "--email", "a@e.com", "--nome", "A"));
        assertTrue(new RepositorioUsuarios(dados.resolve("usuarios.properties")).vazio());
    }

    @Test
    void semTerminalExplicaComoFazer() {
        assertEquals(1, rodar(List.of(), "criar", "--email", "a@e.com", "--nome", "A"));
        assertTrue(erros.toString().contains("terminal"), erros.toString());
    }

    @Test
    void listaEDesativa() {
        rodar(List.of("senha-forte-123", "senha-forte-123"), "criar", "--email", "a@e.com", "--nome", "Admin", "--admin");
        rodar(List.of("senha-forte-123", "senha-forte-123"), "criar", "--email", "b@e.com", "--nome", "Bia");

        assertEquals(0, rodar(List.of(), "desativar", "--email", "b@e.com"));
        assertEquals(0, rodar(List.of(), "listar"));

        assertTrue(saida.toString().contains("b@e.com"), saida.toString());
        assertTrue(saida.toString().contains("desativado"), saida.toString());
        assertFalse(saida.toString().contains("pbkdf2"));
    }

    @Test
    void comandoDesconhecidoMostraUso() {
        assertEquals(2, rodar(List.of(), "apagar-tudo"));
        assertTrue(erros.toString().contains("Uso:"));
    }
}
