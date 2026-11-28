package br.com.conciliador.web.infra;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Properties;

/**
 * Gravação de arquivos de dados: atômica (temporário + move, para nunca deixar um arquivo pela metade)
 * e, em sistemas POSIX, legível só pelo dono do processo (pastas 700, arquivos 600).
 */
public final class ArquivosPrivados {

    private ArquivosPrivados() {
    }

    public static void criarPasta(Path pasta) throws IOException {
        if (Files.isDirectory(pasta)) {
            return;
        }
        try {
            Files.createDirectories(pasta.getParent() == null ? pasta : pasta.getParent());
            Files.createDirectory(pasta);
        } catch (FileAlreadyExistsException e) {
            return;
        }
        restringir(pasta, "rwx------");
    }

    public static Properties lerPropriedades(Path arquivo) throws IOException {
        Properties propriedades = new Properties();
        if (Files.isRegularFile(arquivo)) {
            try (Reader entrada = Files.newBufferedReader(arquivo, StandardCharsets.UTF_8)) {
                propriedades.load(entrada);
            }
        }
        return propriedades;
    }

    public static void gravarPropriedades(Path arquivo, Properties propriedades, String comentario) throws IOException {
        criarPasta(arquivo.getParent());
        Path temporario = Files.createTempFile(arquivo.getParent(), "." + arquivo.getFileName(), ".tmp");
        restringir(temporario, "rw-------");
        try (Writer saida = Files.newBufferedWriter(temporario, StandardCharsets.UTF_8)) {
            propriedades.store(saida, comentario);
        }
        Files.move(temporario, arquivo, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    public static void restringir(Path caminho, String permissoes) {
        try {
            Files.setPosixFilePermissions(caminho, PosixFilePermissions.fromString(permissoes));
        } catch (UnsupportedOperationException | IOException e) {
            // Sistema sem permissões POSIX (ex.: Windows): segue com as permissões padrão.
        }
    }
}
