package br.com.conciliador.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Boleto interpretado a partir do código de barras (44 dígitos) ou da linha digitável
 * (47 dígitos bancária, 48 dígitos arrecadação/concessionárias), segundo o layout FEBRABAN.
 *
 * <p>Confere os dígitos verificadores e extrai valor e vencimento embutidos no código.</p>
 */
public final class Boleto {

    public enum Tipo { BANCARIO, ARRECADACAO }

    private static final Pattern FORMATO_NUMERICO = Pattern.compile("[\\d .\\-]+");
    private static final char PREFIXO_ARRECADACAO = '8';

    /** Fator 1000 = 03/07/2000 (base 07/10/1997). Após o fator 9999 (21/02/2025) a contagem reiniciou em 1000. */
    private static final LocalDate BASE_FATOR_ORIGINAL = LocalDate.of(1997, 10, 7);
    private static final LocalDate BASE_FATOR_REINICIADO = LocalDate.of(2022, 5, 29);
    private static final int FATOR_MINIMO = 1000;

    private final Tipo tipo;
    private final String codigoBarras;
    private final boolean digitosValidos;

    private Boleto(Tipo tipo, String codigoBarras, boolean digitosValidos) {
        this.tipo = tipo;
        this.codigoBarras = codigoBarras;
        this.digitosValidos = digitosValidos;
    }

    /**
     * Interpreta o identificador como boleto. Retorna vazio quando ele não tem formato de boleto
     * (contém letras ou não tem 44, 47 ou 48 dígitos).
     */
    public static Optional<Boleto> interpretar(String identificador) {
        if (identificador == null || !FORMATO_NUMERICO.matcher(identificador.strip()).matches()) {
            return Optional.empty();
        }
        String digitos = identificador.replaceAll("\\D", "");
        boolean arrecadacao = !digitos.isEmpty() && digitos.charAt(0) == PREFIXO_ARRECADACAO;
        Tipo tipo = arrecadacao ? Tipo.ARRECADACAO : Tipo.BANCARIO;

        if (digitos.length() == 44) {
            return Optional.of(new Boleto(tipo, digitos, dvGeralValido(tipo, digitos)));
        }
        if (digitos.length() == 47 && !arrecadacao) {
            String codigo = linhaBancariaParaCodigo(digitos);
            return Optional.of(new Boleto(tipo, codigo, camposBancariosValidos(digitos) && dvGeralValido(tipo, codigo)));
        }
        if (digitos.length() == 48 && arrecadacao) {
            String codigo = linhaArrecadacaoParaCodigo(digitos);
            return Optional.of(new Boleto(tipo, codigo,
                    blocosArrecadacaoValidos(digitos, codigo) && dvGeralValido(tipo, codigo)));
        }
        return Optional.empty();
    }

    public Tipo tipo() {
        return tipo;
    }

    /** Código de barras de 44 dígitos (a linha digitável é convertida). */
    public String codigoBarras() {
        return codigoBarras;
    }

    /** Verdadeiro quando todos os dígitos verificadores conferem; falso indica provável erro de digitação. */
    public boolean digitosValidos() {
        return digitosValidos;
    }

    /** Valor embutido no código, quando informado (boletos bancários com valor zero ou arrecadação por referência não têm). */
    public Optional<BigDecimal> valor() {
        String centavos = switch (tipo) {
            case BANCARIO -> codigoBarras.substring(9, 19);
            case ARRECADACAO -> isValorReal() ? codigoBarras.substring(4, 15) : null;
        };
        if (centavos == null || Long.parseLong(centavos) == 0) {
            return Optional.empty();
        }
        return Optional.of(new BigDecimal(centavos).movePointLeft(2));
    }

    /**
     * Vencimento embutido no fator de vencimento (apenas boleto bancário). Como o fator reiniciou em 2025,
     * o mesmo fator corresponde a duas datas; é escolhida a mais próxima de {@code referencia}.
     */
    public Optional<LocalDate> vencimentoMaisProximoDe(LocalDate referencia) {
        if (tipo != Tipo.BANCARIO) {
            return Optional.empty();
        }
        int fator = Integer.parseInt(codigoBarras.substring(5, 9));
        if (fator < FATOR_MINIMO) {
            return Optional.empty(); // 0000 = boleto sem vencimento
        }
        return Stream.of(BASE_FATOR_ORIGINAL.plusDays(fator), BASE_FATOR_REINICIADO.plusDays(fator))
                .min(Comparator.comparingLong(data -> Math.abs(ChronoUnit.DAYS.between(data, referencia))));
    }

