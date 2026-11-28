package br.com.conciliador.web;

import br.com.conciliador.dominio.Casamento;
import br.com.conciliador.dominio.Cobranca;
import br.com.conciliador.dominio.Conciliada;
import br.com.conciliador.dominio.Divergente;
import br.com.conciliador.dominio.Orfa;
import br.com.conciliador.dominio.Pendente;
import br.com.conciliador.dominio.ResultadoConciliacao;
import br.com.conciliador.dominio.Transacao;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Conciliação executada pela interface web, com os metadados exibidos no resultado e no histórico.
 *
 * @param id             identificador usado nas URLs da API
 * @param criadaEm       data e hora (Brasília) em que a conciliação foi processada
 * @param dataReferencia data usada para classificar pendências vencidas
 * @param tolerancia     diferença máxima aceita como conciliada
 * @param arquivoCobrancas nome do arquivo de cobranças enviado
 * @param arquivoExtrato   nome do arquivo de extrato enviado
 * @param criadaPor      nome de quem fez a conciliação, ou {@code null} em conciliações anteriores ao login
 * @param resultado      resultado do motor
 */
record ConciliacaoRegistrada(
        String id,
        LocalDateTime criadaEm,
        LocalDate dataReferencia,
        BigDecimal tolerancia,
        String arquivoCobrancas,
        String arquivoExtrato,
        String criadaPor,
        ResultadoConciliacao resultado
) {

    /** Versão resumida, usada na lista do histórico. */
    Map<String, Object> paraResumoJson() {
        Map<String, Object> json = cabecalho();
        json.put("contagens", mapa(
                "conciliadas", resultado.conciliadas().size(),
                "divergentes", resultado.divergentes().size(),
                "orfas", resultado.orfas().size(),
                "pendentes", resultado.pendentes().size()
        ));
        return json;
    }

    /** Versão completa, usada na tela de resultado. */
    Map<String, Object> paraJson() {
        Map<String, Object> json = cabecalho();
        json.put("resumo", resumo());
        json.put("lancamentos", lancamentos());
        json.put("alertas", resultado.alertas().stream()
                .map(a -> mapa("tipo", a.tipo(), "registro", a.registro(), "mensagem", a.mensagem()))
                .toList());
        return json;
    }

    private Map<String, Object> cabecalho() {
        return mapa(
                "id", id,
                "criadaEm", criadaEm.toString(),
                "dataReferencia", dataReferencia.toString(),
                "tolerancia", moeda(tolerancia),
                "criadaPor", criadaPor,
                "arquivos", mapa("cobrancas", arquivoCobrancas, "extrato", arquivoExtrato)
        );
    }

    private Map<String, Object> resumo() {
        List<Conciliada> conciliadas = resultado.conciliadas();
        return mapa(
                "conciliadas", mapa(
                        "quantidade", conciliadas.size(),
                        "total", somar(conciliadas, c -> c.transacao().valor()),
                        "emAtraso", conciliadas.stream().filter(Conciliada::pagoAtrasado).count()),
                "divergentes", mapa(
                        "quantidade", resultado.divergentes().size(),
                        "total", somar(resultado.divergentes(), Divergente::diferenca)),
                "orfas", mapa(
                        "quantidade", resultado.orfas().size(),
                        "total", somar(resultado.orfas(), o -> o.transacao().valor())),
                "pendentes", mapa(
                        "quantidade", resultado.pendentes().size(),
                        "total", somar(resultado.pendentes(), p -> p.cobranca().valor()),
                        "vencidas", resultado.pendentes().stream().filter(p -> p.vencida(dataReferencia)).count())
        );
    }

    /** Lançamentos na ordem exibida: conciliadas, divergentes, órfãs e pendentes. */
    private List<Map<String, Object>> lancamentos() {
        List<Map<String, Object>> linhas = new ArrayList<>();
        for (Conciliada c : resultado.conciliadas()) {
            Map<String, Object> linha = casamento("CONCILIADA", c);
            linha.put("dentroDaTolerancia", c.dentroDaTolerancia());
            linhas.add(linha);
        }
        for (Divergente d : resultado.divergentes()) {
            Map<String, Object> linha = casamento("DIVERGENTE", d);
            linha.put("tipoDivergencia", d.tipo());
            linhas.add(linha);
        }
        for (Orfa o : resultado.orfas()) {
            Transacao t = o.transacao();
            Map<String, Object> linha = base("ORFA", t.meio().name(), t.identificador());
            linha.put("transacao", transacao(t));
            linha.put("motivoOrfa", o.motivo());
            linha.put("motivoOrfaDescricao", o.motivo().descricao());
            linhas.add(linha);
        }
        for (Pendente p : resultado.pendentes()) {
            Cobranca c = p.cobranca();
            Map<String, Object> linha = base("PENDENTE", c.meio().name(), c.identificador());
            linha.put("cobranca", cobranca(c));
            linha.put("diasVencida", p.diasVencida(dataReferencia));
            linha.put("diasParaVencer", p.diasParaVencer(dataReferencia));
            linha.put("faixa", p.faixa(dataReferencia));
            linhas.add(linha);
        }
        return linhas;
    }

    private static Map<String, Object> casamento(String status, Casamento casamento) {
        Cobranca c = casamento.cobranca();
        Map<String, Object> linha = base(status, c.meio().name(), c.identificador());
        linha.put("cobranca", cobranca(c));
        linha.put("transacao", transacao(casamento.transacao()));
        linha.put("diferenca", moeda(casamento.diferenca()));
        linha.put("diasAtraso", casamento.diasAtraso());
        linha.put("atraso", casamento.pagoAtrasado());
        return linha;
    }

    private static Map<String, Object> base(String status, String meio, String identificador) {
        return mapa("status", status, "meio", meio, "identificador", identificador);
    }

    private static Map<String, Object> cobranca(Cobranca c) {
        return mapa("id", c.id(), "valor", moeda(c.valor()), "data", c.dataVencimento().toString());
    }

    private static Map<String, Object> transacao(Transacao t) {
        return mapa("id", t.id(), "valor", moeda(t.valor()), "data", t.dataPagamento().toString());
    }

    private static <T> BigDecimal somar(List<T> itens, Function<T, BigDecimal> valor) {
        return moeda(itens.stream().map(valor).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private static BigDecimal moeda(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_EVEN);
    }

    private static Map<String, Object> mapa(Object... chavesEValores) {
        Map<String, Object> mapa = new LinkedHashMap<>();
        for (int i = 0; i < chavesEValores.length; i += 2) {
            mapa.put((String) chavesEValores[i], chavesEValores[i + 1]);
        }
        return mapa;
    }
}
