package br.com.conciliador.web.conta;

import br.com.conciliador.web.infra.ArquivosPrivados;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.regex.Pattern;

/**
 * Contas da interface web, guardadas em {@code usuarios.properties} (ou só em memória, sem arquivo).
 *
 * <p>Se o arquivo mudar por fora (ex.: {@code java -jar app.jar usuarios criar} com o servidor rodando),
 * ele é relido na próxima consulta.</p>
 */
public final class RepositorioUsuarios {

    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private final Path arquivo;
    private final Map<String, Usuario> porId = new LinkedHashMap<>();
    private FileTime versaoLida;

    /** @param arquivo {@code usuarios.properties}, ou {@code null} para manter só em memória */
    public RepositorioUsuarios(Path arquivo) {
        this.arquivo = arquivo;
        recarregarSeMudou();
    }

    public synchronized List<Usuario> listar() {
        recarregarSeMudou();
        return new ArrayList<>(porId.values());
    }

    public synchronized Optional<Usuario> porId(String id) {
        recarregarSeMudou();
        return Optional.ofNullable(porId.get(id));
    }

    public synchronized Optional<Usuario> porEmail(String email) {
        recarregarSeMudou();
        String normalizado = normalizarEmail(email);
        return porId.values().stream().filter(u -> u.email().equals(normalizado)).findFirst();
    }

    public synchronized boolean vazio() {
        recarregarSeMudou();
        return porId.isEmpty();
    }

    /** @throws IllegalArgumentException com mensagem para o usuário, se algum dado for inválido */
    public synchronized Usuario criar(String email, String nome, Usuario.Papel papel, String senha) {
        recarregarSeMudou();
        String emailNormalizado = normalizarEmail(email);
        if (!EMAIL.matcher(emailNormalizado).matches()) {
            throw new IllegalArgumentException("E-mail inválido.");
        }
        if (porEmail(emailNormalizado).isPresent()) {
            throw new IllegalArgumentException("Já existe um usuário com o e-mail " + emailNormalizado + ".");
        }
        String nomeLimpo = validarNome(nome);
        String problema = Senhas.problemaNaNovaSenha(senha);
        if (problema != null) {
            throw new IllegalArgumentException(problema);
        }
        String id;
        do {
            byte[] bytes = new byte[4];
            ALEATORIO.nextBytes(bytes);
            id = HexFormat.of().formatHex(bytes);
        } while (porId.containsKey(id));
        Usuario usuario = new Usuario(id, emailNormalizado, nomeLimpo, papel, true, Senhas.gerarHash(senha));
        porId.put(id, usuario);
        gravar();
        return usuario;
    }

    /**
     * Substitui um usuário existente.
     *
     * @throws IllegalArgumentException se a mudança deixaria o sistema sem nenhum administrador ativo
     */
    public synchronized void atualizar(Usuario usuario) {
        recarregarSeMudou();
        Usuario anterior = porId.get(usuario.id());
        if (anterior == null) {
            throw new IllegalArgumentException("Usuário não encontrado.");
        }
        validarNome(usuario.nome());
        boolean deixaDeSerAdminAtivo = anterior.admin() && anterior.ativo() && !(usuario.admin() && usuario.ativo());
        if (deixaDeSerAdminAtivo && adminsAtivos() == 1) {
            throw new IllegalArgumentException("É preciso manter pelo menos um administrador ativo.");
        }
        porId.put(usuario.id(), usuario);
        gravar();
    }

    public static String normalizarEmail(String email) {
        return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    }

    private static String validarNome(String nome) {
        String limpo = nome == null ? "" : nome.strip();
        if (limpo.isEmpty() || limpo.length() > 80 || limpo.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Informe um nome com até 80 caracteres.");
        }
        return limpo;
    }

    private long adminsAtivos() {
        return porId.values().stream().filter(u -> u.admin() && u.ativo()).count();
    }

    private void recarregarSeMudou() {
        if (arquivo == null) {
            return;
        }
        try {
            FileTime versao = Files.exists(arquivo) ? Files.getLastModifiedTime(arquivo) : null;
            if (versao != null && versao.equals(versaoLida)) {
                return;
            }
            Properties props = ArquivosPrivados.lerPropriedades(arquivo);
            porId.clear();
            for (String id : props.getProperty("usuarios", "").split(",")) {
                if (id.isBlank()) {
                    continue;
                }
                String prefixo = "usuario." + id + ".";
                porId.put(id, new Usuario(
                        id,
                        props.getProperty(prefixo + "email"),
                        props.getProperty(prefixo + "nome"),
                        Usuario.Papel.valueOf(props.getProperty(prefixo + "papel")),
                        Boolean.parseBoolean(props.getProperty(prefixo + "ativo")),
                        props.getProperty(prefixo + "senha")));
            }
            versaoLida = versao;
        } catch (IOException e) {
            throw new UncheckedIOException("Não foi possível ler " + arquivo + ".", e);
        }
    }

    private void gravar() {
        if (arquivo == null) {
            return;
        }
        Properties props = new Properties();
        props.setProperty("usuarios", String.join(",", porId.keySet()));
        for (Usuario u : porId.values()) {
            String prefixo = "usuario." + u.id() + ".";
            props.setProperty(prefixo + "email", u.email());
            props.setProperty(prefixo + "nome", u.nome());
            props.setProperty(prefixo + "papel", u.papel().name());
            props.setProperty(prefixo + "ativo", String.valueOf(u.ativo()));
            props.setProperty(prefixo + "senha", u.hashSenha());
        }
        try {
            ArquivosPrivados.gravarPropriedades(arquivo, props, "Usuários do ConciliaPay (senhas em PBKDF2)");
            versaoLida = Files.getLastModifiedTime(arquivo);
        } catch (IOException e) {
            throw new UncheckedIOException("Não foi possível gravar " + arquivo + ".", e);
        }
    }
}
