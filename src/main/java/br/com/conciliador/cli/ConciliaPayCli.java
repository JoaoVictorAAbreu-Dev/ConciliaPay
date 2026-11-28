package br.com.conciliador.cli;

import br.com.conciliador.arquivo.ArquivoInvalidoException;
import br.com.conciliador.arquivo.LeitorCsv;
import br.com.conciliador.arquivo.RelatorioConciliacao;
import br.com.conciliador.dominio.Cobranca;
import br.com.conciliador.dominio.ResultadoConciliacao;
import br.com.conciliador.dominio.Transacao;
import br.com.conciliador.servico.MotorConciliacao;
import br.com.conciliador.validacao.ValidacaoConciliacaoException;

import java.io.IOException;
import java.io.PrintStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Ponto de entrada de linha de comando.
 *
 * <pre>
 * java -jar conciliador-pagamentos.jar &lt;cobrancas.csv&gt; &lt;extrato.csv&gt; [--saida resultado.csv]
 * </pre>
 *
 * <p>Códigos de saída: {@value #SUCESSO} sucesso, {@value #ERRO_ARQUIVO} erro de leitura ou validação,
 * {@value #ERRO_USO} argumentos inválidos.</p>
 */
public final class ConciliaPayCli {

    public static final int SUCESSO = 0;
    public static final int ERRO_ARQUIVO = 1;
    public static final int ERRO_USO = 2;

    private static final String USO = """
            Uso: java -jar conciliador-pagamentos.jar <cobrancas.csv> <extrato.csv> [--saida resultado.csv]

              cobrancas.csv  colunas: id;valor;meio;data_vencimento;identificador
              extrato.csv    colunas: id;valor;meio;data_pagamento;identificador
              --saida        grava todas as linhas classificadas em CSV
              --ajuda        mostra esta mensagem
            """;

    private final LeitorCsv leitor = new LeitorCsv();
    private final MotorConciliacao motor = new MotorConciliacao();
    private final RelatorioConciliacao relatorio = new RelatorioConciliacao();

    public static void main(String[] args) {
        System.exit(new ConciliaPayCli().executar(args, System.out, System.err));
    }

    public int executar(String[] args, PrintStream out, PrintStream err) {
        Argumentos argumentos;
        try {
            argumentos = Argumentos.interpretar(args);
        } catch (IllegalArgumentException e) {
            err.println("Erro: " + e.getMessage());
            err.print(USO);
            return ERRO_USO;
        }
        if (argumentos.ajuda()) {
            out.print(USO);
            return SUCESSO;
        }

        try {
            List<Cobranca> cobrancas = leitor.lerCobrancas(argumentos.cobrancas());
            List<Transacao> transacoes = leitor.lerTransacoes(argumentos.extrato());
            ResultadoConciliacao resultado = motor.conciliar(cobrancas, transacoes);

            out.print(relatorio.gerarResumo(resultado));

            if (argumentos.saida() != null) {
                try (Writer writer = Files.newBufferedWriter(argumentos.saida(), StandardCharsets.UTF_8)) {
                    relatorio.exportarCsv(resultado, writer);
                } catch (IOException e) {
                    err.println("Erro: não foi possível gravar o resultado em " + argumentos.saida()
                            + " (verifique se a pasta existe e tem permissão de escrita).");
                    return ERRO_ARQUIVO;
                }
                out.println();
                out.println("Resultado detalhado gravado em " + argumentos.saida());
            }
            return SUCESSO;
        } catch (NoSuchFileException e) {
            err.println("Erro: arquivo não encontrado: " + e.getFile());
            return ERRO_ARQUIVO;
        } catch (IOException e) {
            err.println("Erro de leitura/escrita: " + e.getMessage());
            return ERRO_ARQUIVO;
        } catch (ArquivoInvalidoException | ValidacaoConciliacaoException e) {
            err.println("Erro: " + e.getMessage());
            return ERRO_ARQUIVO;
        }
    }

    private record Argumentos(Path cobrancas, Path extrato, Path saida, boolean ajuda) {

        static Argumentos interpretar(String[] args) {
            Path saida = null;
            List<String> posicionais = new ArrayList<>();
            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                switch (arg) {
                    case "-h", "--ajuda", "--help" -> {
                        return new Argumentos(null, null, null, true);
                    }
                    case "-o", "--saida" -> {
                        if (i + 1 >= args.length) {
                            throw new IllegalArgumentException("'" + arg + "' exige o caminho do arquivo de saída.");
                        }
                        if (saida != null) {
                            throw new IllegalArgumentException("arquivo de saída informado mais de uma vez.");
                        }
                        saida = Path.of(args[++i]);
                    }
                    default -> {
                        if (arg.startsWith("-")) {
                            throw new IllegalArgumentException("opção desconhecida '" + arg + "'.");
                        }
                        posicionais.add(arg);
                    }
                }
            }
            if (posicionais.size() != 2) {
                throw new IllegalArgumentException("informe o arquivo de cobranças e o arquivo de extrato.");
            }
            Path cobrancas = Path.of(posicionais.get(0));
            Path extrato = Path.of(posicionais.get(1));
            if (saida != null && (mesmoArquivo(saida, cobrancas) || mesmoArquivo(saida, extrato))) {
                throw new IllegalArgumentException("o arquivo de saída não pode ser um dos arquivos de entrada ("
                        + saida + ").");
            }
            return new Argumentos(cobrancas, extrato, saida, false);
        }

        /** Compara pelo caminho normalizado e, se os dois existirem, pelo arquivo real (cobre links simbólicos). */
        private static boolean mesmoArquivo(Path a, Path b) {
            if (a.toAbsolutePath().normalize().equals(b.toAbsolutePath().normalize())) {
                return true;
            }
            try {
                return Files.exists(a) && Files.exists(b) && Files.isSameFile(a, b);
            } catch (IOException e) {
                return false;
            }
        }
    }
}
