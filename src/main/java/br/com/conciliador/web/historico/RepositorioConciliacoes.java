package br.com.conciliador.web.historico;

import br.com.conciliador.web.infra.ArquivosPrivados;

import br.com.conciliador.arquivo.LeitorCsv;
import br.com.conciliador.dominio.Cobranca;
import br.com.conciliador.dominio.ResultadoConciliacao;
import br.com.conciliador.dominio.Transacao;
import br.com.conciliador.servico.MotorConciliacao;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.regex.Pattern;

/**
 * Guarda as conciliações da interface web em disco, para o histórico sobreviver a reinícios do servidor.
 *
 * <p>Cada conciliação vira uma pasta {@code <diretorio>/<id>/} com os dois CSVs enviados e um
 * {@code conciliacao.properties} com os metadados (data, nomes dos arquivos, tolerância e data de
 * referência, autor e quantidades por categoria). A lista do histórico usa só esses metadados; o resultado
 * completo é recalculado pelo {@link MotorConciliacao} (determinístico) quando alguém abre a conciliação.
 * Assim não é preciso um formato próprio para o resultado, e o histórico não precisa caber na memória.</p>
 */
public final class RepositorioConciliacoes {

    private static final Pattern ID_VALIDO = Pattern.compile("[0-9a-f]{8}");
    private static final String METADADOS = "conciliacao.properties";
    private static final String COBRANCAS = "cobrancas.csv";
    private static final String EXTRATO = "extrato.csv";

    private final Path diretorio;
    private final LeitorCsv leitor = new LeitorCsv();

    public RepositorioConciliacoes(Path diretorio) {
        this.diretorio = diretorio.toAbsolutePath().normalize();
    }

    public Path diretorio() {
        return diretorio;
    }

    /**
     * Versões anteriores guardavam cada conciliação direto em {@code dados/<id>/}; hoje ficam em
     * {@code dados/conciliacoes/<id>/}. Move as pastas antigas para o lugar novo.
     */
    public static void migrarLayoutAntigo(Path dados, Path novo) throws IOException {
        List<Path> antigas = new ArrayList<>();
        try (DirectoryStream<Path> pastas = Files.newDirectoryStream(dados)) {
            for (Path pasta : pastas) {
                if (Files.isDirectory(pasta) && ID_VALIDO.matcher(pasta.getFileName().toString()).matches()
                        && Files.isRegularFile(pasta.resolve(METADADOS))) {
                    antigas.add(pasta);
                }
            }
        }
        if (antigas.isEmpty()) {
            return;
        }
        ArquivosPrivados.criarPasta(novo);
        for (Path pasta : antigas) {
            Path destino = novo.resolve(pasta.getFileName());
            if (!Files.exists(destino)) {
                Files.move(pasta, destino, StandardCopyOption.ATOMIC_MOVE);
            }
        }
        System.out.println("Histórico movido para " + novo + " (" + antigas.size() + " conciliação(ões)).");
    }

