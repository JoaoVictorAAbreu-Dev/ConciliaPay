package br.com.conciliador.servico;

import br.com.conciliador.dominio.Alerta;
import br.com.conciliador.dominio.ChaveConciliacao;
import br.com.conciliador.dominio.Cobranca;
import br.com.conciliador.dominio.Conciliada;
import br.com.conciliador.dominio.Divergente;
import br.com.conciliador.dominio.MeioPagamento;
import br.com.conciliador.dominio.MotivoOrfa;
import br.com.conciliador.dominio.Orfa;
import br.com.conciliador.dominio.Pendente;
import br.com.conciliador.dominio.ResultadoConciliacao;
import br.com.conciliador.dominio.Transacao;
import br.com.conciliador.validacao.ValidadorConciliacao;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Motor responsável por casar transações recebidas no extrato bancário com cobranças internas.
 *
 * <p>O casamento acontece em três rodadas, sempre entre cobrança e transação de mesma chave
 * ({@link ChaveConciliacao}), e cada transação é usada no máximo uma vez:</p>
 * <ol>
 *     <li><b>Valor exato</b>: garante que um valor exato nunca seja "roubado" por outra cobrança da mesma chave.</li>
 *     <li><b>Dentro da tolerância</b>: escolhe a transação de menor diferença.</li>
 *     <li><b>Qualquer valor</b>: as cobranças restantes ficam com a primeira transação disponível e viram divergência.</li>
 * </ol>
 * <p>Cobranças sem transação ficam pendentes; transações não usadas viram órfãs, com o {@link MotivoOrfa}.
 * Boletos com dígito verificador inválido, ou com valor/vencimento embutido diferente da cobrança, geram
 * {@link Alerta}s, sem impedir a conciliação.</p>
 */
public class MotorConciliacao {

    private final BigDecimal tolerancia;

    /** Motor sem tolerância: apenas valores idênticos são conciliados. */
    public MotorConciliacao() {
        this(BigDecimal.ZERO);
    }

    /**
     * @param tolerancia diferença absoluta máxima (inclusive) aceita como conciliada, ex.: {@code 0.05}
     */
    public MotorConciliacao(BigDecimal tolerancia) {
        ValidadorConciliacao.validarValorMonetarioNaoNegativo(tolerancia, "tolerancia");
        this.tolerancia = tolerancia;
    }

    public BigDecimal tolerancia() {
        return tolerancia;
    }

    /**
     * Executa a conciliação entre as cobranças esperadas e as transações recebidas.
     * As listas do resultado seguem a ordem das cobranças (e do extrato, para órfãs).
     *
     * @param cobrancas  lista de cobranças internas
     * @param transacoes lista de transações do extrato bancário
     * @return resultado classificado em conciliadas, divergentes, órfãs e pendentes
     */
    public ResultadoConciliacao conciliar(List<Cobranca> cobrancas, List<Transacao> transacoes) {
        ValidadorConciliacao.validarListaNaoNulaSemElementosNulos(cobrancas, "cobrancas");
        ValidadorConciliacao.validarListaNaoNulaSemElementosNulos(transacoes, "transacoes");

        ExtratoDisponivel extrato = new ExtratoDisponivel(transacoes);
        Transacao[] casamentos = new Transacao[cobrancas.size()];

        for (Rodada rodada : Rodada.values()) {
            for (int i = 0; i < cobrancas.size(); i++) {
                if (casamentos[i] == null) {
                    casamentos[i] = buscar(extrato, cobrancas.get(i), rodada).orElse(null);
                }
            }
        }

        return montarResultado(cobrancas, transacoes, casamentos, extrato.restantes());
    }

    private enum Rodada { VALOR_EXATO, DENTRO_DA_TOLERANCIA, QUALQUER_VALOR }

    private Optional<Transacao> buscar(ExtratoDisponivel extrato, Cobranca cobranca, Rodada rodada) {
        Comparator<Transacao> menorDiferenca = Comparator.comparing(t -> diferencaAbsoluta(cobranca, t));
        Comparator<Transacao> ordemDoExtrato = (a, b) -> 0;
        Predicate<Transacao> criterio = switch (rodada) {
            case VALOR_EXATO -> t -> diferencaAbsoluta(cobranca, t).signum() == 0;
            case DENTRO_DA_TOLERANCIA -> t -> dentroDaTolerancia(cobranca, t);
            case QUALQUER_VALOR -> t -> true;
        };
        Comparator<Transacao> preferencia = rodada == Rodada.DENTRO_DA_TOLERANCIA ? menorDiferenca : ordemDoExtrato;
        return extrato.consumir(cobranca.chave(), criterio, preferencia);
    }

    private ResultadoConciliacao montarResultado(
            List<Cobranca> cobrancas,
            List<Transacao> transacoes,
            Transacao[] casamentos,
            List<Transacao> naoUtilizadas
    ) {
        List<Conciliada> conciliadas = new ArrayList<>();
        List<Divergente> divergentes = new ArrayList<>();
        List<Pendente> pendentes = new ArrayList<>();

        for (int i = 0; i < cobrancas.size(); i++) {
            Cobranca cobranca = cobrancas.get(i);
            Transacao transacao = casamentos[i];
            if (transacao == null) {
                pendentes.add(new Pendente(cobranca));
            } else if (dentroDaTolerancia(cobranca, transacao)) {
                conciliadas.add(new Conciliada(cobranca, transacao));
            } else {
                divergentes.add(new Divergente(cobranca, transacao));
            }
        }

        Set<ChaveConciliacao> chavesCobradas = cobrancas.stream().map(Cobranca::chave).collect(Collectors.toSet());
        List<Orfa> orfas = naoUtilizadas.stream()
                .map(transacao -> new Orfa(transacao, motivoOrfa(transacao, chavesCobradas)))
                .toList();

        List<Alerta> alertas = InspecaoBoletos.inspecionar(cobrancas, transacoes);

        return new ResultadoConciliacao(conciliadas, divergentes, orfas, pendentes, alertas);
    }

    private static MotivoOrfa motivoOrfa(Transacao transacao, Set<ChaveConciliacao> chavesCobradas) {
        if (chavesCobradas.contains(transacao.chave())) {
            return MotivoOrfa.PAGAMENTO_DUPLICADO;
        }
        boolean existeEmOutroMeio = Arrays.stream(MeioPagamento.values())
                .filter(meio -> meio != transacao.meio())
                .anyMatch(meio -> chavesCobradas.contains(new ChaveConciliacao(meio, transacao.identificador())));
        return existeEmOutroMeio ? MotivoOrfa.MEIO_DIVERGENTE : MotivoOrfa.SEM_COBRANCA;
    }

    private boolean dentroDaTolerancia(Cobranca cobranca, Transacao transacao) {
        return diferencaAbsoluta(cobranca, transacao).compareTo(tolerancia) <= 0;
    }

    private static BigDecimal diferencaAbsoluta(Cobranca cobranca, Transacao transacao) {
        return transacao.valor().subtract(cobranca.valor()).abs();
    }
}
