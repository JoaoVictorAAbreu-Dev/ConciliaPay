package br.com.conciliador.arquivo;

import br.com.conciliador.dominio.Cobranca;
import br.com.conciliador.dominio.MeioPagamento;
import br.com.conciliador.dominio.Transacao;
import br.com.conciliador.validacao.ValidacaoConciliacaoException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Lê cobranças e transações de arquivos CSV.
 *
 * <p>Formato aceito:</p>
 * <ul>
 *     <li>Primeira linha é o cabeçalho; as colunas são localizadas pelo nome, em qualquer ordem.</li>
 *     <li>Separador {@code ;} ou {@code ,}, detectado pelo cabeçalho.</li>
 *     <li>Valores com ponto decimal ({@code 1234.56}); com separador {@code ;} também é aceito
 *     o formato brasileiro ({@code 1.234,56}). No máximo 2 casas decimais; valores ambíguos
 *     como {@code 1.500} são rejeitados.</li>
 *     <li>Campos entre aspas não são suportados e são rejeitados com mensagem explícita.</li>
 *     <li>Datas em {@code aaaa-mm-dd} ou {@code dd/mm/aaaa}.</li>
 *     <li>Meio {@code PIX} ou {@code BOLETO} (sem diferenciar maiúsculas).</li>
 *     <li>Linhas em branco são ignoradas; IDs repetidos no mesmo arquivo são rejeitados.</li>
 * </ul>
 *
 * <p>Cobranças usam a coluna de data {@code data_vencimento}; transações, {@code data_pagamento}.</p>
 */
public final class LeitorCsv {

    public static final String COLUNA_ID = "id";
    public static final String COLUNA_VALOR = "valor";
    public static final String COLUNA_MEIO = "meio";
    public static final String COLUNA_IDENTIFICADOR = "identificador";
    public static final String COLUNA_DATA_VENCIMENTO = "data_vencimento";
    public static final String COLUNA_DATA_PAGAMENTO = "data_pagamento";

    /** {@code 1234}, {@code 1234.5}, {@code 1234.56}: ponto decimal, no máximo 2 casas. */
    private static final Pattern VALOR_PONTO = Pattern.compile("-?\\d+(\\.\\d{1,2})?");
    /** {@code 1234,56} ou {@code 1.234,56}: formato brasileiro; com separador de milhar a vírgula é obrigatória. */
    private static final Pattern VALOR_BR = Pattern.compile("-?(\\d{1,3}(\\.\\d{3})+,\\d{1,2}|\\d+,\\d{1,2})");
    /** {@code 1.500}: pode ser mil e quinhentos (BR) ou 1,5 com 3 casas; rejeitado por segurança. */
    private static final Pattern VALOR_AMBIGUO = Pattern.compile("-?\\d{1,3}(\\.\\d{3})+");

    /** Windows-1252: codificação em que o Excel em português salva "CSV (separado por vírgulas)". */
    static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    public List<Cobranca> lerCobrancas(Path arquivo) throws IOException {
        return lerCobrancas(new StringReader(decodificar(Files.readAllBytes(arquivo))), arquivo.toString());
    }

    public List<Transacao> lerTransacoes(Path arquivo) throws IOException {
        return lerTransacoes(new StringReader(decodificar(Files.readAllBytes(arquivo))), arquivo.toString());
    }

