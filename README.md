# Conciliador de Pagamentos

Motor de conciliação de pagamentos em Java 21 (biblioteca pura com Maven e JUnit 5, sem Spring).

## Estrutura do Projeto

- `br.com.conciliador.dominio`: modelos imutáveis (`Cobranca`, `Transacao`, `MeioPagamento`, `ChaveConciliacao`, `Conciliada`, `Divergente`, `Orfa`, `Pendente`, `ResultadoConciliacao`).
- `br.com.conciliador.validacao`: validação centralizada (`ValidadorConciliacao`, `ValidacaoConciliacaoException`).
- `br.com.conciliador.servico`: motor de conciliação (`MotorConciliacao`).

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

## Exemplo de Uso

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
