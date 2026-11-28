package br.com.conciliador.web.conta;

import br.com.conciliador.web.infra.Auditoria;
import br.com.conciliador.web.infra.Http;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Login, sessão e administração de usuários.
 *
 * <ul>
 *     <li>{@code POST /api/sessao} (e-mail, senha) entra; {@code GET} devolve o usuário atual; {@code DELETE} sai.</li>
 *     <li>{@code POST /api/sessao/senha} (senhaAtual, novaSenha) troca a própria senha.</li>
 *     <li>Só administradores: {@code GET/POST /api/usuarios} e {@code PATCH /api/usuarios/{id}}
 *     (nome, papel, ativo, senha).</li>
 * </ul>
 */
public final class RotasConta {

    public static final String COOKIE = "conciliapay_sessao";

    private final RepositorioUsuarios usuarios;
    private final Sessoes sessoes;
    private final LimiteTentativas limite;
    private final Auditoria auditoria;
    private final boolean cookieSeguro;

    public RotasConta(RepositorioUsuarios usuarios, Sessoes sessoes, LimiteTentativas limite, Auditoria auditoria,
               boolean cookieSeguro) {
        this.usuarios = usuarios;
        this.sessoes = sessoes;
        this.limite = limite;
        this.auditoria = auditoria;
        this.cookieSeguro = cookieSeguro;
    }

    /** Usuário ativo dono do cookie de sessão, desde que a senha não tenha mudado desde o login. */
    public Optional<Usuario> autenticar(HttpExchange troca) {
        return Http.cookie(troca, COOKIE)
                .flatMap(sessoes::donoDo)
                .flatMap(dono -> usuarios.porId(dono.usuarioId())
                        .filter(Usuario::ativo)
                        .filter(u -> u.hashSenha().equals(dono.marcaSenha())));
    }

    public void entrar(HttpExchange troca, String ip) throws IOException {
        Http.exigirMetodo(troca, "POST");
        Map<String, String> campos = Http.formulario(troca, 4096);
        String email = RepositorioUsuarios.normalizarEmail(campos.get("email"));
        String senha = campos.getOrDefault("senha", "");

        Duration bloqueio = limite.bloqueio(email, ip);
        if (!bloqueio.isZero()) {
            auditoria.registrar(email, ip, "LOGIN_BLOQUEADO", null);
            long minutos = Math.max(1, (bloqueio.toSeconds() + 59) / 60);
            throw new Http.Erro(429, "Muitas tentativas com senha errada. Tente de novo em "
                    + minutos + (minutos == 1 ? " minuto." : " minutos."));
        }

        Optional<Usuario> encontrado = usuarios.porEmail(email);
        boolean senhaConfere;
        if (encontrado.isPresent()) {
            senhaConfere = Senhas.confere(senha, encontrado.get().hashSenha());
        } else {
            Senhas.gastarTempoDeVerificacao(senha);
            senhaConfere = false;
        }
        if (!senhaConfere || !encontrado.get().ativo()) {
            limite.registrarFalha(email, ip);
            auditoria.registrar(email, ip, "LOGIN_FALHA", encontrado.isPresent() && senhaConfere ? "conta desativada" : null);
            throw new Http.Erro(401, "E-mail ou senha inválidos.");
        }

        Usuario usuario = encontrado.get();
        limite.registrarSucesso(email, ip);
        String token = sessoes.criar(usuario.id(), usuario.hashSenha());
        troca.getResponseHeaders().add("Set-Cookie", cookie(token, Sessoes.DURACAO_MAXIMA.toSeconds()));
        auditoria.registrar(usuario.email(), ip, "LOGIN", null);
        Http.responderJson(troca, 200, Map.of("usuario", usuario.paraJson()));
    }

    public void sessaoAtual(HttpExchange troca, Usuario usuario, String ip) throws IOException {
        Http.exigirMetodo(troca, "GET", "DELETE");
        if ("GET".equals(troca.getRequestMethod())) {
            Http.responderJson(troca, 200, Map.of("usuario", usuario.paraJson()));
            return;
        }
        sessoes.encerrar(Http.cookie(troca, COOKIE).orElse(null));
        troca.getResponseHeaders().add("Set-Cookie", cookie("", 0));
        auditoria.registrar(usuario.email(), ip, "LOGOUT", null);
        Http.responderVazio(troca);
    }

    public void trocarPropriaSenha(HttpExchange troca, Usuario usuario, String ip) throws IOException {
        Http.exigirMetodo(troca, "POST");
        Map<String, String> campos = Http.formulario(troca, 4096);
        if (!Senhas.confere(campos.getOrDefault("senhaAtual", ""), usuario.hashSenha())) {
            auditoria.registrar(usuario.email(), ip, "SENHA_FALHA", "senha atual errada");
            throw new Http.Erro(400, "A senha atual não confere.");
        }
        String nova = campos.getOrDefault("novaSenha", "");
        String problema = Senhas.problemaNaNovaSenha(nova);
        if (problema != null) {
            throw new Http.Erro(400, problema);
        }
        String novoHash = Senhas.gerarHash(nova);
        String token = Http.cookie(troca, COOKIE).orElse(null);
        usuarios.atualizar(usuario.comHash(novoHash));
        // Quem tinha a senha antiga em outro navegador perde o acesso; esta sessão continua.
        sessoes.atualizarMarca(token, novoHash);
        sessoes.encerrarDoUsuario(usuario.id(), token);
        auditoria.registrar(usuario.email(), ip, "SENHA_ALTERADA", null);
        Http.responderVazio(troca);
    }

