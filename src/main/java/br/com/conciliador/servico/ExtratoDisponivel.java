package br.com.conciliador.servico;

import br.com.conciliador.dominio.ChaveConciliacao;
import br.com.conciliador.dominio.Transacao;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Transações do extrato ainda não consumidas, indexadas por chave e na ordem original.
 * Garante que cada transação seja entregue no máximo uma vez.
 */
final class ExtratoDisponivel {

    private final List<Transacao> transacoes;
    private final boolean[] consumida;
    private final Map<ChaveConciliacao, List<Integer>> indicesPorChave = new HashMap<>();

    ExtratoDisponivel(List<Transacao> transacoes) {
        this.transacoes = transacoes;
        this.consumida = new boolean[transacoes.size()];
        for (int i = 0; i < transacoes.size(); i++) {
            indicesPorChave.computeIfAbsent(transacoes.get(i).chave(), chave -> new ArrayList<>()).add(i);
        }
    }

    /**
     * Consome a transação disponível com a chave informada que satisfaz {@code aceita},
     * escolhendo a menor segundo {@code preferencia} (empates resolvidos pela ordem do extrato).
     */
    Optional<Transacao> consumir(
            ChaveConciliacao chave,
            Predicate<Transacao> aceita,
            Comparator<Transacao> preferencia
    ) {
        Integer melhor = null;
        for (int indice : indicesPorChave.getOrDefault(chave, List.of())) {
            Transacao candidata = transacoes.get(indice);
            if (consumida[indice] || !aceita.test(candidata)) {
                continue;
            }
            if (melhor == null || preferencia.compare(candidata, transacoes.get(melhor)) < 0) {
                melhor = indice;
            }
        }
        if (melhor == null) {
            return Optional.empty();
        }
        consumida[melhor] = true;
        return Optional.of(transacoes.get(melhor));
    }

    /** Transações não consumidas, na ordem original do extrato. */
    List<Transacao> restantes() {
        List<Transacao> restantes = new ArrayList<>();
        for (int i = 0; i < transacoes.size(); i++) {
            if (!consumida[i]) {
                restantes.add(transacoes.get(i));
            }
        }
        return restantes;
    }
}
