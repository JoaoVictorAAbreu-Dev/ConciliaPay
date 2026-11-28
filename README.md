# Conciliador de Pagamentos

Motor de conciliação de pagamentos em Java 21 (biblioteca pura com Maven e JUnit 5, sem Spring).

## Estrutura do Projeto

- `br.com.conciliador.dominio`: modelos imutáveis (`Cobranca`, `Transacao`, `MeioPagamento`, `ChaveConciliacao`, `Casamento` → `Conciliada`/`Divergente`, `Orfa` + `MotivoOrfa`, `Pendente` + `FaixaVencimento`, `TipoDivergencia`, `Boleto`, `Alerta` + `TipoAlerta`, `ResultadoConciliacao`).
- `br.com.conciliador.validacao`: validação centralizada (`ValidadorConciliacao`, `ValidacaoConciliacaoException`).
- `br.com.conciliador.servico`: motor de conciliação (`MotorConciliacao`).
- `br.com.conciliador.arquivo`: leitura de CSV (`LeitorCsv`) e relatórios (`RelatorioConciliacao`).
- `br.com.conciliador.cli`: linha de comando (`ConciliaPayCli`).
- `br.com.conciliador.web`: servidor HTTP da interface web (`ServidorWeb`), login e usuários, sem dependências externas.
- `br.com.conciliador.Principal`: ponto de entrada do jar (`servidor`, `usuarios` ou a linha de comando).
- `frontend/`: interface web em React + TypeScript (Vite), implementada a partir do design do Figma.
- `exemplos/`: arquivos CSV de exemplo para testar a linha de comando.

## Regras de Negócio

**Casamento**
1. Cobrança e transação só casam com a mesma chave: meio de pagamento (`PIX` ou `BOLETO`) + identificador.
2. Cada transação do extrato é usada no máximo uma vez.
3. O casamento é feito em três rodadas, para que um valor exato nunca seja "roubado" por outra cobrança da mesma chave:
   1. valor exato;
   2. dentro da tolerância (escolhe a transação de menor diferença);
   3. qualquer valor (vira divergência, com a primeira transação disponível na ordem do extrato).

**Identificadores**
4. Pix: o `txid` diferencia maiúsculas de minúsculas; só os espaços nas pontas são ignorados.
5. Boleto numérico: a formatação (pontos, espaços, hífens) é ignorada e a linha digitável é convertida para o código de barras de 44 dígitos, tanto a bancária (47 dígitos) quanto a de arrecadação/concessionárias (48 dígitos, iniciada por 8). Assim a cobrança emitida com a linha digitável casa com o pagamento registrado pelo código de barras. Os dígitos verificadores não são conferidos.
6. Boleto com identificador não numérico (código interno) é comparado como está.

**Classificação**
7. `Conciliada`: valor igual ou com diferença absoluta até a tolerância (padrão R$ 0,00; `--tolerancia` na linha de comando ou `new MotorConciliacao(tolerancia)` na biblioteca). `dentroDaTolerancia()` indica quando o valor não era idêntico.
8. `Divergente`: valor fora da tolerância. `diferenca()` = recebido - esperado, e `tipo()` = `PAGO_A_MENOR` ou `PAGO_A_MAIOR`.
9. Atraso: `diasAtraso()` = dias corridos entre o vencimento e o pagamento (zero se pago em dia ou adiantado), e `pagoAtrasado()` = `diasAtraso() > 0`. Vale para conciliadas e divergentes.
10. `Orfa`: transação não usada, com `motivo()`:
    - `PAGAMENTO_DUPLICADO`: a cobrança da mesma chave já foi quitada por outra transação;
    - `MEIO_DIVERGENTE`: existe cobrança com o mesmo identificador em outro meio;
    - `SEM_COBRANCA`: nenhuma cobrança com esse identificador.
11. `Pendente`: cobrança sem transação. Em relação a uma data de referência (`--data-referencia`, padrão hoje):
    - `diasVencida()` e `diasParaVencer()`; vencer hoje ainda não é atraso;
    - `faixa()`: `A_VENCER`, `ATE_30_DIAS`, `DE_31_A_60_DIAS`, `DE_61_A_90_DIAS` ou `ACIMA_DE_90_DIAS`. O resumo mostra a inadimplência por faixa.

**Validação de boletos** (`Boleto`, padrão FEBRABAN)
12. Confere os dígitos verificadores da linha digitável e do código de barras: módulo 10 nos campos e módulo 11 no dígito geral (bancário), ou módulo 10/11 conforme o identificador de valor (arrecadação).
13. Extrai o valor embutido e, no bancário, o vencimento pelo fator. O fator reiniciou em 1000 em 22/02/2025, então das duas datas possíveis é escolhida a mais próxima do vencimento da cobrança.
14. Gera `Alerta`s, sem impedir a conciliação:
    - `BOLETO_DIGITO_INVALIDO`: provável erro de digitação (cobrança ou extrato);
    - `BOLETO_VALOR_DIVERGENTE` / `BOLETO_VENCIMENTO_DIVERGENTE`: o código do boleto não bate com a cobrança. Transações não são comparadas, porque o valor pago pode incluir juros, multa ou desconto.

