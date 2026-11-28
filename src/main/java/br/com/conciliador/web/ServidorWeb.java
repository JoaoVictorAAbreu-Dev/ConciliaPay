package br.com.conciliador.web;

import br.com.conciliador.arquivo.ArquivoInvalidoException;
import br.com.conciliador.arquivo.LeitorCsv;
import br.com.conciliador.arquivo.RelatorioConciliacao;
import br.com.conciliador.dominio.Cobranca;
import br.com.conciliador.dominio.ResultadoConciliacao;
import br.com.conciliador.dominio.Transacao;
import br.com.conciliador.servico.MotorConciliacao;
import br.com.conciliador.validacao.ValidacaoConciliacaoException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

/**
 * Servidor HTTP da interface web do ConciliaPay, sem dependências externas.
 *
 * <p>Rotas da API (respostas em JSON, UTF-8):</p>
 * <ul>
 *     <li>{@code POST /api/arquivos/validar?tipo=cobrancas|extrato&nome=arquivo.csv}: corpo é o CSV;
 *     responde {@code {"registros": n}} ou 422 com o erro e a linha.</li>
 *     <li>{@code POST /api/conciliacoes}: formulário {@code application/x-www-form-urlencoded} com
 *     {@code cobrancas}, {@code extrato} (conteúdo dos CSVs), {@code nomeCobrancas}, {@code nomeExtrato}
 *     e, opcionais, {@code tolerancia} e {@code dataReferencia} (aaaa-mm-dd).</li>
 *     <li>{@code GET /api/conciliacoes}: histórico (mais recentes primeiro).</li>
 *     <li>{@code GET /api/conciliacoes/{id}}: resultado completo.</li>
 *     <li>{@code GET /api/conciliacoes/{id}/csv}: exportação CSV do resultado.</li>
 * </ul>
 * <p>Fora de {@code /api}, serve os arquivos estáticos do frontend compilado (SPA), quando houver.</p>
 *
 * <p>Com um diretório de dados, cada conciliação é salva em disco ({@link RepositorioConciliacoes}) e o
 * histórico é recarregado ao iniciar. Sem ele, o histórico fica só em memória.</p>
 */
public final class ServidorWeb {

    static final ZoneId FUSO_BRASILIA = ZoneId.of("America/Sao_Paulo");
    /** Limite por arquivo CSV, igual ao informado na tela de envio. */
    static final int TAMANHO_MAXIMO_ARQUIVO = 10 * 1024 * 1024;

    private static final Map<String, String> TIPOS_CONTEUDO = Map.of(
            "html", "text/html; charset=utf-8",
            "js", "text/javascript; charset=utf-8",
            "css", "text/css; charset=utf-8",
            "svg", "image/svg+xml",
            "png", "image/png",
            "json", "application/json; charset=utf-8",
            "ico", "image/x-icon",
            "woff2", "font/woff2"
    );

    private final HttpServer servidor;
    private final FonteEstatica estatico;
    private final List<ConciliacaoRegistrada> historico = new CopyOnWriteArrayList<>();
    private final LeitorCsv leitor = new LeitorCsv();
    private final RepositorioConciliacoes repositorio;

    /** Servidor com histórico só em memória. */
    public ServidorWeb(int porta, Path diretorioEstatico) throws IOException {
        this(porta, diretorioEstatico, null);
    }

    /**
     * @param porta             porta TCP (0 escolhe uma livre)
     * @param diretorioEstatico pasta com o frontend compilado, ou {@code null} para usar o frontend embutido
     *                          no jar (se houver; senão, só a API)
     * @param diretorioDados    pasta onde as conciliações são salvas, ou {@code null} para manter só em memória
     */
    public ServidorWeb(int porta, Path diretorioEstatico, Path diretorioDados) throws IOException {
        this.estatico = diretorioEstatico != null ? FonteEstatica.pasta(diretorioEstatico) : FonteEstatica.classpath();
        this.repositorio = diretorioDados == null ? null : new RepositorioConciliacoes(diretorioDados);
        if (repositorio != null) {
            historico.addAll(repositorio.carregarTodas());
        }
        this.servidor = HttpServer.create(new InetSocketAddress(porta), 0);
        this.servidor.createContext("/", this::atender);
        this.servidor.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
    }

