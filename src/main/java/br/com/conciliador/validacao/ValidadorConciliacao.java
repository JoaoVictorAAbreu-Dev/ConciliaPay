package br.com.conciliador.validacao;

import br.com.conciliador.dominio.ChaveConciliacao;
import br.com.conciliador.dominio.MeioPagamento;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Regras centralizadas de validação das entidades e coleções de entrada da conciliação.
 */
public final class ValidadorConciliacao {

    private ValidadorConciliacao() {
    }

    public static void validarObrigatorio(Object valor, String nomeCampo) {
        if (valor == null) {
            throw new ValidacaoConciliacaoException(
                    "O campo '" + nomeCampo + "' não pode ser nulo."
            );
        }
    }

    public static void validarTextoObrigatorio(String valor, String nomeCampo) {
        if (valor == null || valor.isBlank()) {
            throw new ValidacaoConciliacaoException(
                    "O campo '" + nomeCampo + "' não pode ser nulo ou vazio."
            );
        }
    }

    public static void validarValorMonetarioNaoNegativo(BigDecimal valor, String nomeCampo) {
        validarObrigatorio(valor, nomeCampo);
        if (valor.compareTo(BigDecimal.ZERO) < 0) {
            throw new ValidacaoConciliacaoException(
                    "O campo '" + nomeCampo + "' não pode ser negativo: " + valor
            );
        }
    }

    public static void validarMeio(MeioPagamento meio) {
        validarObrigatorio(meio, "meio");
    }

    public static void validarData(LocalDate data, String nomeCampo) {
        validarObrigatorio(data, nomeCampo);
    }

    public static void validarRegistroFinanceiro(
            String id,
            BigDecimal valor,
            MeioPagamento meio,
            LocalDate data,
            String nomeCampoData,
            String identificador
    ) {
        validarTextoObrigatorio(id, "id");
        validarValorMonetarioNaoNegativo(valor, "valor");
        validarMeio(meio);
        validarData(data, nomeCampoData);
        validarTextoObrigatorio(identificador, "identificador");
    }

    public static void validarMesmaChave(ChaveConciliacao chaveCobranca, ChaveConciliacao chaveTransacao) {
        if (!chaveCobranca.equals(chaveTransacao)) {
            throw new ValidacaoConciliacaoException(
                    "Cobrança e transação com chaves diferentes não podem ser casadas: "
                            + chaveCobranca + " x " + chaveTransacao
            );
        }
    }

    public static <T> void validarListaNaoNulaSemElementosNulos(List<T> itens, String nomeLista) {
        if (itens == null) {
            throw new ValidacaoConciliacaoException(
                    "A lista '" + nomeLista + "' não pode ser nula."
            );
        }
        for (int i = 0; i < itens.size(); i++) {
            if (itens.get(i) == null) {
                throw new ValidacaoConciliacaoException(
                        "A lista '" + nomeLista + "' contém elemento nulo na posição " + i + "."
                );
            }
        }
    }
}
