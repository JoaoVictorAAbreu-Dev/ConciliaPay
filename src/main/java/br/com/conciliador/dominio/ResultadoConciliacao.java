package br.com.conciliador.dominio;

import br.com.conciliador.validacao.ValidadorConciliacao;

import java.util.List;

/**
 * Resultado consolidado da conciliação entre cobranças internas e extrato bancário.
 */
public record ResultadoConciliacao(
        List<Conciliada> conciliadas,
        List<Divergente> divergentes,
        List<Orfa> orfas,
        List<Pendente> pendentes
) {

    public ResultadoConciliacao {
        ValidadorConciliacao.validarListaNaoNulaSemElementosNulos(conciliadas, "conciliadas");
        ValidadorConciliacao.validarListaNaoNulaSemElementosNulos(divergentes, "divergentes");
        ValidadorConciliacao.validarListaNaoNulaSemElementosNulos(orfas, "orfas");
        ValidadorConciliacao.validarListaNaoNulaSemElementosNulos(pendentes, "pendentes");
        conciliadas = List.copyOf(conciliadas);
        divergentes = List.copyOf(divergentes);
        orfas = List.copyOf(orfas);
        pendentes = List.copyOf(pendentes);
    }
}
