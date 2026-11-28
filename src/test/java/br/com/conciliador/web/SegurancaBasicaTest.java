package br.com.conciliador.web;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Senhas, sessões e limite de tentativas, com relógio controlado. */
class SegurancaBasicaTest {

    static {
        Senhas.iteracoes = 1_000;
    }

    /** Relógio que o teste avança à mão. */
    private static final class RelogioManual extends Clock {
        Instant agora = Instant.parse("2026-11-28T12:00:00Z");

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zona) {
            return this;
        }

        @Override
        public Instant instant() {
            return agora;
        }

        void avancar(Duration duracao) {
            agora = agora.plus(duracao);
        }
    }

    @Test
    void hashConfereSoComASenhaCertaEUsaSalAleatorio() {
        String hash = Senhas.gerarHash("minha-senha-123");

        assertTrue(hash.startsWith("pbkdf2$1000$"));
        assertTrue(Senhas.confere("minha-senha-123", hash));
        assertFalse(Senhas.confere("minha-senha-124", hash));
        assertFalse(Senhas.confere("minha-senha-123", "lixo"));
        assertNotEquals(hash, Senhas.gerarHash("minha-senha-123"));
    }

    @Test
    void sessaoExpiraPorInatividadeEPorDuracaoMaxima() {
        RelogioManual relogio = new RelogioManual();
        Sessoes sessoes = new Sessoes(relogio);

        String ociosa = sessoes.criar("u1", "marca");
        relogio.avancar(Sessoes.INATIVIDADE.plusMinutes(1));
        assertTrue(sessoes.donoDo(ociosa).isEmpty());

        String ativa = sessoes.criar("u1", "marca");
        for (int i = 0; i < 4; i++) {
            relogio.avancar(Duration.ofHours(7));
            if (i < 3) {
                assertEquals("u1", sessoes.donoDo(ativa).orElseThrow().usuarioId(), "uso renova o prazo de inatividade");
            }
        }
        assertTrue(sessoes.donoDo(ativa).isEmpty(), "mesmo em uso, expira após " + Sessoes.DURACAO_MAXIMA);
    }

    @Test
    void tokensSaoUnicosELongos() {
        Sessoes sessoes = new Sessoes(new RelogioManual());
        String a = sessoes.criar("u1", "marca");
        String b = sessoes.criar("u1", "marca");

        assertNotEquals(a, b);
        assertTrue(a.length() >= 43, a);
        assertNotNull(sessoes.donoDo(a).orElse(null));
    }

    @Test
    void muitosEmailsErradosDoMesmoIpBloqueiamOIp() {
        LimiteTentativas limite = new LimiteTentativas(new RelogioManual());
        for (int i = 0; i < LimiteTentativas.MAXIMO_FALHAS_POR_IP; i++) {
            limite.registrarFalha("pessoa" + i + "@e.com", "1.2.3.4");
        }

        assertFalse(limite.bloqueio("outra@e.com", "1.2.3.4").isZero(), "testar uma senha em vários e-mails também bloqueia");
        assertTrue(limite.bloqueio("outra@e.com", "5.6.7.8").isZero());
    }

    @Test
    void falhasAntigasNaoAcumulamNaMemoria() {
        RelogioManual relogio = new RelogioManual();
        LimiteTentativas limite = new LimiteTentativas(relogio);
        for (int i = 0; i < 1000; i++) {
            limite.registrarFalha("pessoa" + i + "@e.com", "10.0.0." + (i % 250));
        }
        relogio.avancar(LimiteTentativas.JANELA.plusSeconds(1));

        limite.registrarFalha("nova@e.com", "1.2.3.4");

        assertTrue(limite.entradas() <= 2, "entradas: " + limite.entradas());
    }

    @Test
    void bloqueioLiberaDepoisDaJanela() {
        RelogioManual relogio = new RelogioManual();
        LimiteTentativas limite = new LimiteTentativas(relogio);
        for (int i = 0; i < LimiteTentativas.MAXIMO_FALHAS; i++) {
            limite.registrarFalha("a@e.com", "1.2.3.4");
        }

        assertFalse(limite.bloqueio("A@E.com", "1.2.3.4").isZero());
        assertTrue(limite.bloqueio("a@e.com", "5.6.7.8").isZero(), "outro IP não é afetado");

        relogio.avancar(LimiteTentativas.JANELA);
        assertTrue(limite.bloqueio("a@e.com", "1.2.3.4").isZero());
    }
}
