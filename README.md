# ConciliaPay

Conciliação de pagamentos **Pix** e **boleto**: cruza as cobranças que a empresa espera receber com o extrato
do banco e mostra o que foi pago, o que veio diferente, o que entrou sem cobrança e o que ainda está pendente.

[![CI](https://github.com/JoaoVictorAAbreu-Dev/ConciliaPay/actions/workflows/ci.yml/badge.svg)](https://github.com/JoaoVictorAAbreu-Dev/ConciliaPay/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-b07219)
![React 18](https://img.shields.io/badge/React-18-61dafb)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ed)
[![Licença MIT](https://img.shields.io/badge/licen%C3%A7a-MIT-green)](LICENSE)

![Tela de resultado da conciliação](docs/imagens/resultado.png)

## Funcionalidades

- **Conciliação em três rodadas** (valor exato, dentro da tolerância, qualquer valor), com classificação em
  conciliadas, divergentes, órfãs e pendentes, atraso e inadimplência por faixa.
- **Boletos FEBRABAN**: linha digitável e código de barras casam entre si; dígitos verificadores, valor e
  vencimento embutidos são conferidos e geram alertas.
- **Interface web** com envio de CSV validado na hora (com a linha do erro), filtros, busca, detalhe de cada
  lançamento, histórico, exportação em CSV e tema escuro.
- **Pronto para uma empresa**: contas de administrador e operador, sessões seguras, limite de tentativas de
  login, auditoria, HTTPS automático e backup/restauração.
- **Linha de comando e biblioteca** para automações, usando o mesmo motor.

## Começando

### Com Docker (recomendado para servidor)

```bash
cp .env.exemplo .env                 # defina DOMINIO (ou localhost para testar)
docker compose up -d --build
docker compose exec app java -jar /app/conciliapay.jar usuarios criar \
  --email voce@empresa.com --nome "Seu nome" --admin
```

Abra `https://SEU_DOMINIO`. Passo a passo completo, backup e operação em [docs/implantacao.md](docs/implantacao.md).

### Na sua máquina

Requer Java 21+ e Maven (o Node é baixado pelo próprio build).

```bash
mvn package
java -jar target/conciliapay.jar usuarios criar \
  --email voce@empresa.com --nome "Seu nome" --admin
java -jar target/conciliapay.jar servidor
```

Abra http://localhost:8080. Para conciliar sem a interface:

```bash
java -jar target/conciliapay.jar exemplos/cobrancas.csv exemplos/extrato.csv
```

## Documentação

| Documento | Conteúdo |
| --- | --- |
| [Regras de negócio](docs/regras-de-negocio.md) | Como o motor casa e classifica os lançamentos; formato dos CSVs. |
| [Interface web](docs/interface-web.md) | Desenvolvimento, usuários e permissões, dados, API e segurança. |
| [Implantação](docs/implantacao.md) | Docker, HTTPS, backup, restauração e operação. |
| [Linha de comando e biblioteca](docs/linha-de-comando.md) | Opções da CLI, CSV de saída e uso do motor em Java. |

## Estrutura do projeto

```text
.
├── src/main/java/br/com/conciliador/
│   ├── dominio/       Modelos imutáveis: Cobranca, Transacao, Conciliada, Divergente, Orfa, Pendente, Boleto…
│   ├── validacao/     Validação centralizada das entradas
│   ├── servico/       MotorConciliacao
│   ├── arquivo/       Leitura de CSV e relatórios (resumo e exportação)
│   ├── cli/           Linha de comando
│   ├── web/           Servidor HTTP e rotas (sem frameworks)
│   │   ├── conta/       Usuários, senhas, sessões e limite de login
│   │   ├── historico/   Conciliações salvas em disco
│   │   └── infra/       HTTP, JSON, arquivos estáticos, auditoria e gravação segura
│   └── Principal.java Ponto de entrada do jar: servidor | usuarios | CLI
├── src/test/java/     Testes JUnit 5 (unitários e de API)
├── frontend/          Interface em React + TypeScript (Vite)
│   └── src/
│       ├── paginas/      Telas: nova conciliação, resultado, histórico, configurações, login
│       ├── componentes/  Layout, botões, selos, diálogos
│       ├── contextos/    Sessão e tema
│       ├── lib/          Cliente da API, formatação e ícones
│       └── estilos/      Tokens do design, estilos por tela e responsivo
├── docs/              Documentação
├── exemplos/          CSVs de exemplo
├── scripts/           Backup e restauração
├── Dockerfile, docker-compose.yml, Caddyfile
└── pom.xml            Build único: compila a interface e a embute no jar
```

## Tecnologias

| Parte | Tecnologias |
| --- | --- |
| Motor e servidor | Java 21, servidor HTTP do JDK, sem dependências em produção |
| Interface | React 18, TypeScript, Vite, React Router |
| Testes | JUnit 5, Vitest |
| Implantação | Docker, Docker Compose, Caddy |

## Testes

```bash
mvn test                          # todos os testes (inclui o build da interface)
mvn test -Dpular.frontend=true    # só o Java, mais rápido
cd frontend && npm test           # testes da interface (Vitest)
```

## Licença

[MIT](LICENSE)