**Integridade**
15. Valores monetários em `BigDecimal`, comparados numericamente (`100.0` = `100.00`).
16. Entradas inválidas (valor negativo, campo nulo, ID ou identificador vazio) lançam `ValidacaoConciliacaoException`.
17. Diferença e atraso são sempre calculados a partir dos dados, e não informados de fora. `Conciliada` e `Divergente` rejeitam pares com chaves diferentes, e `Divergente` rejeita valores iguais.

## Como Rodar os Testes

Na pasta `conciliador-pagamentos`:

```bash
mvn test
```

## Uso pela Linha de Comando

Gere o jar e rode passando o arquivo de cobranças e o extrato:

```bash
mvn package
java -jar target/conciliador-pagamentos-1.0.0-SNAPSHOT.jar exemplos/cobrancas.csv exemplos/extrato.csv --saida resultado.csv

# aceitando até 5 centavos de diferença como conciliado
java -jar target/conciliador-pagamentos-1.0.0-SNAPSHOT.jar exemplos/cobrancas.csv exemplos/extrato.csv --tolerancia 0,05

# situação das pendências em uma data específica (padrão: hoje)
java -jar target/conciliador-pagamentos-1.0.0-SNAPSHOT.jar exemplos/cobrancas.csv exemplos/extrato.csv --data-referencia 27/11/2026
```

O resumo sai no terminal:

```text
=== Resultado da conciliação ===
Data de referência: 2026-11-27
Conciliadas:    3   recebido R$ 1.490,80 (1 em atraso)
Divergentes:    1   diferença líquida R$ -10,00
Órfãs:          1   recebido sem cobrança R$ 75,00
Pendentes:      3   a receber R$ 424,90 (1 vencida, R$ 59,90)
Alertas:        1   revisar os dados abaixo

Alertas
  cobrança C07: dígitos verificadores do boleto não conferem (possível erro de digitação).
...
Inadimplência por faixa
  31 a 60 dias        1   R$ 59,90
```

Com `--saida` (ou `-o`), todas as linhas classificadas são gravadas em CSV, com as colunas
`status;id_cobranca;id_transacao;meio;identificador;valor_esperado;valor_recebido;diferenca;data_vencimento;data_pagamento;pago_atrasado;dias_atraso;observacao`. A `observacao` traz o tipo da divergência, o motivo da órfã, `DENTRO_DA_TOLERANCIA` ou, para pendentes, a faixa de vencimento (com `dias_atraso` = dias vencida na data de referência).

No CSV de saída, campos com `;` ou aspas vêm entre aspas, e textos iniciados por `=`, `+`, `-` ou `@` recebem um `'` na frente para não virarem fórmula no Excel. O arquivo de saída não pode ser um dos arquivos de entrada.

Códigos de saída: `0` sucesso, `1` erro de leitura/validação de arquivo, `2` argumentos inválidos.

### Formato dos arquivos de entrada

| Arquivo   | Colunas obrigatórias                                  |
|-----------|-------------------------------------------------------|
| Cobranças | `id`, `valor`, `meio`, `data_vencimento`, `identificador` |
| Extrato   | `id`, `valor`, `meio`, `data_pagamento`, `identificador`  |

- A primeira linha é o cabeçalho; as colunas podem estar em qualquer ordem.
- Separador `;` ou `,` (detectado pelo cabeçalho). Codificação UTF-8 (BOM aceito) ou Windows-1252, a do
  "CSV (separado por vírgulas)" do Excel em português (detectada automaticamente).
- Valor com ponto (`1234.56`) ou, com separador `;`, no formato brasileiro (`1.234,56`), sempre com no máximo 2 casas decimais. Valores ambíguos como `1.500` (mil e quinhentos ou 1,5?) são rejeitados: escreva `1.500,00` ou `1500`.
- Data em `aaaa-mm-dd` ou `dd/mm/aaaa`. Meio `PIX` ou `BOLETO`.
- Linhas em branco são ignoradas. Campos entre aspas não são suportados e geram erro.
- Erros indicam arquivo e linha (ex.: `extrato.csv, linha 3: valor inválido 'abc'.`), e IDs repetidos no mesmo arquivo são rejeitados.

## Interface Web