    public static void main(String[] args) throws IOException {
        int porta = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        // Pasta passada como argumento > frontend embutido no jar > frontend/dist (rodando do código-fonte).
        Path estatico = args.length > 0 ? Path.of(args[0]) : null;
        if (estatico == null && FonteEstatica.classpath() == null && Files.isDirectory(Path.of("frontend/dist"))) {
            estatico = Path.of("frontend/dist");
        }
        Path dados = Path.of(System.getenv().getOrDefault("CONCILIAPAY_DADOS", "dados"));
        ServidorWeb web = new ServidorWeb(porta, estatico, dados);
        web.iniciar();
        System.out.println("ConciliaPay em http://localhost:" + web.porta());
        System.out.println("Interface: " + (web.estatico == null
                ? "não encontrada (rode 'npm run build' em frontend/ ou 'mvn package')"
                : web.estatico.descricao()));
        System.out.println("Histórico: " + web.historico.size() + " conciliação(ões) em "
                + web.repositorio.diretorio());
    }

    public void iniciar() {
        servidor.start();
    }

    public void parar() {
        servidor.stop(0);
    }

    public int porta() {
        return servidor.getAddress().getPort();
    }

    private void atender(HttpExchange troca) throws IOException {
        // Sem try-with-resources: os catch precisam responder antes de a troca ser fechada.
        try {
            String caminho = troca.getRequestURI().getPath();
            if (caminho.startsWith("/api/")) {
                atenderApi(troca, caminho);
            } else {
                servirEstatico(troca, caminho);
            }
        } catch (RequisicaoInvalida e) {
            responderJson(troca, e.status, Map.of("erro", Map.of("mensagem", e.getMessage())));
        } catch (RuntimeException e) {
            e.printStackTrace();
            responderJson(troca, 500, Map.of("erro", Map.of("mensagem", "Erro inesperado no servidor.")));
        } finally {
            troca.close();
        }
    }

    // ---------------------------------------------------------------- API

    private void atenderApi(HttpExchange troca, String caminho) throws IOException {
        String metodo = troca.getRequestMethod();
        List<String> partes = List.of(caminho.substring("/api/".length()).split("/"));

        if (partes.equals(List.of("saude"))) {
            exigirMetodo(metodo, "GET");
            responderJson(troca, 200, Map.of("status", "ok"));
        } else if (partes.equals(List.of("arquivos", "validar"))) {
            exigirMetodo(metodo, "POST");
            validarArquivo(troca);
        } else if (partes.equals(List.of("conciliacoes"))) {
            if ("GET".equals(metodo)) {
                List<Map<String, Object>> lista = new ArrayList<>();
                for (int i = historico.size() - 1; i >= 0; i--) {
                    lista.add(historico.get(i).paraResumoJson());
                }
                responderJson(troca, 200, Map.of("conciliacoes", lista));
            } else {
                exigirMetodo(metodo, "POST");
                conciliar(troca);
            }
        } else if (partes.size() == 2 && partes.getFirst().equals("conciliacoes")) {
            exigirMetodo(metodo, "GET");
            responderJson(troca, 200, buscar(partes.get(1)).paraJson());
        } else if (partes.size() == 3 && partes.getFirst().equals("conciliacoes") && partes.get(2).equals("csv")) {
            exigirMetodo(metodo, "GET");
            exportarCsv(troca, buscar(partes.get(1)));
        } else {
            throw new RequisicaoInvalida(404, "Rota não encontrada.");
        }
    }

    private void validarArquivo(HttpExchange troca) throws IOException {
        Map<String, String> consulta = decodificarFormulario(troca.getRequestURI().getRawQuery());
        String tipo = consulta.getOrDefault("tipo", "");
        String nome = nomeArquivo(consulta.get("nome"), tipo.equals("extrato") ? "extrato.csv" : "cobrancas.csv");
        String conteudo = new String(lerCorpo(troca, TAMANHO_MAXIMO_ARQUIVO), StandardCharsets.UTF_8);
        try {
            int registros = switch (tipo) {
                case "cobrancas" -> lerCobrancas(conteudo, nome).size();
                case "extrato" -> lerTransacoes(conteudo, nome).size();
                default -> throw new RequisicaoInvalida(400, "Parâmetro 'tipo' deve ser 'cobrancas' ou 'extrato'.");
            };
            Map<String, Object> corpo = new LinkedHashMap<>();
            corpo.put("arquivo", nome);
            corpo.put("registros", registros);
            responderJson(troca, 200, corpo);
        } catch (ArquivoInvalidoException e) {
            responderErroArquivo(troca, e);
        }
    }

