package br.com.conciliador.servico;

import br.com.conciliador.dominio.ChaveConciliacao;
import br.com.conciliador.dominio.Cobranca;
import br.com.conciliador.dominio.Conciliada;
import br.com.conciliador.dominio.Divergente;
import br.com.conciliador.dominio.Orfa;
import br.com.conciliador.dominio.Pendente;
import br.com.conciliador.dominio.ResultadoConciliacao;
import br.com.conciliador.dominio.Transacao;
import br.com.conciliador.validacao.ValidadorConciliacao;

import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Motor responsável por casar transações recebidas no extrato bancário com cobranças internas.
 */
public class MotorConciliacao {

    /**
     * Executa a conciliação entre as cobranças esperadas e as transações recebidas.
     *
     * <p>Garante que cada transação do extrato seja associada a no máximo uma cobrança.</p>
     *
     * @param cobrancas  lista de cobranças internas
     * @param transacoes lista de transações do extrato bancário
     * @return resultado classificado em conciliadas, divergentes, órfãs e pendentes
     */
    public ResultadoConciliacao conciliar(List<Cobranca> cobrancas, List<Transacao> transacoes) {
        ValidadorConciliacao.validarListaNaoNulaSemElementosNulos(cobrancas, "cobrancas");
        ValidadorConciliacao.validarListaNaoNulaSemElementosNulos(transacoes, "transacoes");

        Map<ChaveConciliacao, Deque<Integer>> indicesPorChave = indexarTransacoes(transacoes);
        boolean[] transacaoUsada = new boolean[transacoes.size()];

        List<Conciliada> conciliadas = new ArrayList<>();
        List<Divergente> divergentes = new ArrayList<>();
        List<Pendente> pendentes = new ArrayList<>();

        for (Cobranca cobranca : cobrancas) {
            Integer indiceTransacao = consumirProximaTransacaoDisponivel(
                    indicesPorChave.get(cobranca.chave()),
                    transacaoUsada
            );

            if (indiceTransacao == null) {
                pendentes.add(new Pendente(cobranca));
                continue;
            }

            Transacao transacao = transacoes.get(indiceTransacao);
            classificarCasamento(cobranca, transacao, conciliadas, divergentes);
        }

        List<Orfa> orfas = coletarTransacoesOrfas(transacoes, transacaoUsada);
        return new ResultadoConciliacao(conciliadas, divergentes, orfas, pendentes);
    }

    private Map<ChaveConciliacao, Deque<Integer>> indexarTransacoes(List<Transacao> transacoes) {
        Map<ChaveConciliacao, Deque<Integer>> indicesPorChave = new HashMap<>();
        for (int i = 0; i < transacoes.size(); i++) {
            ChaveConciliacao chave = transacoes.get(i).chave();
            indicesPorChave.computeIfAbsent(chave, ignored -> new ArrayDeque<>()).addLast(i);
        }
        return indicesPorChave;
    }

    private Integer consumirProximaTransacaoDisponivel(Deque<Integer> filaIndices, boolean[] transacaoUsada) {
        if (filaIndices == null) {
            return null;
        }
        while (!filaIndices.isEmpty()) {
            int indice = filaIndices.pollFirst();
            if (!transacaoUsada[indice]) {
                transacaoUsada[indice] = true;
                return indice;
            }
        }
        return null;
    }

    private void classificarCasamento(
            Cobranca cobranca,
            Transacao transacao,
            List<Conciliada> conciliadas,
            List<Divergente> divergentes
    ) {
        if (transacao.valor().compareTo(cobranca.valor()) == 0) {
            boolean pagoAtrasado = transacao.dataPagamento().isAfter(cobranca.dataVencimento());
            conciliadas.add(new Conciliada(cobranca, transacao, pagoAtrasado));
            return;
        }

        BigDecimal diferenca = transacao.valor().subtract(cobranca.valor());
        divergentes.add(new Divergente(cobranca, transacao, diferenca));
    }

    private List<Orfa> coletarTransacoesOrfas(List<Transacao> transacoes, boolean[] transacaoUsada) {
        List<Orfa> orfas = new ArrayList<>();
        for (int i = 0; i < transacoes.size(); i++) {
            if (!transacaoUsada[i]) {
                orfas.add(new Orfa(transacoes.get(i)));
            }
        }
        return orfas;
    }
}
