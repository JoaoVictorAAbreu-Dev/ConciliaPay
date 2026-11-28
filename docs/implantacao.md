# Implantação

Em um servidor Linux com Docker e Docker Compose. O app roda sem privilégios, só na rede interna do Compose; o
[Caddy](https://caddyserver.com) recebe a internet e emite o certificado HTTPS sozinho (Let's Encrypt).

```text
internet ──► Caddy (80/443, HTTPS) ──► app (8080, rede interna) ──► volume "dados"
```

| Arquivo | Papel |
| --- | --- |
| [`Dockerfile`](../Dockerfile) | Build em duas etapas: compila interface e jar (rodando os testes) e gera uma imagem só com o JRE. |
| [`docker-compose.yml`](../docker-compose.yml) | App + Caddy, volumes de dados e de certificados. |
| [`Caddyfile`](../Caddyfile) | HTTPS, compressão, HSTS e limite de upload. |
| [`.env.exemplo`](../.env.exemplo) | Modelo do `.env` com o domínio. |
| [`scripts/backup.sh`](../scripts/backup.sh) | Backup dos dados com o app no ar. |
| [`scripts/restaurar.sh`](../scripts/restaurar.sh) | Restauração de um backup. |

## Primeira instalação

1. **DNS**: aponte um domínio (ex.: `conciliapay.suaempresa.com.br`) para o IP do servidor e libere as portas
   80 e 443 no firewall.
2. **Código e configuração**:

   ```bash
   git clone https://github.com/JoaoVictorAAbreu-Dev/ConciliaPay.git /opt/conciliapay
   cd /opt/conciliapay
   cp .env.exemplo .env   # edite DOMINIO
   ```

3. **Subir** (a primeira vez compila tudo e roda os testes; leva alguns minutos):

   ```bash
   docker compose up -d --build
   docker compose ps      # o app deve aparecer como "healthy"
   ```

4. **Primeiro administrador**:

   ```bash
   docker compose exec app java -jar /app/conciliapay.jar usuarios criar \
     --email voce@empresa.com --nome "Seu nome" --admin
   ```

   Depois, crie os demais usuários pela tela **Configurações**.

Para testar tudo na sua máquina antes, use `DOMINIO=localhost` no `.env`: o Caddy cria um certificado local e o
navegador pede uma confirmação.

## Backup

O `scripts/backup.sh` gera `backups/conciliapay-AAAA-MM-DD-HHMMSS.tar.gz` sem parar o app, confere se o arquivo
abre e apaga backups com mais de 30 dias (`CONCILIAPAY_BACKUP_DIAS` muda o prazo). Para rodar todo dia às 2h
(`crontab -e` no servidor):

```cron
0 2 * * * cd /opt/conciliapay && mkdir -p backups && scripts/backup.sh >> backups/backup.log 2>&1
```

> **Copie os backups para fora do servidor** (outro disco ou o storage da empresa). Eles contêm os CSVs
> financeiros e os hashes das senhas: guarde-os com o mesmo cuidado que o servidor.

## Restauração

```bash
scripts/restaurar.sh backups/conciliapay-AAAA-MM-DD-HHMMSS.tar.gz
```

Antes de substituir, o script faz um backup dos dados atuais; depois para o app, restaura e sobe de novo.

## Operação

| Tarefa | Comando |
| --- | --- |
| Atualizar para uma versão nova | `git pull && docker compose up -d --build` |
| Ver logs | `docker compose logs -f app` |
| Ver a auditoria | `docker compose exec app cat /dados/auditoria.log` |
| Administrar usuários pelo terminal | `docker compose exec app java -jar /app/conciliapay.jar usuarios listar` |
