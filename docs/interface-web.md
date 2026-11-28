# Interface web

A interface (envio dos arquivos, resultado, detalhe do lançamento, histórico, configurações e tema escuro) fica
em [`frontend/`](../frontend) e conversa com o `ServidorWeb`, que usa o mesmo `MotorConciliacao` da linha de
comando. As telas seguem o design do Figma; login, Configurações e menu da conta não existem no Figma e usam os
mesmos tokens e componentes.

Para colocar em um servidor da empresa, veja [Implantação](implantacao.md).

## Rodando na sua máquina

Precisa de Java 21+ e Maven. O `mvn package` baixa o Node, compila a interface e a coloca dentro do jar.

```bash
mvn package

# primeiro administrador (a senha é digitada no terminal, sem aparecer)
java -jar target/conciliador-pagamentos-1.0.0-SNAPSHOT.jar usuarios criar \
  --email voce@empresa.com --nome "Seu nome" --admin

java -jar target/conciliador-pagamentos-1.0.0-SNAPSHOT.jar servidor
# abra http://localhost:8080
```

### Desenvolvimento

| Tarefa | Comando |
| --- | --- |
| Build só do Java, sem a interface (mais rápido) | `mvn package -Dpular.frontend=true` |
| Interface com recarga automática (repassa `/api` para a porta 8080) | `cd frontend && npm install && npm run dev` → http://localhost:5173 |
| Servidor usando a interface de `frontend/dist` | `java -jar target/*.jar servidor frontend/dist` |

O Maven instala o Node em `~/.cache/conciliapay-node`, fora do projeto: o `frontend-maven-plugin` perde
arquivos ao extrair em pastas com acento (como "Área de trabalho"). Se a sua pasta pessoal tiver acento, use
`-Dnode.dir=/outra/pasta`.

### Variáveis de ambiente

| Variável | Padrão | Uso |
| --- | --- | --- |
| `PORT` | `8080` | Porta HTTP. |
| `CONCILIAPAY_DADOS` | `dados` | Pasta de dados (criada com permissão 700). |
| `CONCILIAPAY_COOKIE_SEGURO` | `true` | Cookie de sessão só por HTTPS. Os navegadores aceitam em `http://localhost`; para acesso por HTTP na rede interna, use `false`. |
| `CONCILIAPAY_PROXY_CONFIAVEL` | `false` | Lê o IP do cliente do `X-Forwarded-For`. Use `true` só atrás de um proxy (o Docker Compose já faz isso). |

## Usuários e acesso

| Papel | Pode |
| --- | --- |
| **Administrador** | Conciliar, consultar o histórico, gerenciar usuários (criar, desativar, redefinir senha, mudar papel) e alterar a tolerância padrão. |
| **Operador** | Conciliar e consultar o histórico. |

- Todas as telas e rotas da API exigem login, exceto `GET /api/saude`.
- Senhas com pelo menos 10 caracteres, guardadas como hash PBKDF2-HMAC-SHA256 (600 mil iterações).
- Sessão em cookie `HttpOnly`, `Secure` e `SameSite=Strict`; expira após 8 h sem uso ou 24 h desde o login.
  Trocar a senha (por qualquer caminho) derruba as outras sessões. Reiniciar o servidor encerra todas.
- Login bloqueado por 15 minutos após 5 senhas erradas para o mesmo e-mail e IP, ou 20 no mesmo IP.
- Pelo terminal, com o servidor no ar ou não:

  ```bash
  java -jar app.jar usuarios listar
  java -jar app.jar usuarios criar --email EMAIL --nome NOME [--admin]
  java -jar app.jar usuarios redefinir-senha --email EMAIL
  java -jar app.jar usuarios desativar --email EMAIL
  java -jar app.jar usuarios ativar --email EMAIL
  ```

## Onde ficam os dados

```text
dados/
├── conciliacoes/<id>/        CSVs enviados + conciliacao.properties (data, arquivos, tolerância, autor, quantidades)
├── usuarios.properties       contas (hash das senhas, nunca a senha)
├── configuracoes.properties  tolerância padrão
└── auditoria.log             quem fez o quê: logins, falhas, conciliações, exportações, mudanças de usuários
```

- A lista do histórico usa só os metadados. O resultado completo é recalculado com o motor atual quando alguém
  abre a conciliação; se as regras do motor mudarem, ela passa a mostrar o resultado pelas regras novas.
- Na memória ficam só os resumos e as últimas conciliações abertas, então o histórico pode crescer sem pesar.
- Para apagar uma conciliação, apague a subpasta.
- Conciliações gravadas direto em `dados/<id>/` por versões anteriores são movidas sozinhas para
  `dados/conciliacoes/`.
- A pasta `dados/` não vai para o git.

## API

Formulários em `application/x-www-form-urlencoded`; respostas em JSON (UTF-8), com valores monetários como texto
(`"150.00"`). Erros vêm como `{"erro": {"mensagem": "..."}}`.

| Rota | Descrição |
| --- | --- |
| `GET /api/saude` | Verificação de saúde (sem login). |
| `POST /api/sessao` | Login (`email`, `senha`). `GET` devolve o usuário atual; `DELETE` sai. |
| `POST /api/sessao/senha` | Troca a própria senha (`senhaAtual`, `novaSenha`). |
| `GET` / `POST /api/usuarios` | Só administradores: lista e cria (`email`, `nome`, `papel`, `senha`). |
| `PATCH /api/usuarios/{id}` | Só administradores: altera `nome`, `papel`, `ativo` (`true`/`false`) ou `senha`. |
| `GET` / `PUT /api/configuracoes` | Tolerância padrão (`toleranciaPadrao`); só administradores alteram. |
| `POST /api/arquivos/validar?tipo=cobrancas\|extrato&nome=...` | Valida um CSV (corpo) e conta os registros; o erro 422 traz arquivo, linha e detalhe. |
| `POST /api/conciliacoes` | `cobrancas`, `extrato` (conteúdo dos CSVs), `nomeCobrancas`, `nomeExtrato` e, opcionais, `tolerancia` e `dataReferencia` (aaaa-mm-dd). |
| `GET /api/conciliacoes` | Histórico, mais recentes primeiro. |
| `GET /api/conciliacoes/{id}` | Resultado completo (resumo e lançamentos). |
| `GET /api/conciliacoes/{id}/csv` | Exportação CSV (mesmo formato do `--saida` da [linha de comando](linha-de-comando.md#csv-de-saída)). |

## Segurança

- Requisições que alteram dados vindas de outra origem (`Origin` diferente do servidor) são recusadas.
- Todas as respostas levam `Content-Security-Policy` (só recursos do próprio servidor), `X-Frame-Options`,
  `X-Content-Type-Options` e `Referrer-Policy`; as da API, `Cache-Control: no-store`.
- A interface não carrega nada de fora: a fonte Inter é servida pelo próprio app.
- Arquivos de dados ficam legíveis só pelo usuário do processo (pastas 700, arquivos 600).
- O `auditoria.log` registra logins (com sucesso e com falha), conciliações, exportações e mudanças de usuários
  e configurações, com data, usuário e IP.
