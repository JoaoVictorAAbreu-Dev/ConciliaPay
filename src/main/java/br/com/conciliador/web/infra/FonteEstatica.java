package br.com.conciliador.web.infra;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * De onde vêm os arquivos do frontend compilado: uma pasta no disco (desenvolvimento) ou a pasta
 * {@code web/} dentro do jar (produção).
 */
public interface FonteEstatica {

    /**
     * @param relativo caminho sem a barra inicial, ex.: {@code assets/index.js}
     * @return o conteúdo, ou {@code null} se não existir ou se o caminho tentar sair da pasta
     */
    public byte[] ler(String relativo) throws IOException;

    /** Descrição para o log de inicialização. */
    public String descricao();

    public static FonteEstatica pasta(Path diretorio) {
        Path raiz = diretorio.toAbsolutePath().normalize();
        return new FonteEstatica() {
            @Override
            public byte[] ler(String relativo) throws IOException {
                Path arquivo = raiz.resolve(relativo).normalize();
                return arquivo.startsWith(raiz) && Files.isRegularFile(arquivo) ? Files.readAllBytes(arquivo) : null;
            }

            @Override
            public String descricao() {
                return raiz.toString();
            }
        };
    }

    /** Arquivos em {@code /web/} no classpath; {@code null} se o jar foi gerado sem o frontend. */
    public static FonteEstatica classpath() {
        if (FonteEstatica.class.getResource("/web/index.html") == null) {
            return null;
        }
        return new FonteEstatica() {
            @Override
            public byte[] ler(String relativo) throws IOException {
                if (!caminhoSeguro(relativo)) {
                    return null;
                }
                try (InputStream entrada = FonteEstatica.class.getResourceAsStream("/web/" + relativo)) {
                    return entrada == null ? null : entrada.readAllBytes();
                }
            }

            @Override
            public String descricao() {
                return "frontend embutido no jar";
            }
        };
    }

    /**
     * Só nomes de arquivo comuns: sem {@code ..}, {@code .}, barras invertidas ou segmentos vazios, e com
     * extensão no último segmento (evita listar pastas, que alguns class loaders devolvem como texto).
     */
    public static boolean caminhoSeguro(String relativo) {
        if (relativo.isEmpty() || relativo.contains("\\") || relativo.indexOf('\0') >= 0) {
            return false;
        }
        String[] segmentos = relativo.split("/", -1);
        for (String segmento : segmentos) {
            if (segmento.isEmpty() || segmento.equals(".") || segmento.equals("..")) {
                return false;
            }
        }
        return segmentos[segmentos.length - 1].contains(".");
    }
}