    /**
     * UTF-8 quando o arquivo é UTF-8 válido; senão, Windows-1252 (o padrão do Excel no Brasil), em vez de
     * falhar ou trocar os acentos por caracteres inválidos.
     */
    public static String decodificar(byte[] conteudo) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(conteudo))
                    .toString();
        } catch (CharacterCodingException e) {
            return new String(conteudo, WINDOWS_1252);
        }
    }

    public List<Cobranca> lerCobrancas(Reader reader, String origem) throws IOException {
        return ler(reader, origem, COLUNA_DATA_VENCIMENTO, linha -> new Cobranca(
                linha.texto(COLUNA_ID),
                linha.valor(COLUNA_VALOR),
                linha.meio(COLUNA_MEIO),
                linha.data(COLUNA_DATA_VENCIMENTO),
                linha.texto(COLUNA_IDENTIFICADOR)
        ), Cobranca::id);
    }

    public List<Transacao> lerTransacoes(Reader reader, String origem) throws IOException {
        return ler(reader, origem, COLUNA_DATA_PAGAMENTO, linha -> new Transacao(
                linha.texto(COLUNA_ID),
                linha.valor(COLUNA_VALOR),
                linha.meio(COLUNA_MEIO),
                linha.data(COLUNA_DATA_PAGAMENTO),
                linha.texto(COLUNA_IDENTIFICADOR)
        ), Transacao::id);
    }

    /**
     * O {@code reader} pertence a quem chamou e é fechado por ele; por isso o BufferedReader que o
     * envolve não é fechado aqui (fechá-lo fecharia o reader do chamador).
     */
    @SuppressWarnings("resource")
    private <T> List<T> ler(
            Reader reader,
            String origem,
            String colunaData,
            ConversorLinha<T> conversor,
            Function<T, String> extratorId
    ) throws IOException {
        BufferedReader leitor = reader instanceof BufferedReader br ? br : new BufferedReader(reader);

        String cabecalho = leitor.readLine();
        if (cabecalho != null) {
            cabecalho = removerBom(cabecalho); // o BOM só pode aparecer no início do arquivo
        }
        int numeroLinha = 1;
        while (cabecalho != null && cabecalho.isBlank()) {
            cabecalho = leitor.readLine();
            numeroLinha++;
        }
        if (cabecalho == null) {
            throw new ArquivoInvalidoException(origem, numeroLinha, "arquivo vazio, cabeçalho não encontrado.");
        }

        rejeitarAspas(cabecalho, origem, numeroLinha);
        String separador = cabecalho.contains(";") ? ";" : ",";
        Map<String, Integer> colunas = mapearColunas(cabecalho, separador, origem, numeroLinha);
        for (String obrigatoria : List.of(COLUNA_ID, COLUNA_VALOR, COLUNA_MEIO, colunaData, COLUNA_IDENTIFICADOR)) {
            if (!colunas.containsKey(obrigatoria)) {
                throw new ArquivoInvalidoException(origem, numeroLinha,
                        "coluna obrigatória '" + obrigatoria + "' ausente no cabeçalho.");
            }
        }

        List<T> registros = new ArrayList<>();
        Set<String> idsVistos = new HashSet<>();
        String conteudo;
        while ((conteudo = leitor.readLine()) != null) {
            numeroLinha++;
            if (conteudo.isBlank()) {
                continue;
            }
            rejeitarAspas(conteudo, origem, numeroLinha);
            String[] campos = conteudo.split(Pattern.quote(separador), -1);
            if (campos.length != colunas.size()) {
                throw new ArquivoInvalidoException(origem, numeroLinha,
                        "esperado " + colunas.size() + " campos, encontrado " + campos.length + ".");
            }

            Linha linha = new Linha(campos, colunas, separador, origem, numeroLinha);
            T registro;
            try {
                registro = conversor.converter(linha);
            } catch (ValidacaoConciliacaoException e) {
                throw new ArquivoInvalidoException(origem, numeroLinha, e.getMessage());
            }

            String id = extratorId.apply(registro);
            if (!idsVistos.add(id)) {
                throw new ArquivoInvalidoException(origem, numeroLinha, "id '" + id + "' repetido no arquivo.");
            }
            registros.add(registro);
        }
        return registros;
    }

    private Map<String, Integer> mapearColunas(String cabecalho, String separador, String origem, int numeroLinha) {
        String[] nomes = cabecalho.split(Pattern.quote(separador), -1);
        Map<String, Integer> colunas = new HashMap<>();
        for (int i = 0; i < nomes.length; i++) {
            String nome = nomes[i].trim().toLowerCase(Locale.ROOT);
            if (colunas.put(nome, i) != null) {
                throw new ArquivoInvalidoException(origem, numeroLinha, "coluna '" + nome + "' repetida no cabeçalho.");
            }
        }
        return colunas;
    }

    private static void rejeitarAspas(String conteudo, String origem, int numeroLinha) {
        if (conteudo.indexOf('"') >= 0) {
            throw new ArquivoInvalidoException(origem, numeroLinha,
                    "campos entre aspas não são suportados; exporte o CSV sem aspas.");
        }
    }

    private static String removerBom(String texto) {
        return texto.startsWith("﻿") ? texto.substring(1) : texto;
    }

    @FunctionalInterface
    private interface ConversorLinha<T> {
        T converter(Linha linha);
    }

    private record Linha(String[] campos, Map<String, Integer> colunas, String separador, String origem, int numero) {

        String texto(String coluna) {
            return campos[colunas.get(coluna)].trim();
        }

        BigDecimal valor(String coluna) {
            String bruto = texto(coluna);
            if (bruto.isEmpty()) {
                return null; // o construtor do domínio reporta o campo nulo
            }
            boolean aceitaFormatoBr = ";".equals(separador);
            if (VALOR_PONTO.matcher(bruto).matches()) {
                return new BigDecimal(bruto);
            }
            if (aceitaFormatoBr && VALOR_BR.matcher(bruto).matches()) {
                return new BigDecimal(bruto.replace(".", "").replace(',', '.'));
            }
            if (aceitaFormatoBr && VALOR_AMBIGUO.matcher(bruto).matches()) {
                throw erro("valor ambíguo '" + bruto + "': escreva " + bruto + ",00 (milhar) ou use"
                        + " no máximo 2 casas decimais.");
            }
            throw erro("valor inválido '" + bruto + "' (use " + (aceitaFormatoBr ? "1234.56 ou 1.234,56" : "1234.56")
                    + ", com no máximo 2 casas decimais).");
        }

        MeioPagamento meio(String coluna) {
            String bruto = texto(coluna);
            if (bruto.isEmpty()) {
                return null;
            }
            try {
                return MeioPagamento.valueOf(bruto.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw erro("meio de pagamento inválido '" + bruto + "' (use PIX ou BOLETO).");
            }
        }

        LocalDate data(String coluna) {
            String bruto = texto(coluna);
            if (bruto.isEmpty()) {
                return null;
            }
            try {
                return Datas.interpretar(bruto);
            } catch (DateTimeParseException e) {
                throw erro("data inválida '" + bruto + "' na coluna '" + coluna + "' (use " + Datas.FORMATOS_ACEITOS + ").");
            }
        }

        private ArquivoInvalidoException erro(String mensagem) {
            return new ArquivoInvalidoException(origem, numero, mensagem);
        }
    }
}
