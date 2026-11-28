package br.com.conciliador.web;

import br.com.conciliador.web.conta.LimiteTentativas;
import br.com.conciliador.web.conta.RepositorioUsuarios;
import br.com.conciliador.web.conta.RotasConta;
import br.com.conciliador.web.conta.Sessoes;
import br.com.conciliador.web.conta.Usuario;
import br.com.conciliador.web.historico.ConciliacaoRegistrada;
import br.com.conciliador.web.historico.RepositorioConciliacoes;
import br.com.conciliador.web.historico.ResumoConciliacao;
import br.com.conciliador.web.infra.ArquivosPrivados;
import br.com.conciliador.web.infra.Auditoria;
import br.com.conciliador.web.infra.FonteEstatica;
import br.com.conciliador.web.infra.Http;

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

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

/**
 * Servidor HTTP da interface web do ConciliaPay, sem dependências externas.
 *
 * <p>Rotas da API (respostas em JSON, UTF-8). Todas exigem login, exceto {@code GET /api/saude} e
 * {@code POST /api/sessao}; as de conta e usuários estão em {@link RotasConta}.</p>
 * <ul>
 *     <li>{@code POST /api/arquivos/validar?tipo=cobrancas|extrato&nome=arquivo.csv}: corpo é o CSV;
 *     responde {@code {"registros": n}} ou 422 com o erro e a linha.</li>
 *     <li>{@code POST /api/conciliacoes}: formulário {@code application/x-www-form-urlencoded} com
 *     {@code cobrancas}, {@code extrato} (conteúdo dos CSVs), {@code nomeCobrancas}, {@code nomeExtrato}
 *     e, opcionais, {@code tolerancia} e {@code dataReferencia} (aaaa-mm-dd).</li>
 *     <li>{@code GET /api/conciliacoes}: histórico (mais recentes primeiro).</li>
 *     <li>{@code GET /api/conciliacoes/{id}}: resultado completo.</li>
 *     <li>{@code GET /api/conciliacoes/{id}/csv}: exportação CSV do resultado.</li>
 *     <li>{@code GET /api/configuracoes}: configurações da empresa; {@code PUT} (só administradores, campo
 *     {@code toleranciaPadrao}) altera.</li>
 * </ul>
 * <p>Fora de {@code /api}, serve o frontend compilado (SPA): da pasta informada ou de dentro do jar.</p>
 *
 * <p>Com um diretório de dados, conciliações, usuários e auditoria ficam em disco; sem ele, tudo fica
 * em memória (usado nos testes).</p>
 */
public final class ServidorWeb {

    static final ZoneId FUSO_BRASILIA = ZoneId.of("America/Sao_Paulo");
    /** Limite por arquivo CSV, igual ao informado na tela de envio. */
    static final int TAMANHO_MAXIMO_ARQUIVO = 10 * 1024 * 1024;
    /**
     * Corpo do formulário da conciliação: dois CSVs codificados em {@code application/x-www-form-urlencoded},
     * em que cada byte pode virar até 3 caracteres ({@code /} vira {@code %2F}), mais os campos pequenos.
     * O tamanho de cada arquivo é conferido depois de decodificado.
     */
    static final int TAMANHO_MAXIMO_FORMULARIO = 2 * 3 * TAMANHO_MAXIMO_ARQUIVO + 64 * 1024;

    private static final Set<String> METODOS_SEGUROS = Set.of("GET", "HEAD", "OPTIONS");

    /**
     * Só recursos do próprio servidor (o frontend não carrega nada de fora, nem a fonte). Imagens também
     * aceitam {@code data:}, porque o Vite embute os ícones pequenos assim.
     */
    static final String POLITICA_DE_CONTEUDO = String.join("; ",
            "default-src 'self'",
            "img-src 'self' data:",
            "object-src 'none'",
            "base-uri 'none'",
            "form-action 'self'",
            "frame-ancestors 'none'");
    private static final SecureRandom ALEATORIO = new SecureRandom();
    private static final Map<String, String> TIPOS_CONTEUDO = Map.of(
            "html", "text/html; charset=utf-8",
            "js", "text/javascript; charset=utf-8",
            "css", "text/css; charset=utf-8",
            "svg", "image/svg+xml",
            "png", "image/png",
            "json", "application/json; charset=utf-8",
            "ico", "image/x-icon",
            "woff2", "font/woff2",
            "woff", "font/woff"
    );

