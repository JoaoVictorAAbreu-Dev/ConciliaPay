package br.com.conciliador.dominio;

import br.com.conciliador.validacao.ValidadorConciliacao;

/**
 * Inconsistência encontrada nos dados de entrada que não impede a conciliação, mas merece revisão.
 *
 * @param tipo     categoria do alerta
 * @param registro ID da cobrança ou transação envolvida
 * @param mensagem descrição legível do problema
 */
public record Alerta(TipoAlerta tipo, String registro, String mensagem) {

    public Alerta {
        ValidadorConciliacao.validarObrigatorio(tipo, "tipo");
        ValidadorConciliacao.validarTextoObrigatorio(registro, "registro");
        ValidadorConciliacao.validarTextoObrigatorio(mensagem, "mensagem");
    }
}
