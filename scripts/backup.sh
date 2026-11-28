#!/usr/bin/env bash
# Backup dos dados do ConciliaPay (conciliações, usuários, configurações e auditoria).
#
#   scripts/backup.sh [pasta-de-destino]      (padrão: backups/)
#
# Roda com o app no ar: os arquivos são gravados de forma atômica, então cada um entra inteiro no backup.
# Apaga backups com mais de CONCILIAPAY_BACKUP_DIAS dias (padrão 30) na mesma pasta.
# Exemplo de cron diário às 2h (crontab -e no servidor):
#   0 2 * * * cd /opt/conciliapay && mkdir -p backups && scripts/backup.sh >> backups/backup.log 2>&1
# Copie também os backups para fora do servidor (outro disco, storage da empresa): um backup no mesmo
# disco não protege contra a perda do disco.
set -euo pipefail
cd "$(dirname "$0")/.."

destino="${1:-backups}"
dias="${CONCILIAPAY_BACKUP_DIAS:-30}"
mkdir -p "$destino"
chmod 700 "$destino"
destino_abs="$(cd "$destino" && pwd)"
arquivo="conciliapay-$(date +%Y-%m-%d-%H%M%S).tar.gz"

docker compose run --rm --no-deps -T --user root \
  -v "$destino_abs:/backup" \
  --entrypoint sh app -c \
  "tar czf /backup/$arquivo -C /dados . && chown $(id -u):$(id -g) /backup/$arquivo && chmod 600 /backup/$arquivo"

# Confere se o arquivo abre antes de considerar o backup feito.
tar tzf "$destino_abs/$arquivo" > /dev/null
echo "Backup criado: $destino_abs/$arquivo ($(du -h "$destino_abs/$arquivo" | cut -f1))"

find "$destino_abs" -maxdepth 1 -name 'conciliapay-*.tar.gz' -mtime +"$dias" -print -delete \
  | sed 's/^/Backup antigo apagado: /'
