package br.com.conciliador.web.infra;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;

/**
 * Registro de quem fez o quê, em {@code auditoria.log}: uma linha por evento, campos separados por tabulação
 * (data/hora com fuso, usuário, IP, evento, detalhe). Sem arquivo (servidor só em memória), nada é gravado.
 */
public final class Auditoria {

    private final Path arquivo;
    private final Clock relogio;

    public Auditoria(Path arquivo, Clock relogio) {
        this.arquivo = arquivo;
        this.relogio = relogio;
    }

    public synchronized void registrar(String usuario, String ip, String evento, String detalhe) {
        String linha = String.join("\t",
                OffsetDateTime.now(relogio).truncatedTo(ChronoUnit.SECONDS).toString(),
                limpar(usuario), limpar(ip), limpar(evento), limpar(detalhe)) + "\n";
        if (arquivo == null) {
            return;
        }
        try {
            boolean novo = !Files.exists(arquivo);
            Files.writeString(arquivo, linha, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            if (novo) {
                ArquivosPrivados.restringir(arquivo, "rw-------");
            }
        } catch (IOException e) {
            // A falha de auditoria não pode derrubar a operação, mas precisa ficar visível no log do servidor.
            System.err.println("Aviso: não foi possível gravar a auditoria (" + e.getMessage() + "): " + linha.strip());
        }
    }

    /** Sem tabulações nem quebras de linha, para ninguém forjar linhas no log pelo nome ou e-mail. */
    private static String limpar(String texto) {
        if (texto == null || texto.isEmpty()) {
            return "-";
        }
        return texto.replaceAll("[\\t\\r\\n\\p{Cntrl}]", " ");
    }
}
