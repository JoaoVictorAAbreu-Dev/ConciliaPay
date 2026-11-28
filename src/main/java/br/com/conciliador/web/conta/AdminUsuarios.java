package br.com.conciliador.web.conta;

import br.com.conciliador.web.infra.ArquivosPrivados;

import java.io.Console;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Administração de usuários pelo terminal, usada principalmente para criar o primeiro administrador:
 *
 * <pre>
 * java -jar app.jar usuarios criar --email ana@empresa.com --nome "Ana" [--admin]
 * java -jar app.jar usuarios listar
 * java -jar app.jar usuarios redefinir-senha --email ana@empresa.com
 * java -jar app.jar usuarios desativar|ativar --email ana@empresa.com
 * </pre>
 *
 * <p>As senhas são lidas do terminal sem eco. Mexe no mesmo {@code usuarios.properties} do servidor
 * ({@code CONCILIAPAY_DADOS}, padrão {@code dados}); o servidor em execução percebe a mudança sozinho.</p>
 */
public final class AdminUsuarios {

    /** Lê uma senha sem mostrar na tela; devolve {@code null} se não houver terminal. */
    public interface LeitorSenha extends Function<String, String> {
    }

    private final RepositorioUsuarios usuarios;
    private final LeitorSenha leitorSenha;
    private final PrintStream out;
    private final PrintStream err;

    public AdminUsuarios(RepositorioUsuarios usuarios, LeitorSenha leitorSenha, PrintStream out, PrintStream err) {
        this.usuarios = usuarios;
        this.leitorSenha = leitorSenha;
        this.out = out;
        this.err = err;
    }

    public static void main(String[] args) {
        Path dados = Path.of(System.getenv().getOrDefault("CONCILIAPAY_DADOS", "dados"));
        try {
            ArquivosPrivados.criarPasta(dados.toAbsolutePath().normalize());
        } catch (java.io.IOException e) {
            System.err.println("Não foi possível criar " + dados + ": " + e.getMessage());
            System.exit(1);
        }
        Console console = System.console();
        LeitorSenha leitor = prompt -> {
            if (console == null) {
                return null;
            }
            char[] senha = console.readPassword("%s", prompt);
            return senha == null ? null : new String(senha);
        };
        AdminUsuarios admin = new AdminUsuarios(new RepositorioUsuarios(dados.resolve("usuarios.properties")),
                leitor, System.out, System.err);
        System.exit(admin.executar(args));
    }

    public int executar(String[] args) {
        if (args.length == 0) {
            return uso();
        }
        Map<String, String> opcoes = opcoes(Arrays.copyOfRange(args, 1, args.length));
        try {
            return switch (args[0]) {
                case "criar" -> criar(opcoes);
                case "listar" -> listar();
                case "redefinir-senha" -> redefinirSenha(opcoes);
                case "desativar" -> mudarAtivo(opcoes, false);
                case "ativar" -> mudarAtivo(opcoes, true);
                default -> uso();
            };
        } catch (IllegalArgumentException e) {
            err.println("Erro: " + e.getMessage());
            return 1;
        }
    }

    private int criar(Map<String, String> opcoes) {
        String email = exigir(opcoes, "email");
        String nome = exigir(opcoes, "nome");
        Usuario.Papel papel = opcoes.containsKey("admin") ? Usuario.Papel.ADMIN : Usuario.Papel.OPERADOR;
        String senha = lerNovaSenha();
        if (senha == null) {
            return 1;
        }
        Usuario criado = usuarios.criar(email, nome, papel, senha);
        out.println("Usuário criado: " + criado.email() + " (" + criado.papel() + ").");
        return 0;
    }

    private int listar() {
        List<Usuario> lista = usuarios.listar();
        if (lista.isEmpty()) {
            out.println("Nenhum usuário cadastrado.");
        }
        for (Usuario u : lista) {
            out.printf("%s  %-32s  %-8s  %-9s  %s%n", u.id(), u.email(), u.papel(), u.ativo() ? "ativo" : "desativado", u.nome());
        }
        return 0;
    }

    private int redefinirSenha(Map<String, String> opcoes) {
        Usuario usuario = buscar(opcoes);
        String senha = lerNovaSenha();
        if (senha == null) {
            return 1;
        }
        usuarios.atualizar(usuario.comHash(Senhas.gerarHash(senha)));
        out.println("Senha de " + usuario.email() + " redefinida. Sessões abertas com a senha antiga deixam de valer.");
        return 0;
    }

    private int mudarAtivo(Map<String, String> opcoes, boolean ativo) {
        Usuario usuario = buscar(opcoes);
        usuarios.atualizar(usuario.comAtivo(ativo));
        out.println(usuario.email() + (ativo ? " ativado." : " desativado."));
        return 0;
    }

    private Usuario buscar(Map<String, String> opcoes) {
        String email = exigir(opcoes, "email");
        return usuarios.porEmail(email).orElseThrow(() -> new IllegalArgumentException("Usuário " + email + " não encontrado."));
    }

    private String lerNovaSenha() {
        String senha = leitorSenha.apply("Senha (mínimo " + Senhas.TAMANHO_MINIMO + " caracteres): ");
        if (senha == null) {
            err.println("Erro: é preciso um terminal para digitar a senha. No Docker, use 'docker compose exec' (com -it, se necessário).");
            return null;
        }
        String problema = Senhas.problemaNaNovaSenha(senha);
        if (problema != null) {
            err.println("Erro: " + problema);
            return null;
        }
        if (!senha.equals(leitorSenha.apply("Repita a senha: "))) {
            err.println("Erro: as senhas não são iguais.");
            return null;
        }
        return senha;
    }

    private static Map<String, String> opcoes(String[] args) {
        Map<String, String> opcoes = new HashMap<>();
        for (int i = 0; i < args.length; i++) {
            if (!args[i].startsWith("--")) {
                throw new IllegalArgumentException("Opção inesperada '" + args[i] + "'.");
            }
            String nome = args[i].substring(2);
            if (nome.equals("admin")) {
                opcoes.put(nome, "true");
            } else if (i + 1 < args.length) {
                opcoes.put(nome, args[++i]);
            } else {
                throw new IllegalArgumentException("Falta o valor de --" + nome + ".");
            }
        }
        return opcoes;
    }

    private static String exigir(Map<String, String> opcoes, String nome) {
        String valor = opcoes.get(nome);
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException("Informe --" + nome + ".");
        }
        return valor;
    }

    private int uso() {
        err.println("""
                Uso:
                  usuarios criar --email EMAIL --nome NOME [--admin]
                  usuarios listar
                  usuarios redefinir-senha --email EMAIL
                  usuarios desativar --email EMAIL
                  usuarios ativar --email EMAIL""");
        return 2;
    }
}