    public void usuarios(HttpExchange troca, Usuario admin, String ip, List<String> partes) throws IOException {
        exigirAdmin(admin);
        if (partes.size() == 1) {
            Http.exigirMetodo(troca, "GET", "POST");
            if ("GET".equals(troca.getRequestMethod())) {
                Http.responderJson(troca, 200, Map.of("usuarios",
                        usuarios.listar().stream().map(Usuario::paraJson).toList()));
            } else {
                criarUsuario(troca, admin, ip);
            }
        } else if (partes.size() == 2) {
            Http.exigirMetodo(troca, "PATCH");
            alterarUsuario(troca, admin, ip, partes.get(1));
        } else {
            throw new Http.Erro(404, "Rota não encontrada.");
        }
    }

    private void criarUsuario(HttpExchange troca, Usuario admin, String ip) throws IOException {
        Map<String, String> campos = Http.formulario(troca, 4096);
        Usuario criado;
        try {
            criado = usuarios.criar(campos.get("email"), campos.get("nome"), papel(campos.get("papel")), campos.get("senha"));
        } catch (IllegalArgumentException e) {
            throw new Http.Erro(400, e.getMessage());
        }
        auditoria.registrar(admin.email(), ip, "USUARIO_CRIADO", criado.email() + " (" + criado.papel() + ")");
        Http.responderJson(troca, 201, Map.of("usuario", criado.paraJson()));
    }

    private void alterarUsuario(HttpExchange troca, Usuario admin, String ip, String id) throws IOException {
        Map<String, String> campos = Http.formulario(troca, 4096);
        Usuario alvo = usuarios.porId(id).orElseThrow(() -> new Http.Erro(404, "Usuário não encontrado."));
        Usuario novo = alvo;
        StringBuilder mudancas = new StringBuilder();

        if (campos.containsKey("nome")) {
            novo = novo.comNome(campos.get("nome").strip());
            mudancas.append(" nome");
        }
        if (campos.containsKey("papel")) {
            novo = novo.comPapel(papel(campos.get("papel")));
            mudancas.append(" papel=").append(novo.papel());
        }
        if (campos.containsKey("ativo")) {
            String ativo = campos.get("ativo").strip();
            if (!ativo.equals("true") && !ativo.equals("false")) {
                throw new Http.Erro(400, "Campo 'ativo' deve ser true ou false.");
            }
            novo = novo.comAtivo(Boolean.parseBoolean(ativo));
            mudancas.append(" ativo=").append(novo.ativo());
        }
        if (alvo.id().equals(admin.id()) && (!novo.ativo() || !novo.admin())) {
            throw new Http.Erro(400, "Você não pode desativar nem tirar o papel de administrador da sua própria conta.");
        }
        boolean senhaRedefinida = campos.containsKey("senha");
        if (senhaRedefinida) {
            String problema = Senhas.problemaNaNovaSenha(campos.get("senha"));
            if (problema != null) {
                throw new Http.Erro(400, problema);
            }
            novo = novo.comHash(Senhas.gerarHash(campos.get("senha")));
            mudancas.append(" senha redefinida");
        }

        try {
            usuarios.atualizar(novo);
        } catch (IllegalArgumentException e) {
            throw new Http.Erro(400, e.getMessage());
        }
        if (!novo.ativo() || senhaRedefinida) {
            sessoes.encerrarDoUsuario(novo.id(), null);
        }
        auditoria.registrar(admin.email(), ip, "USUARIO_ALTERADO", novo.email() + ":" + mudancas);
        Http.responderJson(troca, 200, Map.of("usuario", novo.paraJson()));
    }

    public static void exigirAdmin(Usuario usuario) {
        if (!usuario.admin()) {
            throw new Http.Erro(403, "Só administradores podem fazer isso.");
        }
    }

    private static Usuario.Papel papel(String texto) {
        if (texto == null || texto.isBlank()) {
            return Usuario.Papel.OPERADOR;
        }
        try {
            return Usuario.Papel.valueOf(texto.strip().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new Http.Erro(400, "Papel deve ser ADMIN ou OPERADOR.");
        }
    }

    private String cookie(String valor, long maxAge) {
        return COOKIE + "=" + valor + "; Path=/; HttpOnly; SameSite=Strict; Max-Age=" + maxAge
                + (cookieSeguro ? "; Secure" : "");
    }
}