    /**
     * @param porta          porta TCP (0 escolhe uma livre)
     * @param estatico       pasta do frontend compilado, ou {@code null} para usar o embutido no jar
     * @param dados          pasta de dados, ou {@code null} para manter tudo só em memória
     * @param cookieSeguro   marca o cookie de sessão como {@code Secure} (exige HTTPS fora de localhost)
     * @param confiarNoProxy lê o IP do cliente do {@code X-Forwarded-For} (só atrás de um proxy confiável)
     */
    public record Opcoes(int porta, Path estatico, Path dados, boolean cookieSeguro, boolean confiarNoProxy) {

        /** Opções para testes e uso local: em memória, cookie seguro, sem proxy. */
        public static Opcoes emMemoria(int porta, Path estatico) {
            return new Opcoes(porta, estatico, null, true, false);
        }
    }

    private final HttpServer servidor;
    private final FonteEstatica estatico;
    /** Resumos do histórico, do mais antigo para o mais recente. */
    private final List<ResumoConciliacao> historico = new CopyOnWriteArrayList<>();
    /**
     * Resultados completos: todos, quando não há pasta de dados; senão, só os abertos por último, porque o
     * resto é recarregado do disco sob demanda (o histórico não precisa caber na memória).
     */
    private final Map<String, ConciliacaoRegistrada> resultados;
    private final LeitorCsv leitor = new LeitorCsv();
    private final RepositorioConciliacoes repositorio;
    private final RepositorioUsuarios usuarios;
    private final RepositorioConfiguracoes configuracoes;
    private final Auditoria auditoria;
    private final RotasConta conta;
    private final boolean confiarNoProxy;

    /** Servidor com tudo em memória. */
    public ServidorWeb(int porta, Path diretorioEstatico) throws IOException {
        this(Opcoes.emMemoria(porta, diretorioEstatico));
    }

    public ServidorWeb(Opcoes opcoes) throws IOException {
        this.estatico = opcoes.estatico() != null ? FonteEstatica.pasta(opcoes.estatico()) : FonteEstatica.classpath();
        this.confiarNoProxy = opcoes.confiarNoProxy();
        Clock relogio = Clock.system(FUSO_BRASILIA);
        Path dados = opcoes.dados() == null ? null : opcoes.dados().toAbsolutePath().normalize();
        if (dados != null) {
            ArquivosPrivados.criarPasta(dados);
            ArquivosPrivados.restringir(dados, "rwx------"); // também se a pasta já existia com permissões abertas
            RepositorioConciliacoes.migrarLayoutAntigo(dados, dados.resolve("conciliacoes"));
        }
        this.repositorio = dados == null ? null : new RepositorioConciliacoes(dados.resolve("conciliacoes"));
        this.usuarios = new RepositorioUsuarios(dados == null ? null : dados.resolve("usuarios.properties"));
        this.configuracoes = new RepositorioConfiguracoes(dados == null ? null : dados.resolve("configuracoes.properties"));
        this.auditoria = new Auditoria(dados == null ? null : dados.resolve("auditoria.log"), relogio);
        this.conta = new RotasConta(usuarios, new Sessoes(relogio), new LimiteTentativas(relogio), auditoria,
                opcoes.cookieSeguro());
        this.resultados = repositorio == null ? new ConcurrentHashMap<>() : Collections.synchronizedMap(new CacheRecentes(8));
        if (repositorio != null) {
            historico.addAll(repositorio.carregarResumos());
        }
        this.servidor = HttpServer.create(new InetSocketAddress(opcoes.porta()), 0);
        this.servidor.createContext("/", this::atender);
        this.servidor.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
    }

