package br.com.conciliador.web;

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
 */
final class Sessoes {

    static final Duration INATIVIDADE = Duration.ofHours(8);
    static final Duration DURACAO_MAXIMA = Duration.ofHours(24);

    private static final SecureRandom ALEATORIO = new SecureRandom();

    private final Clock relogio;
    private final Map<String, Sessao> porToken = new ConcurrentHashMap<>();

    private static final class Sessao {
        final String usuarioId;
        final Instant criada;
        volatile Instant ultimoUso;

        Sessao(String usuarioId, Instant agora) {
            this.usuarioId = usuarioId;
            this.criada = agora;
            this.ultimoUso = agora;
        }
    }

    Sessoes(Clock relogio) {
        this.relogio = relogio;
    }

    String criar(String usuarioId) {
        removerExpiradas();
        byte[] bytes = new byte[32];
        ALEATORIO.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        porToken.put(token, new Sessao(usuarioId, relogio.instant()));
        return token;
    }

    /** ID do usuário dono do token, renovando o prazo de inatividade. */
    Optional<String> usuarioDo(String token) {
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
        return Optional.of(sessao.usuarioId);
    }

    void encerrar(String token) {
        if (token != null) {
            porToken.remove(token);
        }
    }

    /** Encerra todas as sessões do usuário, exceto {@code manter} (pode ser {@code null}). */
    void encerrarDoUsuario(String usuarioId, String manter) {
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
