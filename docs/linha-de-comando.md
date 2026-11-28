# Linha de comando e uso como biblioteca

## Linha de comando

Com o jar gerado (`mvn package`), passe o arquivo de cobranças e o extrato:

```bash
JAR=target/conciliador-pagamentos-1.0.0-SNAPSHOT.jar

java -jar $JAR exemplos/cobrancas.csv exemplos/extrato.csv

# grava todas as linhas classificadas em CSV
java -jar $JAR exemplos/cobrancas.csv exemplos/extrato.csv --saida resultado.csv

# aceita até 5 centavos de diferença como conciliado
java -jar $JAR exemplos/cobrancas.csv exemplos/extrato.csv --tolerancia 0,05

# situação das pendências em uma data específica (padrão: hoje)
java -jar $JAR exemplos/cobrancas.csv exemplos/extrato.csv --data-referencia 27/11/2026
```

| Opção | Descrição |
| --- | --- |
| `--saida`, `-o` | Arquivo CSV com todas as linhas classificadas. Não pode ser um dos arquivos de entrada. |
| `--tolerancia` | Diferença máxima aceita como conciliada, em reais (padrão `0`). |
| `--data-referencia` | Data usada para classificar pendências vencidas (padrão: hoje). |

### Resumo no terminal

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

### CSV de saída

Colunas, separadas por `;`:

```text
status;id_cobranca;id_transacao;meio;identificador;valor_esperado;valor_recebido;diferenca;
data_vencimento;data_pagamento;pago_atrasado;dias_atraso;observacao
```

- `observacao` traz o tipo da divergência, o motivo da órfã, `DENTRO_DA_TOLERANCIA` ou, para pendentes, a faixa
  de vencimento (com `dias_atraso` = dias vencida na data de referência).
- Valores com ponto decimal e datas ISO, para facilitar a importação em outras ferramentas.
- Campos com `;` ou aspas vêm entre aspas, e textos iniciados por `=`, `+`, `-` ou `@` recebem um `'` na frente
  para não virarem fórmula no Excel.

É o mesmo formato do botão **Exportar CSV** da interface web.

### Códigos de saída

| Código | Significado |
| --- | --- |
| `0` | Sucesso. |
| `1` | Erro de leitura ou validação de arquivo. |
| `2` | Argumentos inválidos. |

## Uso como biblioteca

O motor não depende de arquivos nem da interface:

```java
import br.com.conciliador.dominio.Cobranca;
import br.com.conciliador.dominio.MeioPagamento;
import br.com.conciliador.dominio.ResultadoConciliacao;
import br.com.conciliador.dominio.Transacao;
import br.com.conciliador.servico.MotorConciliacao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

LocalDate vencimento = LocalDate.of(2026, 11, 20);

List<Cobranca> cobrancas = List.of(
        new Cobranca("C1", new BigDecimal("150.00"), MeioPagamento.PIX, vencimento, "txid-123"),
        new Cobranca("C2", new BigDecimal("200.00"), MeioPagamento.BOLETO, vencimento, "34191.00001"));

List<Transacao> extrato = List.of(
        new Transacao("T1", new BigDecimal("150.00"), MeioPagamento.PIX, vencimento.plusDays(2), "txid-123"),
        new Transacao("T2", new BigDecimal("190.00"), MeioPagamento.BOLETO, vencimento, "34191.00001"));

ResultadoConciliacao resultado = new MotorConciliacao().conciliar(cobrancas, extrato);

resultado.conciliadas(); // 1, com pagoAtrasado() = true
resultado.divergentes(); // 1, com diferenca() = -10.00 e tipo() = PAGO_A_MENOR
resultado.orfas();       // 0
resultado.pendentes();   // 0
```

Para tolerância, use `new MotorConciliacao(new BigDecimal("0.05"))`. Para ler CSVs, use
`br.com.conciliador.arquivo.LeitorCsv`; para o resumo e a exportação, `RelatorioConciliacao`.
