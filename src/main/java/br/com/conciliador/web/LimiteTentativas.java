package br.com.conciliador.web;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bloqueia o login de uma combinação e-mail + IP após {@link #MAXIMO_FALHAS} senhas erradas
 * dentro de {@link #JANELA}. O bloqueio dura até a falha mais antiga sair da janela.
 */
final class LimiteTentativas {

    static final int MAXIMO_FALHAS = 5;
    static final Duration JANELA = Duration.ofMinutes(15);

    private final Clock relogio;
    private final Map<String, Deque<Instant>> falhas = new ConcurrentHashMap<>();

    LimiteTentativas(Clock relogio) {
        this.relogio = relogio;
    }

    /** @return tempo até liberar, ou {@link Duration#ZERO} se não está bloqueado */
    Duration bloqueio(String email, String ip) {
        Deque<Instant> lista = falhas.get(chave(email, ip));
        if (lista == null) {
            return Duration.ZERO;
        }
        synchronized (lista) {
            Instant agora = relogio.instant();
            descartarAntigas(lista, agora);
            if (lista.size() < MAXIMO_FALHAS) {
                return Duration.ZERO;
            }
            return Duration.between(agora, lista.peekFirst().plus(JANELA));
        }
    }

    void registrarFalha(String email, String ip) {
        Deque<Instant> lista = falhas.computeIfAbsent(chave(email, ip), k -> new ArrayDeque<>());
        synchronized (lista) {
            Instant agora = relogio.instant();
            descartarAntigas(lista, agora);
            lista.addLast(agora);
        }
    }

    void registrarSucesso(String email, String ip) {
        falhas.remove(chave(email, ip));
    }

    private void descartarAntigas(Deque<Instant> lista, Instant agora) {
        while (!lista.isEmpty() && !lista.peekFirst().plus(JANELA).isAfter(agora)) {
            lista.removeFirst();
        }
    }

    private static String chave(String email, String ip) {
        return RepositorioUsuarios.normalizarEmail(email) + "|" + ip;
    }
}