    /**
     * Grava a conciliação. A pasta é montada num diretório temporário e movida no fim,
     * para que uma falha no meio nunca deixe uma conciliação pela metade no histórico.
     */
    public void salvar(ConciliacaoRegistrada registro, String cobrancasCsv, String extratoCsv) {
        try {
            ArquivosPrivados.criarPasta(diretorio);
            Path temporaria = Files.createTempDirectory(diretorio, ".gravando-");
            ArquivosPrivados.restringir(temporaria, "rwx------");
            Files.writeString(temporaria.resolve(COBRANCAS), cobrancasCsv, StandardCharsets.UTF_8);
            Files.writeString(temporaria.resolve(EXTRATO), extratoCsv, StandardCharsets.UTF_8);

            Properties meta = new Properties();
            meta.setProperty("id", registro.id());
            meta.setProperty("criadaEm", registro.criadaEm().toString());
            meta.setProperty("dataReferencia", registro.dataReferencia().toString());
            meta.setProperty("tolerancia", registro.tolerancia().toPlainString());
            if (registro.criadaPor() != null) {
                meta.setProperty("criadaPor", registro.criadaPor());
            }
            meta.setProperty("arquivoCobrancas", registro.arquivoCobrancas());
            meta.setProperty("arquivoExtrato", registro.arquivoExtrato());
            gravarContagens(meta, registro.resumoParaHistorico());
            try (Writer saida = Files.newBufferedWriter(temporaria.resolve(METADADOS), StandardCharsets.UTF_8)) {
                meta.store(saida, "Conciliação ConciliaPay");
            }

            Files.move(temporaria, diretorio.resolve(registro.id()), StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException("Não foi possível salvar a conciliação " + registro.id() + ".", e);
        }
    }

    /**
     * Resumos de todas as conciliações salvas, da mais antiga para a mais recente, sem ler os CSVs.
     * Pastas ilegíveis são ignoradas com um aviso, para um arquivo corrompido não derrubar o servidor.
     * Conciliações de versões anteriores (sem as quantidades nos metadados) são calculadas uma vez e
     * ganham as quantidades no arquivo.
     */
    public List<ResumoConciliacao> carregarResumos() {
        List<ResumoConciliacao> resumos = new ArrayList<>();
        if (!Files.isDirectory(diretorio)) {
            return resumos;
        }
        try (DirectoryStream<Path> pastas = Files.newDirectoryStream(diretorio)) {
            for (Path pasta : pastas) {
                if (!Files.isDirectory(pasta) || !ID_VALIDO.matcher(pasta.getFileName().toString()).matches()) {
                    continue;
                }
                try {
                    resumos.add(carregarResumo(pasta));
                } catch (RuntimeException | IOException e) {
                    System.err.println("Aviso: conciliação ignorada em " + pasta + ": " + e.getMessage());
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Não foi possível ler o histórico em " + diretorio + ".", e);
        }
        resumos.sort(Comparator.comparing(ResumoConciliacao::criadaEm));
        return resumos;
    }

    /** Conciliação completa, recalculada a partir dos CSVs salvos; vazio se o ID não existe. */
    public Optional<ConciliacaoRegistrada> carregar(String id) {
        if (!ID_VALIDO.matcher(id).matches()) {
            return Optional.empty();
        }
        Path pasta = diretorio.resolve(id);
        if (!Files.isRegularFile(pasta.resolve(METADADOS))) {
            return Optional.empty();
        }
        try {
            return Optional.of(carregar(pasta, lerMetadados(pasta)));
        } catch (IOException e) {
            throw new UncheckedIOException("Não foi possível ler a conciliação " + id + ".", e);
        }
    }

    private ResumoConciliacao carregarResumo(Path pasta) throws IOException {
        Properties meta = lerMetadados(pasta);
        if (meta.getProperty("contagem.conciliadas") == null) {
            ResumoConciliacao calculado = carregar(pasta, meta).resumoParaHistorico();
            gravarContagens(meta, calculado);
            ArquivosPrivados.gravarPropriedades(pasta.resolve(METADADOS), meta, "Conciliação ConciliaPay");
            return calculado;
        }
        return new ResumoConciliacao(
                meta.getProperty("id"),
                LocalDateTime.parse(obrigatorio(meta, "criadaEm")),
                LocalDate.parse(obrigatorio(meta, "dataReferencia")),
                new BigDecimal(obrigatorio(meta, "tolerancia")),
                obrigatorio(meta, "arquivoCobrancas"),
                obrigatorio(meta, "arquivoExtrato"),
                meta.getProperty("criadaPor"),
                Integer.parseInt(obrigatorio(meta, "contagem.conciliadas")),
                Integer.parseInt(obrigatorio(meta, "contagem.divergentes")),
                Integer.parseInt(obrigatorio(meta, "contagem.orfas")),
                Integer.parseInt(obrigatorio(meta, "contagem.pendentes")));
    }

    private static Properties lerMetadados(Path pasta) throws IOException {
        Properties meta = new Properties();
        try (Reader entrada = Files.newBufferedReader(pasta.resolve(METADADOS), StandardCharsets.UTF_8)) {
            meta.load(entrada);
        }
        String id = obrigatorio(meta, "id");
        if (!id.equals(pasta.getFileName().toString())) {
            throw new IOException("id '" + id + "' não corresponde à pasta.");
        }
        return meta;
    }

    private static void gravarContagens(Properties meta, ResumoConciliacao resumo) {
        meta.setProperty("contagem.conciliadas", String.valueOf(resumo.conciliadas()));
        meta.setProperty("contagem.divergentes", String.valueOf(resumo.divergentes()));
        meta.setProperty("contagem.orfas", String.valueOf(resumo.orfas()));
        meta.setProperty("contagem.pendentes", String.valueOf(resumo.pendentes()));
    }

    private ConciliacaoRegistrada carregar(Path pasta, Properties meta) throws IOException {
        String id = obrigatorio(meta, "id");
        String nomeCobrancas = obrigatorio(meta, "arquivoCobrancas");
        String nomeExtrato = obrigatorio(meta, "arquivoExtrato");

        List<Cobranca> cobrancas = leitor.lerCobrancas(
                new StringReader(Files.readString(pasta.resolve(COBRANCAS), StandardCharsets.UTF_8)), nomeCobrancas);
        List<Transacao> transacoes = leitor.lerTransacoes(
                new StringReader(Files.readString(pasta.resolve(EXTRATO), StandardCharsets.UTF_8)), nomeExtrato);
        BigDecimal tolerancia = new BigDecimal(obrigatorio(meta, "tolerancia"));
        ResultadoConciliacao resultado = new MotorConciliacao(tolerancia).conciliar(cobrancas, transacoes);

        return new ConciliacaoRegistrada(
                id,
                LocalDateTime.parse(obrigatorio(meta, "criadaEm")),
                LocalDate.parse(obrigatorio(meta, "dataReferencia")),
                tolerancia,
                nomeCobrancas,
                nomeExtrato,
                meta.getProperty("criadaPor"),
                resultado
        );
    }

    private static String obrigatorio(Properties meta, String chave) throws IOException {
        String valor = meta.getProperty(chave);
        if (valor == null || valor.isBlank()) {
            throw new IOException("campo '" + chave + "' ausente em " + METADADOS + ".");
        }
        return valor;
    }
}
