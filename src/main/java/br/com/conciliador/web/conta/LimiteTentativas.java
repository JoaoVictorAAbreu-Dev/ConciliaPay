package br.com.conciliador.web.conta;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bloqueia o login após senhas erradas dentro de {@link #JANELA}:
 * <ul>
 *     <li>{@link #MAXIMO_FALHAS} na mesma combinação e-mail + IP (chute de senha numa conta);</li>
 *     <li>{@link #MAXIMO_FALHAS_POR_IP} no mesmo IP, em qualquer e-mail (uma senha testada em muitas contas).</li>
 * </ul>
 * O bloqueio dura até a falha mais antiga sair da janela. Falhas antigas são descartadas periodicamente,
 * para a memória não crescer com tentativas de e-mails e IPs variados.
 */
public final class LimiteTentativas {

    public static final int MAXIMO_FALHAS = 5;
    public static final int MAXIMO_FALHAS_POR_IP = 20;
    public static final Duration JANELA = Duration.ofMinutes(15);
    private static final Duration INTERVALO_LIMPEZA = Duration.ofMinutes(1);

    private final Clock relogio;
    private final Map<String, Deque<Instant>> falhas = new ConcurrentHashMap<>();
    private volatile Instant ultimaLimpeza = Instant.MIN;

    public LimiteTentativas(Clock relogio) {
        this.relogio = relogio;
    }

    /** @return tempo até liberar, ou {@link Duration#ZERO} se não está bloqueado */
    public Duration bloqueio(String email, String ip) {
        Instant agora = relogio.instant();
        Duration porConta = bloqueio(chave(email, ip), MAXIMO_FALHAS, agora);
        Duration porIp = bloqueio(chaveIp(ip), MAXIMO_FALHAS_POR_IP, agora);
        return porConta.compareTo(porIp) >= 0 ? porConta : porIp;
    }

    public void registrarFalha(String email, String ip) {
        Instant agora = relogio.instant();
        limparSePreciso(agora);
        adicionar(chave(email, ip), agora);
        adicionar(chaveIp(ip), agora);
    }

    /** Login certo zera as falhas da conta naquele IP (as do IP continuam valendo). */
    public void registrarSucesso(String email, String ip) {
        falhas.remove(chave(email, ip));
    }

    /** Quantidade de chaves guardadas (para testes). */
    public int entradas() {
        return falhas.size();
    }

    private Duration bloqueio(String chave, int maximo, Instant agora) {
        Deque<Instant> lista = falhas.get(chave);
        if (lista == null) {
            return Duration.ZERO;
        }
        synchronized (lista) {
            descartarAntigas(lista, agora);
            if (lista.size() < maximo) {
                return Duration.ZERO;
            }
            return Duration.between(agora, lista.peekFirst().plus(JANELA));
        }
    }

    private void adicionar(String chave, Instant agora) {
        Deque<Instant> lista = falhas.computeIfAbsent(chave, k -> new ArrayDeque<>());
        synchronized (lista) {
            descartarAntigas(lista, agora);
            lista.addLast(agora);
        }
    }

    private void limparSePreciso(Instant agora) {
        if (agora.isBefore(ultimaLimpeza.plus(INTERVALO_LIMPEZA))) {
            return;
        }
        ultimaLimpeza = agora;
        falhas.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                descartarAntigas(e.getValue(), agora);
                return e.getValue().isEmpty();
            }
        });
    }

    private static void descartarAntigas(Deque<Instant> lista, Instant agora) {
        while (!lista.isEmpty() && !lista.peekFirst().plus(JANELA).isAfter(agora)) {
            lista.removeFirst();
        }
    }

    private static String chave(String email, String ip) {
        return RepositorioUsuarios.normalizarEmail(email) + "|" + ip;
    }

    private static String chaveIp(String ip) {
        return "ip|" + ip;
    }
}