    private void conciliar(HttpExchange troca) throws IOException {
        byte[] corpo = lerCorpo(troca, 3 * TAMANHO_MAXIMO_ARQUIVO);
        Map<String, String> campos = decodificarFormulario(new String(corpo, StandardCharsets.US_ASCII));
        String nomeCobrancas = nomeArquivo(campos.get("nomeCobrancas"), "cobrancas.csv");
        String nomeExtrato = nomeArquivo(campos.get("nomeExtrato"), "extrato.csv");
        String cobrancasCsv = obrigatorio(campos, "cobrancas");
        String extratoCsv = obrigatorio(campos, "extrato");
        if (cobrancasCsv.length() > TAMANHO_MAXIMO_ARQUIVO || extratoCsv.length() > TAMANHO_MAXIMO_ARQUIVO) {
            throw new RequisicaoInvalida(413, "Cada arquivo deve ter até 10 MB.");
        }

        BigDecimal tolerancia = Optional.ofNullable(campos.get("tolerancia")).filter(s -> !s.isBlank())
                .map(ServidorWeb::interpretarTolerancia).orElse(BigDecimal.ZERO);
        LocalDateTime agora = LocalDateTime.now(FUSO_BRASILIA).truncatedTo(ChronoUnit.SECONDS);
        LocalDate referencia = Optional.ofNullable(campos.get("dataReferencia")).filter(s -> !s.isBlank())
                .map(ServidorWeb::interpretarData).orElse(agora.toLocalDate());

        try {
            List<Cobranca> cobrancas = lerCobrancas(cobrancasCsv, nomeCobrancas);
            List<Transacao> transacoes = lerTransacoes(extratoCsv, nomeExtrato);
            ResultadoConciliacao resultado = new MotorConciliacao(tolerancia).conciliar(cobrancas, transacoes);
            ConciliacaoRegistrada registro = new ConciliacaoRegistrada(
                    UUID.randomUUID().toString().substring(0, 8), agora, referencia, nomeCobrancas, nomeExtrato, resultado);
            if (repositorio != null) {
                repositorio.salvar(registro, tolerancia, cobrancasCsv, extratoCsv);
            }
            historico.add(registro);
            responderJson(troca, 201, registro.paraJson());
        } catch (ArquivoInvalidoException e) {
            responderErroArquivo(troca, e);
        } catch (ValidacaoConciliacaoException e) {
            responderJson(troca, 422, Map.of("erro", Map.of("mensagem", e.getMessage())));
        }
    }