    /**
     * Variáveis de ambiente: {@code PORT} (8080), {@code CONCILIAPAY_DADOS} (dados),
     * {@code CONCILIAPAY_COOKIE_SEGURO} (true) e {@code CONCILIAPAY_PROXY_CONFIAVEL} (false).
     */
    public static void main(String[] args) throws IOException {
        Map<String, String> ambiente = System.getenv();
        int porta = Integer.parseInt(ambiente.getOrDefault("PORT", "8080"));
        // Pasta passada como argumento > frontend embutido no jar > frontend/dist (rodando do código-fonte).
        Path estatico = args.length > 0 ? Path.of(args[0]) : null;
        if (estatico == null && FonteEstatica.classpath() == null && Files.isDirectory(Path.of("frontend/dist"))) {
            estatico = Path.of("frontend/dist");
        }
        Path dados = Path.of(ambiente.getOrDefault("CONCILIAPAY_DADOS", "dados"));
        ServidorWeb web = new ServidorWeb(new Opcoes(porta, estatico, dados,
                Boolean.parseBoolean(ambiente.getOrDefault("CONCILIAPAY_COOKIE_SEGURO", "true")),
                Boolean.parseBoolean(ambiente.getOrDefault("CONCILIAPAY_PROXY_CONFIAVEL", "false"))));
        web.iniciar();
        System.out.println("ConciliaPay em http://localhost:" + web.porta());
        System.out.println("Interface: " + (web.estatico == null
                ? "não encontrada (rode 'npm run build' em frontend/ ou 'mvn package')"
                : web.estatico.descricao()));
        System.out.println("Dados: " + dados.toAbsolutePath().normalize() + " (" + web.historico.size()
                + " conciliação(ões) no histórico)");
        if (web.usuarios.vazio()) {
            System.out.println("Nenhum usuário cadastrado. Crie o primeiro administrador com:");
            System.out.println("  java -jar " + caminhoDoJar() + " usuarios criar --email voce@empresa.com --nome \"Seu nome\" --admin");
            System.out.println("  (no Docker: docker compose exec app java -jar /app/conciliapay.jar usuarios criar ...)");
        }
    }

