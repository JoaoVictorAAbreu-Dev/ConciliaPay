# Regras de negócio

Como o motor (`br.com.conciliador.servico.MotorConciliacao`) cruza cobranças e extrato. As mesmas regras valem
para a interface web, a linha de comando e o uso como biblioteca.

## Casamento

1. Cobrança e transação só casam com a mesma **chave**: meio de pagamento (`PIX` ou `BOLETO`) + identificador.
2. Cada transação do extrato é usada no máximo uma vez.
3. O casamento é feito em três rodadas, para que um valor exato nunca seja "roubado" por outra cobrança da
   mesma chave:
   1. valor exato;
   2. dentro da tolerância (escolhe a transação de menor diferença);
   3. qualquer valor (vira divergência, com a primeira transação disponível na ordem do extrato).

## Identificadores

4. **Pix**: o `txid` diferencia maiúsculas de minúsculas; só os espaços nas pontas são ignorados.
5. **Boleto numérico**: a formatação (pontos, espaços, hífens) é ignorada e a linha digitável é convertida
   para o código de barras de 44 dígitos, tanto a bancária (47 dígitos) quanto a de arrecadação/concessionárias
   (48 dígitos, iniciada por 8). Assim a cobrança emitida com a linha digitável casa com o pagamento registrado
   pelo código de barras. Os dígitos verificadores não impedem o casamento (veja [Validação de boletos](#validação-de-boletos)).
6. **Boleto com identificador não numérico** (código interno) é comparado como está.

## Classificação

| Categoria | Quando | Detalhes |
| --- | --- | --- |
| **Conciliada** | Valor igual ou com diferença absoluta até a tolerância (padrão R$ 0,00). | `dentroDaTolerancia()` indica quando o valor não era idêntico. |
| **Divergente** | Valor fora da tolerância. | `diferenca()` = recebido − esperado; `tipo()` = `PAGO_A_MENOR` ou `PAGO_A_MAIOR`. |
| **Órfã** | Transação do extrato sem cobrança disponível. | `motivo()`: `PAGAMENTO_DUPLICADO` (a cobrança da chave já foi quitada), `MEIO_DIVERGENTE` (há cobrança com o mesmo identificador em outro meio) ou `SEM_COBRANCA`. |
| **Pendente** | Cobrança sem transação. | Em relação à data de referência (padrão: hoje): `diasVencida()`, `diasParaVencer()` e `faixa()` (`A_VENCER`, `ATE_30_DIAS`, `DE_31_A_60_DIAS`, `DE_61_A_90_DIAS`, `ACIMA_DE_90_DIAS`). Vencer hoje ainda não é atraso. |

**Atraso**: em conciliadas e divergentes, `diasAtraso()` são os dias corridos entre o vencimento e o pagamento
(zero se pago em dia ou adiantado) e `pagoAtrasado()` = `diasAtraso() > 0`.

## Validação de boletos

Feita por `br.com.conciliador.dominio.Boleto`, no padrão FEBRABAN, sem impedir a conciliação:

- Confere os dígitos verificadores da linha digitável e do código de barras: módulo 10 nos campos e módulo 11
  no dígito geral (bancário), ou módulo 10/11 conforme o identificador de valor (arrecadação).
- Extrai o valor embutido e, no bancário, o vencimento pelo fator. O fator reiniciou em 1000 em 22/02/2025,
  então das duas datas possíveis é escolhida a mais próxima do vencimento da cobrança.
- Gera alertas:
  - `BOLETO_DIGITO_INVALIDO`: provável erro de digitação (cobrança ou extrato);
  - `BOLETO_VALOR_DIVERGENTE` / `BOLETO_VENCIMENTO_DIVERGENTE`: o código do boleto não bate com a cobrança.
    Transações não são comparadas, porque o valor pago pode incluir juros, multa ou desconto.

## Integridade

- Valores monetários em `BigDecimal`, comparados numericamente (`100.0` = `100.00`).
- Entradas inválidas (valor negativo, campo nulo, ID ou identificador vazio) lançam
  `ValidacaoConciliacaoException`.
- Diferença e atraso são sempre calculados a partir dos dados, nunca informados de fora. `Conciliada` e
  `Divergente` rejeitam pares com chaves diferentes, e `Divergente` rejeita valores iguais.

## Formato dos arquivos de entrada

| Arquivo | Colunas obrigatórias |
| --- | --- |
| Cobranças | `id`, `valor`, `meio`, `data_vencimento`, `identificador` |
| Extrato | `id`, `valor`, `meio`, `data_pagamento`, `identificador` |

```csv
id;valor;meio;data_vencimento;identificador
C01;150,00;PIX;20/11/2026;txid-a1b2c3
C02;200,00;BOLETO;20/11/2026;34191.79001 01043.510047 91020.150008 5 16360000020000
```

- A primeira linha é o cabeçalho; as colunas podem estar em qualquer ordem.
- Separador `;` ou `,`, detectado pelo cabeçalho.
- Codificação UTF-8 (com ou sem BOM) ou Windows-1252, a do "CSV (separado por vírgulas)" do Excel em
  português. A detecção é automática.
- Valor com ponto (`1234.56`) ou, com separador `;`, no formato brasileiro (`1.234,56`), com no máximo
  2 casas decimais. Valores ambíguos como `1.500` (mil e quinhentos ou 1,5?) são rejeitados: escreva
  `1.500,00` ou `1500`.
- Data em `aaaa-mm-dd` ou `dd/mm/aaaa`; datas inexistentes (ex.: 31/02) são rejeitadas. Meio `PIX` ou `BOLETO`.
- Linhas em branco são ignoradas. Campos entre aspas não são suportados e geram erro.
- IDs repetidos no mesmo arquivo são rejeitados.
- Os erros indicam arquivo e linha, ex.: `extrato.csv, linha 3: valor inválido 'abc'.`

Há arquivos prontos em [`exemplos/`](../exemplos).