    /** Arrecadação: 3º dígito 6 ou 8 = valor em reais; 7 ou 9 = valor de referência (não monetário). */
    private boolean isValorReal() {
        char identificadorValor = codigoBarras.charAt(2);
        return identificadorValor == '6' || identificadorValor == '8';
    }

    // ---- conversão linha digitável -> código de barras -------------------------------------------

    /** {@code AAABC.CCCCX DDDDD.DDDDDY EEEEE.EEEEEZ K UUUUVVVVVVVVVV} -> banco+moeda, K, fator+valor, campo livre. */
    private static String linhaBancariaParaCodigo(String linha) {
        return linha.substring(0, 4) + linha.charAt(32) + linha.substring(33, 47)
                + linha.substring(4, 9) + linha.substring(10, 20) + linha.substring(21, 31);
    }

    /** 4 blocos de 11 dígitos, cada um seguido do seu DV. */
    private static String linhaArrecadacaoParaCodigo(String linha) {
        return linha.substring(0, 11) + linha.substring(12, 23) + linha.substring(24, 35) + linha.substring(36, 47);
    }

    // ---- dígitos verificadores ----------------------------------------------------------------------

    private static boolean camposBancariosValidos(String linha) {
        return modulo10(linha.substring(0, 9)) == digito(linha, 9)
                && modulo10(linha.substring(10, 20)) == digito(linha, 20)
                && modulo10(linha.substring(21, 31)) == digito(linha, 31);
    }

    private static boolean blocosArrecadacaoValidos(String linha, String codigo) {
        for (int bloco = 0; bloco < 4; bloco++) {
            int inicio = bloco * 12;
            if (dvArrecadacao(codigo, linha.substring(inicio, inicio + 11)) != digito(linha, inicio + 11)) {
                return false;
            }
        }
        return true;
    }

    private static boolean dvGeralValido(Tipo tipo, String codigo) {
        return switch (tipo) {
            // DV geral na 5ª posição, módulo 11 (resultados 0, 10 e 11 viram 1)
            case BANCARIO -> modulo11Bancario(codigo.substring(0, 4) + codigo.substring(5)) == digito(codigo, 4);
            // DV geral na 4ª posição; o módulo depende do identificador de valor
            case ARRECADACAO -> dvArrecadacao(codigo, codigo.substring(0, 3) + codigo.substring(4)) == digito(codigo, 3);
        };
    }

    /** Arrecadação: identificador de valor 6/7 usa módulo 10; 8/9 usa módulo 11. Outros valores são inválidos. */
    private static int dvArrecadacao(String codigo, String numero) {
        return switch (codigo.charAt(2)) {
            case '6', '7' -> modulo10(numero);
            case '8', '9' -> modulo11Arrecadacao(numero);
            default -> -1;
        };
    }

    /** Pesos 2,1,2,1... da direita para a esquerda; produtos maiores que 9 têm os algarismos somados. */
    private static int modulo10(String numero) {
        int soma = 0;
        int peso = 2;
        for (int i = numero.length() - 1; i >= 0; i--) {
            int produto = digito(numero, i) * peso;
            soma += produto / 10 + produto % 10;
            peso = peso == 2 ? 1 : 2;
        }
        return (10 - soma % 10) % 10;
    }

    private static int somaModulo11(String numero) {
        int soma = 0;
        int peso = 2;
        for (int i = numero.length() - 1; i >= 0; i--) {
            soma += digito(numero, i) * peso;
            peso = peso == 9 ? 2 : peso + 1;
        }
        return soma;
    }

    private static int modulo11Bancario(String numero) {
        int dv = 11 - somaModulo11(numero) % 11;
        return dv == 0 || dv == 10 || dv == 11 ? 1 : dv;
    }

    private static int modulo11Arrecadacao(String numero) {
        int resto = somaModulo11(numero) % 11;
        return resto == 0 || resto == 1 ? 0 : 11 - resto;
    }

    private static int digito(String numero, int posicao) {
        return numero.charAt(posicao) - '0';
    }
}