    /** Caminho do jar em execução, para as instruções no terminal. */
    private static String caminhoDoJar() {
        try {
            Path origem = Path.of(ServidorWeb.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (origem.toString().endsWith(".jar")) {
                return origem.toString().contains(" ") ? "\"" + origem + "\"" : origem.toString();
            }
        } catch (Exception e) {
            // sem acesso à origem da classe: usa o caminho padrão do build
        }
        return "target/conciliador-pagamentos-1.0.0-SNAPSHOT.jar";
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

    /** Para testes e para a ferramenta de administração. */
    RepositorioUsuarios usuarios() {
        return usuarios;
    }

    private void atender(HttpExchange troca) throws IOException {
        // Sem try-with-resources: os catch precisam responder antes de a troca ser fechada.
        try {
            String caminho = troca.getRequestURI().getPath();
            adicionarCabecalhosDeSeguranca(troca, caminho);
            if (caminho.startsWith("/api/")) {
                atenderApi(troca, caminho);
            } else {
                servirEstatico(troca, caminho);
            }
        } catch (Http.Erro e) {
            Http.responderJson(troca, e.status, Map.of("erro", Map.of("mensagem", e.getMessage())));
        } catch (RuntimeException e) {
            e.printStackTrace();
            Http.responderJson(troca, 500, Map.of("erro", Map.of("mensagem", "Erro inesperado no servidor.")));
        } finally {
            troca.close();
        }
    }

    private static void adicionarCabecalhosDeSeguranca(HttpExchange troca, String caminho) {
        var cabecalhos = troca.getResponseHeaders();
        cabecalhos.set("Content-Security-Policy", POLITICA_DE_CONTEUDO);
        cabecalhos.set("X-Content-Type-Options", "nosniff");
        cabecalhos.set("X-Frame-Options", "DENY");
        cabecalhos.set("Referrer-Policy", "no-referrer");
        cabecalhos.set("Permissions-Policy", "camera=(), microphone=(), geolocation=()");
        if (caminho.startsWith("/api/")) {
            // Dados financeiros: nada de cache no navegador nem em proxies.
            cabecalhos.set("Cache-Control", "no-store");
        }
    }

    // ---------------------------------------------------------------- API

    private void atenderApi(HttpExchange troca, String caminho) throws IOException {
        List<String> partes = List.of(caminho.substring("/api/".length()).split("/"));
        String ip = ipCliente(troca);
        if (!METODOS_SEGUROS.contains(troca.getRequestMethod())) {
            verificarOrigem(troca);
        }

        // Rotas públicas.
        if (partes.equals(List.of("saude"))) {
            Http.exigirMetodo(troca, "GET");
            Http.responderJson(troca, 200, Map.of("status", "ok"));
            return;
        }
        if (partes.equals(List.of("sessao")) && "POST".equals(troca.getRequestMethod())) {
            conta.entrar(troca, ip);
            return;
        }

        Usuario usuario = conta.autenticar(troca)
                .orElseThrow(() -> new Http.Erro(401, "Entre com o seu e-mail e senha."));

        if (partes.equals(List.of("sessao"))) {
            conta.sessaoAtual(troca, usuario, ip);
        } else if (partes.equals(List.of("sessao", "senha"))) {
            conta.trocarPropriaSenha(troca, usuario, ip);
        } else if (partes.getFirst().equals("usuarios")) {
            conta.usuarios(troca, usuario, ip, partes);
        } else if (partes.equals(List.of("configuracoes"))) {
            atenderConfiguracoes(troca, usuario, ip);
        } else if (partes.equals(List.of("arquivos", "validar"))) {
            Http.exigirMetodo(troca, "POST");
            validarArquivo(troca);
        } else if (partes.equals(List.of("conciliacoes"))) {
            Http.exigirMetodo(troca, "GET", "POST");
            if ("GET".equals(troca.getRequestMethod())) {
                List<Map<String, Object>> lista = new ArrayList<>();
                for (int i = historico.size() - 1; i >= 0; i--) {
                    lista.add(historico.get(i).paraJson());
                }
                Http.responderJson(troca, 200, Map.of("conciliacoes", lista));
            } else {
                conciliar(troca, usuario, ip);
            }
        } else if (partes.size() == 2 && partes.getFirst().equals("conciliacoes")) {
            Http.exigirMetodo(troca, "GET");
            Http.responderJson(troca, 200, buscar(partes.get(1)).paraJson());
        } else if (partes.size() == 3 && partes.getFirst().equals("conciliacoes") && partes.get(2).equals("csv")) {
            Http.exigirMetodo(troca, "GET");
            exportarCsv(troca, buscar(partes.get(1)), usuario, ip);
        } else {
            throw new Http.Erro(404, "Rota não encontrada.");
        }
    }

    private void atenderConfiguracoes(HttpExchange troca, Usuario usuario, String ip) throws IOException {
        Http.exigirMetodo(troca, "GET", "PUT");
        if ("PUT".equals(troca.getRequestMethod())) {
            RotasConta.exigirAdmin(usuario);
            Map<String, String> campos = Http.formulario(troca, 4096);
            BigDecimal tolerancia = interpretarTolerancia(Http.obrigatorio(campos, "toleranciaPadrao"));
            configuracoes.definirToleranciaPadrao(tolerancia);
            auditoria.registrar(usuario.email(), ip, "CONFIGURACAO_ALTERADA", "toleranciaPadrao=" + tolerancia.toPlainString());
        }
        Http.responderJson(troca, 200, configuracoes.paraJson());
    }

    /**
     * Defesa contra CSRF além do cookie {@code SameSite=Strict}: se o navegador informou a origem,
     * ela precisa ser este mesmo servidor.
     */
    private static void verificarOrigem(HttpExchange troca) {
        String origem = troca.getRequestHeaders().getFirst("Origin");
        if (origem == null) {
            return; // clientes fora do navegador (curl, testes) não mandam Origin e não carregam o cookie sozinhos
        }
        String host = troca.getRequestHeaders().getFirst("Host");
        String autoridade;
        try {
            autoridade = URI.create(origem).getRawAuthority();
        } catch (IllegalArgumentException e) {
            autoridade = null;
        }
        if (host == null || !host.equalsIgnoreCase(autoridade)) {
            throw new Http.Erro(403, "Origem da requisição não permitida.");
        }
    }

    /** IP do cliente; atrás do proxy, o último endereço do {@code X-Forwarded-For} (o que o proxy viu). */
    private String ipCliente(HttpExchange troca) {
        if (confiarNoProxy) {
            String encaminhado = troca.getRequestHeaders().getFirst("X-Forwarded-For");
            if (encaminhado != null && !encaminhado.isBlank()) {
                String[] ips = encaminhado.split(",");
                return ips[ips.length - 1].strip();
            }
        }
        return troca.getRemoteAddress().getAddress().getHostAddress();
    }

    private void validarArquivo(HttpExchange troca) throws IOException {
        Map<String, String> consulta = Http.decodificarFormulario(troca.getRequestURI().getRawQuery());
        String tipo = consulta.getOrDefault("tipo", "");
        String nome = nomeArquivo(consulta.get("nome"), tipo.equals("extrato") ? "extrato.csv" : "cobrancas.csv");
        String conteudo = new String(Http.lerCorpo(troca, TAMANHO_MAXIMO_ARQUIVO), StandardCharsets.UTF_8);
        try {
            int registros = switch (tipo) {
                case "cobrancas" -> lerCobrancas(conteudo, nome).size();
                case "extrato" -> lerTransacoes(conteudo, nome).size();
                default -> throw new Http.Erro(400, "Parâmetro 'tipo' deve ser 'cobrancas' ou 'extrato'.");
            };
            Map<String, Object> corpo = new LinkedHashMap<>();
            corpo.put("arquivo", nome);
            corpo.put("registros", registros);
            Http.responderJson(troca, 200, corpo);
        } catch (ArquivoInvalidoException e) {
            responderErroArquivo(troca, e);
        }
    }

    private void conciliar(HttpExchange troca, Usuario usuario, String ip) throws IOException {
        Map<String, String> campos = Http.formulario(troca, TAMANHO_MAXIMO_FORMULARIO);
        String nomeCobrancas = nomeArquivo(campos.get("nomeCobrancas"), "cobrancas.csv");
        String nomeExtrato = nomeArquivo(campos.get("nomeExtrato"), "extrato.csv");
        String cobrancasCsv = Http.obrigatorio(campos, "cobrancas");
        String extratoCsv = Http.obrigatorio(campos, "extrato");
        if (cobrancasCsv.getBytes(StandardCharsets.UTF_8).length > TAMANHO_MAXIMO_ARQUIVO
                || extratoCsv.getBytes(StandardCharsets.UTF_8).length > TAMANHO_MAXIMO_ARQUIVO) {
            throw new Http.Erro(413, "Cada arquivo deve ter até 10 MB.");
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
            ConciliacaoRegistrada registro = new ConciliacaoRegistrada(novoId(), agora, referencia, tolerancia,
                    nomeCobrancas, nomeExtrato, usuario.nome(), resultado);
            if (repositorio != null) {
                repositorio.salvar(registro, cobrancasCsv, extratoCsv);
            }
            resultados.put(registro.id(), registro);
            historico.add(registro.resumoParaHistorico());
            auditoria.registrar(usuario.email(), ip, "CONCILIACAO_CRIADA",
                    registro.id() + " " + nomeCobrancas + " + " + nomeExtrato);
            Http.responderJson(troca, 201, registro.paraJson());
        } catch (ArquivoInvalidoException e) {
            responderErroArquivo(troca, e);
        } catch (ValidacaoConciliacaoException e) {
            Http.responderJson(troca, 422, Map.of("erro", Map.of("mensagem", e.getMessage())));
        }
    }

    private String novoId() {
        String id;
        do {
            byte[] bytes = new byte[4];
            ALEATORIO.nextBytes(bytes);
            id = HexFormat.of().formatHex(bytes);
        } while (existe(id));
        return id;
    }

    /** Também confere o disco: uma pasta corrompida, ignorada ao carregar, ainda ocupa o ID. */
    private boolean existe(String id) {
        return historico.stream().anyMatch(r -> r.id().equals(id))
                || (repositorio != null && Files.exists(repositorio.diretorio().resolve(id)));
    }

    private void exportarCsv(HttpExchange troca, ConciliacaoRegistrada registro, Usuario usuario, String ip)
            throws IOException {
        StringWriter csv = new StringWriter();
        new RelatorioConciliacao(registro.dataReferencia()).exportarCsv(registro.resultado(), csv);
        String nome = "conciliacao-" + registro.criadaEm().toLocalDate() + ".csv";
        troca.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"" + nome + "\"");
        auditoria.registrar(usuario.email(), ip, "CSV_EXPORTADO", registro.id());
        Http.responder(troca, 200, "text/csv; charset=utf-8", csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    private ConciliacaoRegistrada buscar(String id) {
        ConciliacaoRegistrada emMemoria = resultados.get(id);
        if (emMemoria != null) {
            return emMemoria;
        }
        if (repositorio == null || historico.stream().noneMatch(r -> r.id().equals(id))) {
            throw new Http.Erro(404, "Conciliação não encontrada.");
        }
        ConciliacaoRegistrada carregada;
        try {
            carregada = repositorio.carregar(id).orElseThrow(() -> new Http.Erro(404, "Conciliação não encontrada."));
        } catch (Http.Erro e) {
            throw e;
        } catch (RuntimeException e) {
            System.err.println("Aviso: não foi possível abrir a conciliação " + id + ": " + e.getMessage());
            throw new Http.Erro(500, "Os arquivos salvos desta conciliação estão danificados. Restaure um backup ou "
                    + "faça a conciliação de novo.");
        }
        resultados.put(id, carregada);
        return carregada;
    }

    /** Mapa que guarda só as {@code limite} conciliações usadas mais recentemente. */
    private static final class CacheRecentes extends LinkedHashMap<String, ConciliacaoRegistrada> {
        private final int limite;

        CacheRecentes(int limite) {
            super(16, 0.75f, true);
            this.limite = limite;
        }

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, ConciliacaoRegistrada> maisAntiga) {
            return size() > limite;
        }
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
        Http.responderJson(troca, 422, Map.of("erro", erro));
    }

    // ---------------------------------------------------------------- arquivos estáticos

    private void servirEstatico(HttpExchange troca, String caminho) throws IOException {
        if (estatico == null) {
            throw new Http.Erro(404, "Frontend não compilado. Rode 'npm run build' em frontend/ ou 'mvn package'.");
        }
        Http.exigirMetodo(troca, "GET");
        String nome = caminho.substring(1);
        byte[] conteudo = nome.isEmpty() ? null : estatico.ler(nome);
        if (conteudo == null && caminho.startsWith("/assets/")) {
            // Arquivo de uma versão anterior (ex.: aba aberta antes de uma atualização): devolver o
            // index.html aqui faria o navegador tentar rodar HTML como JavaScript.
            throw new Http.Erro(404, "Arquivo não encontrado.");
        }
        if (conteudo == null) {
            nome = "index.html"; // rotas da SPA
            conteudo = estatico.ler(nome);
            if (conteudo == null) {
                throw new Http.Erro(404, "index.html não encontrado em " + estatico.descricao() + ".");
            }
        }
        String extensao = nome.substring(nome.lastIndexOf('.') + 1);
        if (caminho.startsWith("/assets/")) {
            troca.getResponseHeaders().set("Cache-Control", "public, max-age=31536000, immutable");
        } else {
            // index.html e demais arquivos sem hash no nome: sempre revalidar, para uma atualização valer logo.
            troca.getResponseHeaders().set("Cache-Control", "no-cache");
        }
        Http.responder(troca, 200, TIPOS_CONTEUDO.getOrDefault(extensao, "application/octet-stream"), conteudo);
    }

    // ---------------------------------------------------------------- utilitários

    /** Só o nome do arquivo, sem pastas, para exibição. */
    private static String nomeArquivo(String nome, String padrao) {
        if (nome == null || nome.isBlank()) {
            return padrao;
        }
        String limpo = nome.replace('\\', '/');
        limpo = limpo.substring(limpo.lastIndexOf('/') + 1).strip();
        return limpo.isEmpty() ? padrao : limpo;
    }

    static BigDecimal interpretarTolerancia(String texto) {
        try {
            BigDecimal valor = new BigDecimal(texto.strip().replace(',', '.'));
            if (valor.signum() < 0 || valor.scale() > 2) {
                throw new NumberFormatException();
            }
            return valor;
        } catch (NumberFormatException e) {
            throw new Http.Erro(400, "Tolerância inválida '" + texto + "' (use um valor em reais, ex.: 0,05).");
        }
    }

    private static LocalDate interpretarData(String texto) {
        try {
            return LocalDate.parse(texto.strip());
        } catch (DateTimeParseException e) {
            throw new Http.Erro(400, "Data de referência inválida '" + texto + "' (use aaaa-mm-dd).");
        }
    }
}