    private void exportarCsv(HttpExchange troca, ConciliacaoRegistrada registro) throws IOException {
        StringWriter csv = new StringWriter();
        new RelatorioConciliacao(registro.dataReferencia()).exportarCsv(registro.resultado(), csv);
        String nome = "conciliacao-" + registro.criadaEm().toLocalDate() + ".csv";
        troca.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"" + nome + "\"");
        responder(troca, 200, "text/csv; charset=utf-8", csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    private ConciliacaoRegistrada buscar(String id) {
        return historico.stream().filter(r -> r.id().equals(id)).findFirst()
                .orElseThrow(() -> new RequisicaoInvalida(404, "Conciliação '" + id + "' não encontrada."));
    }

    private List<Cobranca> lerCobrancas(String conteudo, String nome) {
        try {
            return leitor.lerCobrancas(new StringReader(conteudo), nome);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private List<Transacao> lerTransacoes(String conteudo, String nome) {
        try {
            return leitor.lerTransacoes(new StringReader(conteudo), nome);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 422 com o arquivo, a linha e a descrição do problema separados, para a tela destacar a linha. */
    private static void responderErroArquivo(HttpExchange troca, ArquivoInvalidoException e) throws IOException {
        String prefixo = e.origem() + ", linha " + e.linha() + ": ";
        String detalhe = e.getMessage().startsWith(prefixo) ? e.getMessage().substring(prefixo.length()) : e.getMessage();
        Map<String, Object> erro = new LinkedHashMap<>();
        erro.put("arquivo", e.origem());
        erro.put("linha", e.linha());
        erro.put("detalhe", detalhe);
        erro.put("mensagem", e.getMessage());
        responderJson(troca, 422, Map.of("erro", erro));
    }

    // ---------------------------------------------------------------- arquivos estáticos

    private void servirEstatico(HttpExchange troca, String caminho) throws IOException {
        if (estatico == null) {
            throw new RequisicaoInvalida(404, "Frontend não compilado. Rode 'npm run build' em frontend/ ou 'mvn package'.");
        }
        exigirMetodo(troca.getRequestMethod(), "GET");
        String nome = caminho.substring(1);
        byte[] conteudo = nome.isEmpty() ? null : estatico.ler(nome);
        if (conteudo == null) {
            nome = "index.html"; // rotas da SPA
            conteudo = estatico.ler(nome);
            if (conteudo == null) {
                throw new RequisicaoInvalida(404, "index.html não encontrado em " + estatico.descricao() + ".");
            }
        }
        String extensao = nome.substring(nome.lastIndexOf('.') + 1);
        if (caminho.startsWith("/assets/")) {
            troca.getResponseHeaders().set("Cache-Control", "public, max-age=31536000, immutable");
        }
        responder(troca, 200, TIPOS_CONTEUDO.getOrDefault(extensao, "application/octet-stream"), conteudo);
    }

    // ---------------------------------------------------------------- utilitários HTTP

    private static void exigirMetodo(String metodo, String esperado) {
        if (!esperado.equals(metodo)) {
            throw new RequisicaoInvalida(405, "Método " + metodo + " não permitido.");
        }
    }

    private static byte[] lerCorpo(HttpExchange troca, int limite) throws IOException {
        try (InputStream entrada = troca.getRequestBody()) {
            ByteArrayOutputStream saida = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int lidos;
            while ((lidos = entrada.read(buffer)) != -1) {
                if (saida.size() + lidos > limite) {
                    throw new RequisicaoInvalida(413, "Arquivo maior que 10 MB.");
                }
                saida.write(buffer, 0, lidos);
            }
            return saida.toByteArray();
        }
    }

    static Map<String, String> decodificarFormulario(String bruto) {
        Map<String, String> campos = new HashMap<>();
        if (bruto == null || bruto.isEmpty()) {
            return campos;
        }
        for (String par : bruto.split("&")) {
            int igual = par.indexOf('=');
            String chave = igual < 0 ? par : par.substring(0, igual);
            String valor = igual < 0 ? "" : par.substring(igual + 1);
            campos.put(URLDecoder.decode(chave, StandardCharsets.UTF_8), URLDecoder.decode(valor, StandardCharsets.UTF_8));
        }
        return campos;
    }

    private static String obrigatorio(Map<String, String> campos, String nome) {
        String valor = campos.get(nome);
        if (valor == null || valor.isBlank()) {
            throw new RequisicaoInvalida(400, "Campo '" + nome + "' é obrigatório.");
        }
        return valor;
    }

    /** Só o nome do arquivo, sem pastas, para exibição. */
    private static String nomeArquivo(String nome, String padrao) {
        if (nome == null || nome.isBlank()) {
            return padrao;
        }
        String limpo = nome.replace('\\', '/');
        limpo = limpo.substring(limpo.lastIndexOf('/') + 1).strip();
        return limpo.isEmpty() ? padrao : limpo;
    }

    private static BigDecimal interpretarTolerancia(String texto) {
        try {
            BigDecimal valor = new BigDecimal(texto.strip().replace(',', '.'));
            if (valor.signum() < 0) {
                throw new NumberFormatException();
            }
            return valor;
        } catch (NumberFormatException e) {
            throw new RequisicaoInvalida(400, "Tolerância inválida '" + texto + "'.");
        }
    }

    private static LocalDate interpretarData(String texto) {
        try {
            return LocalDate.parse(texto.strip());
        } catch (DateTimeParseException e) {
            throw new RequisicaoInvalida(400, "Data de referência inválida '" + texto + "' (use aaaa-mm-dd).");
        }
    }

    private static void responderJson(HttpExchange troca, int status, Object corpo) throws IOException {
        responder(troca, status, "application/json; charset=utf-8", Json.escrever(corpo).getBytes(StandardCharsets.UTF_8));
    }

    private static void responder(HttpExchange troca, int status, String tipo, byte[] corpo) throws IOException {
        troca.getResponseHeaders().set("Content-Type", tipo);
        troca.sendResponseHeaders(status, corpo.length == 0 ? -1 : corpo.length);
        try (OutputStream saida = troca.getResponseBody()) {
            saida.write(corpo);
        }
    }

    /** Erro de requisição com o status HTTP correspondente. */
    private static final class RequisicaoInvalida extends RuntimeException {
        private final int status;

        RequisicaoInvalida(int status, String mensagem) {
            super(mensagem);
            this.status = status;
        }
    }
}
