package br.com.conciliador.dominio;

import java.util.regex.Pattern;

/**
 * Normaliza identificadores de pagamento para que o mesmo pagamento case independentemente da formatação.
 *
 * <ul>
 *     <li><b>PIX</b>: o {@code txid} diferencia maiúsculas de minúsculas; apenas espaços nas pontas são removidos.</li>
 *     <li><b>BOLETO</b>: quando o identificador é numérico (dígitos com pontos, espaços ou hífens), é reduzido ao
 *     código de barras de 44 dígitos. A linha digitável bancária (47 dígitos) e a de arrecadação/concessionárias
 *     (48 dígitos, iniciada por 8) são convertidas, de modo que linha digitável e código de barras do mesmo boleto
 *     casam entre si. Identificadores não numéricos (ex.: códigos internos) são comparados como estão.</li>
 * </ul>
 *
 * <p>Os dígitos verificadores não são conferidos: a conversão apenas reposiciona os campos.</p>
 */
final class IdentificadorPagamento {

    private static final Pattern FORMATO_NUMERICO = Pattern.compile("[\\d .\\-]+");
    private static final int LINHA_DIGITAVEL_BANCARIA = 47;
    private static final int LINHA_DIGITAVEL_ARRECADACAO = 48;
    private static final char PREFIXO_ARRECADACAO = '8';

    private IdentificadorPagamento() {
    }

    static String normalizar(MeioPagamento meio, String identificador) {
        String limpo = identificador.strip();
        return switch (meio) {
            case PIX -> limpo;
            case BOLETO -> normalizarBoleto(limpo);
        };
    }

    private static String normalizarBoleto(String identificador) {
        if (!FORMATO_NUMERICO.matcher(identificador).matches()) {
            return identificador;
        }
        String digitos = identificador.replaceAll("\\D", "");
        if (digitos.length() == LINHA_DIGITAVEL_BANCARIA) {
            return linhaBancariaParaCodigoDeBarras(digitos);
        }
        if (digitos.length() == LINHA_DIGITAVEL_ARRECADACAO && digitos.charAt(0) == PREFIXO_ARRECADACAO) {
            return linhaArrecadacaoParaCodigoDeBarras(digitos);
        }
        return digitos;
    }

    /**
     * Linha digitável bancária: {@code AAABC.CCCCX DDDDD.DDDDDY EEEEE.EEEEEZ K UUUUVVVVVVVVVV}.
     * Código de barras: banco+moeda (4), DV geral K (1), fator+valor (14) e campo livre (25).
     */
    private static String linhaBancariaParaCodigoDeBarras(String linha) {
        return linha.substring(0, 4)      // banco + moeda
                + linha.charAt(32)        // DV geral
                + linha.substring(33, 47) // fator de vencimento + valor
                + linha.substring(4, 9)   // campo livre, parte 1 (sem DV do campo 1)
                + linha.substring(10, 20) // campo livre, parte 2 (sem DV do campo 2)
                + linha.substring(21, 31);// campo livre, parte 3 (sem DV do campo 3)
    }

    /** Linha de arrecadação: 4 blocos de 11 dígitos, cada um seguido do seu DV. */
    private static String linhaArrecadacaoParaCodigoDeBarras(String linha) {
        return linha.substring(0, 11) + linha.substring(12, 23) + linha.substring(24, 35) + linha.substring(36, 47);
    }
}
