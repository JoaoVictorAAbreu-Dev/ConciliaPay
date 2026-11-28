package br.com.conciliador.web.infra;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FonteEstaticaTest {

    @TempDir
    Path raiz;

    @Test
    void caminhoSeguroAceitaArquivosComuns() {
        assertTrue(FonteEstatica.caminhoSeguro("index.html"));
        assertTrue(FonteEstatica.caminhoSeguro("assets/index-abc.js"));
    }

    @Test
    void caminhoSeguroRecusaTentativasDeSairDaPasta() {
        assertFalse(FonteEstatica.caminhoSeguro("../segredo.txt"));
        assertFalse(FonteEstatica.caminhoSeguro("assets/../../x.js"));
        assertFalse(FonteEstatica.caminhoSeguro("./index.html"));
        assertFalse(FonteEstatica.caminhoSeguro("assets//x.js"));
        assertFalse(FonteEstatica.caminhoSeguro("assets\\x.js"));
        assertFalse(FonteEstatica.caminhoSeguro("assets"));
        assertFalse(FonteEstatica.caminhoSeguro(""));
    }

    @Test
    void pastaLeArquivoEIgnoraOQueEstaFora() throws Exception {
        Path web = Files.createDirectories(raiz.resolve("web"));
        Files.writeString(web.resolve("index.html"), "app");
        Files.writeString(raiz.resolve("segredo.txt"), "segredo");
        FonteEstatica fonte = FonteEstatica.pasta(web);

        assertArrayEquals("app".getBytes(), fonte.ler("index.html"));
        assertNull(fonte.ler("../segredo.txt"));
        assertNull(fonte.ler("nao-existe.js"));
    }
}
