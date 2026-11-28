# Conciliador de Pagamentos

Motor de conciliação de pagamentos em Java 21 (biblioteca pura com Maven e JUnit 5, sem Spring).

## Estrutura do Projeto

- `br.com.conciliador.dominio`: modelos imutáveis (`Cobranca`, `Transacao`, `MeioPagamento`, `ChaveConciliacao`, `Conciliada`, `Divergente`, `Orfa`, `Pendente`, `ResultadoConciliacao`).
- `br.com.conciliador.validacao`: validação centralizada (`ValidadorConciliacao`, `ValidacaoConciliacaoException`).
- `br.com.conciliador.servico`: motor de conciliação (`MotorConciliacao`).
- `br.com.conciliador.arquivo`: leitura de CSV (`LeitorCsv`) e relatórios (`RelatorioConciliacao`).
- `br.com.conciliador.cli`: linha de comando (`ConciliaPayCli`).
- `exemplos/`: arquivos CSV de exemplo para testar a linha de comando.

## Regras Implementadas

1. Casamento exato por `(meio, identificador)` (`PIX` ou `BOLETO` + `txid` ou código de barras).
2. Divergência de valor gera `Divergente` com `diferenca = transacao.valor().subtract(cobranca.valor())`.
3. Pagamentos com `dataPagamento` posterior a `dataVencimento` são marcados em `Conciliada` com `pagoAtrasado = true`.
4. Todos os valores monetários utilizam `BigDecimal` (comparação numérica via `compareTo`).
5. Entradas inválidas (valores negativos, campos nulos ou identificadores/IDs vazios) lançam `ValidacaoConciliacaoException`.
6. Cada transação do extrato é consumida no máximo uma vez, impedindo reutilização em duas cobranças.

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
```

O resumo sai no terminal:

```text
=== Resultado da conciliação ===
Conciliadas:    3   recebido R$ 1.490,80 (1 em atraso)
Divergentes:    1   diferença líquida R$ -10,00
Órfãs:          1   recebido sem cobrança R$ 75,00
Pendentes:      2   a receber R$ 365,00
...
```

Com `--saida` (ou `-o`), todas as linhas classificadas são gravadas em CSV, com as colunas
`status;id_cobranca;id_transacao;meio;identificador;valor_esperado;valor_recebido;diferenca;data_vencimento;data_pagamento;pago_atrasado`.

No CSV de saída, campos com `;` ou aspas vêm entre aspas, e textos iniciados por `=`, `+`, `-` ou `@` recebem um `'` na frente para não virarem fórmula no Excel. O arquivo de saída não pode ser um dos arquivos de entrada.

Códigos de saída: `0` sucesso, `1` erro de leitura/validação de arquivo, `2` argumentos inválidos.

### Formato dos arquivos de entrada

| Arquivo   | Colunas obrigatórias                                  |
|-----------|-------------------------------------------------------|
| Cobranças | `id`, `valor`, `meio`, `data_vencimento`, `identificador` |
| Extrato   | `id`, `valor`, `meio`, `data_pagamento`, `identificador`  |

- A primeira linha é o cabeçalho; as colunas podem estar em qualquer ordem.
- Separador `;` ou `,` (detectado pelo cabeçalho). Codificação UTF-8 (BOM aceito).
- Valor com ponto (`1234.56`) ou, com separador `;`, no formato brasileiro (`1.234,56`), sempre com no máximo 2 casas decimais. Valores ambíguos como `1.500` (mil e quinhentos ou 1,5?) são rejeitados: escreva `1.500,00` ou `1500`.
- Data em `aaaa-mm-dd` ou `dd/mm/aaaa`. Meio `PIX` ou `BOLETO`.
- Linhas em branco são ignoradas. Campos entre aspas não são suportados e geram erro.
- Erros indicam arquivo e linha (ex.: `extrato.csv, linha 3: valor inválido 'abc'.`), e IDs repetidos no mesmo arquivo são rejeitados.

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
        System.out.println("Divergentes: " + resultado.divergentes().size()); // 1 (diferenca = -10.00)
        System.out.println("Órfãs: " + resultado.orfas().size());             // 0
        System.out.println("Pendentes: " + resultado.pendentes().size());     // 0
    }
}
```