A interface (envio de arquivos, resultado, detalhe do lançamento, histórico, configurações e tema escuro)
fica em `frontend/` e conversa com o `ServidorWeb`, que usa o mesmo `MotorConciliacao` da linha de comando.
Para uso em uma empresa, veja [Implantação](#implantação).

### Rodando na sua máquina

Precisa só de Java 21+ e Maven: o `mvn package` baixa o Node, compila a interface e a coloca dentro do jar.

```bash
mvn package
# primeiro administrador (a senha é digitada no terminal, sem aparecer)
java -jar target/conciliador-pagamentos-1.0.0-SNAPSHOT.jar usuarios criar --email voce@empresa.com --nome "Seu nome" --admin
java -jar target/conciliador-pagamentos-1.0.0-SNAPSHOT.jar servidor
# abra http://localhost:8080
```

- `mvn package -Dpular.frontend=true` gera o jar sem a interface (mais rápido, para mexer só no Java).
- O Node fica em `~/.cache/conciliapay-node` (o plugin do Maven perde arquivos ao extrair em pastas com
  acento, como "Área de trabalho"). Se a sua pasta pessoal tiver acento, use `-Dnode.dir=/outra/pasta`.
- Para desenvolver a interface com recarga automática, deixe o servidor rodando e use `npm run dev` em
  `frontend/` (abre em http://localhost:5173 e repassa `/api` para a porta 8080).

Variáveis de ambiente do servidor:

| Variável | Padrão | Uso |
| --- | --- | --- |
| `PORT` | `8080` | Porta HTTP. |
| `CONCILIAPAY_DADOS` | `dados` | Pasta de dados (permissão 700). |
| `CONCILIAPAY_COOKIE_SEGURO` | `true` | Cookie de sessão só por HTTPS. Os navegadores aceitam em `http://localhost`; para acessar por HTTP pela rede interna, use `false`. |
| `CONCILIAPAY_PROXY_CONFIAVEL` | `false` | Lê o IP do cliente do `X-Forwarded-For`. Só use `true` atrás de um proxy (o Docker Compose já faz isso). |

### Usuários e acesso

- Todas as telas e rotas da API exigem login, exceto `GET /api/saude`.
- **Administrador**: concilia, gerencia usuários (criar, desativar, redefinir senha, mudar papel) e a
  tolerância padrão em Configurações. **Operador**: concilia e consulta o histórico.
- Senhas com pelo menos 10 caracteres, guardadas com PBKDF2-HMAC-SHA256 (600 mil iterações).
- Sessão em cookie `HttpOnly`, `Secure` e `SameSite=Strict`; expira após 8 h sem uso ou 24 h desde o login.
  Reiniciar o servidor encerra as sessões.
- Cinco senhas erradas para o mesmo e-mail e IP bloqueiam o login por 15 minutos.
- Pelo terminal: `java -jar app.jar usuarios listar | criar | redefinir-senha | desativar | ativar`
  (o servidor em execução percebe as mudanças).

### Onde ficam os dados

```text
dados/
├── conciliacoes/<id>/       CSVs enviados + conciliacao.properties (data, arquivos, tolerância, autor)
├── usuarios.properties      contas (hash das senhas, nunca a senha)
├── configuracoes.properties tolerância padrão
└── auditoria.log            quem fez o quê: logins, falhas, conciliações, exportações, mudanças de usuários
```

A lista do histórico usa só os metadados; o resultado completo é recalculado com o motor atual quando alguém
abre a conciliação (se as regras do motor mudarem, ela passa a mostrar o resultado pelas regras novas). Na
memória ficam só os resumos e as últimas conciliações abertas, então o histórico pode crescer sem pesar. Para apagar uma conciliação, apague a
subpasta. Conciliações gravadas direto em `dados/<id>/` por versões anteriores são movidas sozinhas para
`dados/conciliacoes/`. A pasta `dados/` não vai para o git.

### API

| Rota | Descrição |
| --- | --- |
| `GET /api/saude` | Verificação de saúde (sem login). |
| `POST /api/sessao` | Login (`email`, `senha`); `GET` devolve o usuário atual; `DELETE` sai. |
| `POST /api/sessao/senha` | Troca a própria senha (`senhaAtual`, `novaSenha`). |
| `GET/POST /api/usuarios`, `PATCH /api/usuarios/{id}` | Só administradores: lista, cria (`email`, `nome`, `papel`, `senha`) e altera (`nome`, `papel`, `ativo`, `senha`). |
| `GET/PUT /api/configuracoes` | Tolerância padrão (`toleranciaPadrao`); só administradores alteram. |
| `POST /api/arquivos/validar?tipo=cobrancas\|extrato&nome=...` | Valida um CSV (corpo) e conta os registros; erro 422 traz arquivo, linha e detalhe. |
| `POST /api/conciliacoes` | Formulário com `cobrancas`, `extrato`, `nomeCobrancas`, `nomeExtrato` e, opcionais, `tolerancia` e `dataReferencia`. |
| `GET /api/conciliacoes` | Histórico, mais recentes primeiro. |
| `GET /api/conciliacoes/{id}` | Resultado completo (resumo e lançamentos). |
| `GET /api/conciliacoes/{id}/csv` | Exportação CSV (mesmo formato do `--saida` da linha de comando). |

Formulários em `application/x-www-form-urlencoded`. Requisições que alteram dados vindas de outra origem
(`Origin` diferente do servidor) são recusadas. Todas as respostas levam `Content-Security-Policy`,
`X-Frame-Options`, `X-Content-Type-Options` e `Referrer-Policy`; as da API, `Cache-Control: no-store`.

## Implantação

Em um servidor Linux com Docker e Docker Compose. O app roda sem privilégios, só na rede interna do Compose;
o [Caddy](https://caddyserver.com) recebe a internet e emite o certificado HTTPS sozinho.

1. **DNS**: aponte um domínio (ex.: `conciliapay.suaempresa.com.br`) para o IP do servidor e libere as
   portas 80 e 443 no firewall.
2. **Código e configuração**:
   ```bash
   git clone https://github.com/JoaoVictorAAbreu-Dev/ConciliaPay.git /opt/conciliapay
   cd /opt/conciliapay
   cp .env.exemplo .env                          # edite DOMINIO
   ```
3. **Subir** (a primeira vez compila tudo e roda os testes, alguns minutos):
   ```bash
   docker compose up -d --build
   docker compose ps                             # app deve aparecer "healthy"
   ```
4. **Primeiro administrador**:
   ```bash
   docker compose exec app java -jar /app/conciliapay.jar usuarios criar --email voce@empresa.com --nome "Seu nome" --admin
   ```
   Depois, crie os demais usuários pela tela **Configurações**.
5. **Backup diário** (`crontab -e` no servidor):
   ```cron
   0 2 * * * cd /opt/conciliapay && mkdir -p backups && scripts/backup.sh >> backups/backup.log 2>&1
   ```
   O `scripts/backup.sh` gera `backups/conciliapay-AAAA-MM-DD-HHMMSS.tar.gz` sem parar o app, confere o
   arquivo e apaga backups com mais de 30 dias (`CONCILIAPAY_BACKUP_DIAS`). **Copie os backups para fora do
   servidor** (outro disco ou o storage da empresa): eles contêm os CSVs financeiros e os hashes das senhas,
   então guarde-os com o mesmo cuidado.
6. **Restaurar**: `scripts/restaurar.sh backups/conciliapay-....tar.gz`. Antes de substituir, ele faz um
   backup dos dados atuais.
7. **Atualizar para uma versão nova**:
   ```bash
   git pull && docker compose up -d --build
   ```

Logs: `docker compose logs -f app`. Auditoria: `docker compose exec app cat /dados/auditoria.log`.

Para testar tudo na sua máquina antes de ir para o servidor, use `DOMINIO=localhost` no `.env`: o Caddy
cria um certificado local e o navegador pede uma confirmação.

## Exemplo de Uso como Biblioteca

```java
import br.com.conciliador.dominio.Cobranca;
import br.com.conciliador.dominio.MeioPagamento;
import br.com.conciliador.dominio.ResultadoConciliacao;
import br.com.conciliador.dominio.Transacao;
import br.com.conciliador.servico.MotorConciliacao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public class ExemploUso {
    public static void main(String[] args) {
        LocalDate vencimento = LocalDate.of(2026, 11, 20);

        List<Cobranca> cobrancas = List.of(
                new Cobranca("C1", new BigDecimal("150.00"), MeioPagamento.PIX, vencimento, "txid-123"),
                new Cobranca("C2", new BigDecimal("200.00"), MeioPagamento.BOLETO, vencimento, "34191.00001")
        );

        List<Transacao> extrato = List.of(
                new Transacao("T1", new BigDecimal("150.00"), MeioPagamento.PIX, vencimento.plusDays(2), "txid-123"),
                new Transacao("T2", new BigDecimal("190.00"), MeioPagamento.BOLETO, vencimento, "34191.00001")
        );

        MotorConciliacao motor = new MotorConciliacao();
        ResultadoConciliacao resultado = motor.conciliar(cobrancas, extrato);

        System.out.println("Conciliadas: " + resultado.conciliadas().size()); // 1 (pagoAtrasado = true)
        System.out.println("Divergentes: " + resultado.divergentes().size()); // 1 (diferenca() = -10.00, PAGO_A_MENOR)
        System.out.println("Órfãs: " + resultado.orfas().size());             // 0
        System.out.println("Pendentes: " + resultado.pendentes().size());     // 0
    }
}
```
