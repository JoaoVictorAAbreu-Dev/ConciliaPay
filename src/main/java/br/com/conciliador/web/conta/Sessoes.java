package br.com.conciliador.web.conta;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sessões de login em memória. O token (32 bytes aleatórios) vai num cookie {@code HttpOnly}.
 *
 * <p>Uma sessão expira após {@link #INATIVIDADE} sem uso ou {@link #DURACAO_MAXIMA} desde o login.
 * Reiniciar o servidor encerra todas as sessões.</p>
 *
 * <p>Cada sessão guarda uma marca da senha usada no login (o hash). Quem consulta compara com o hash atual
 * do usuário: se a senha mudou por qualquer caminho (tela, administrador ou terminal), a sessão antiga
 * deixa de valer.</p>
 */
public final class Sessoes {

    public static final Duration INATIVIDADE = Duration.ofHours(8);
    public static final Duration DURACAO_MAXIMA = Duration.ofHours(24);

    private static final SecureRandom ALEATORIO = new SecureRandom();

    private final Clock relogio;
    private final Map<String, Sessao> porToken = new ConcurrentHashMap<>();

    /** Dono da sessão e a marca da senha com que entrou. */
    public record Dono(String usuarioId, String marcaSenha) {
    }

    private static final class Sessao {
        final String usuarioId;
        final Instant criada;
        volatile Instant ultimoUso;
        volatile String marcaSenha;

        Sessao(String usuarioId, String marcaSenha, Instant agora) {
            this.usuarioId = usuarioId;
            this.marcaSenha = marcaSenha;
            this.criada = agora;
            this.ultimoUso = agora;
        }
    }

    public Sessoes(Clock relogio) {
        this.relogio = relogio;
    }

    public String criar(String usuarioId, String marcaSenha) {
        removerExpiradas();
        byte[] bytes = new byte[32];
        ALEATORIO.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        porToken.put(token, new Sessao(usuarioId, marcaSenha, relogio.instant()));
        return token;
    }

    /** Dono do token, renovando o prazo de inatividade. */
    public Optional<Dono> donoDo(String token) {
        if (token == null) {
            return Optional.empty();
        }
        Sessao sessao = porToken.get(token);
        if (sessao == null) {
            return Optional.empty();
        }
        Instant agora = relogio.instant();
        if (expirada(sessao, agora)) {
            porToken.remove(token);
            return Optional.empty();
        }
        sessao.ultimoUso = agora;
        return Optional.of(new Dono(sessao.usuarioId, sessao.marcaSenha));
    }

    /** A própria pessoa trocou a senha nesta sessão: ela continua valendo com a senha nova. */
    public void atualizarMarca(String token, String marcaSenha) {
        Sessao sessao = token == null ? null : porToken.get(token);
        if (sessao != null) {
            sessao.marcaSenha = marcaSenha;
        }
    }

    public void encerrar(String token) {
        if (token != null) {
            porToken.remove(token);
        }
    }

    /** Encerra todas as sessões do usuário, exceto {@code manter} (pode ser {@code null}). */
    public void encerrarDoUsuario(String usuarioId, String manter) {
        porToken.entrySet().removeIf(e -> e.getValue().usuarioId.equals(usuarioId) && !e.getKey().equals(manter));
    }

    private boolean expirada(Sessao sessao, Instant agora) {
        return agora.isAfter(sessao.ultimoUso.plus(INATIVIDADE)) || agora.isAfter(sessao.criada.plus(DURACAO_MAXIMA));
    }

    private void removerExpiradas() {
        Instant agora = relogio.instant();
        porToken.values().removeIf(s -> expirada(s, agora));
    }
}
