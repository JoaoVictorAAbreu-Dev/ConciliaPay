#!/usr/bin/env bash
# Restaura os dados do ConciliaPay a partir de um backup do scripts/backup.sh.
#
#   scripts/restaurar.sh backups/conciliapay-AAAA-MM-DD-HHMMSS.tar.gz [--sim]
#
# Antes de apagar os dados atuais, faz um backup deles em backups/ (por segurança). Para o app durante a
# restauração e sobe de novo no fim. --sim pula a confirmação.
set -euo pipefail
cd "$(dirname "$0")/.."

if [[ $# -lt 1 || ! -f "$1" ]]; then
  echo "Uso: scripts/restaurar.sh <arquivo-de-backup.tar.gz> [--sim]" >&2
  exit 2
fi
backup_abs="$(cd "$(dirname "$1")" && pwd)/$(basename "$1")"
tar tzf "$backup_abs" > /dev/null || { echo "O arquivo não é um backup válido." >&2; exit 1; }

if [[ "${2:-}" != "--sim" ]]; then
  read -r -p "Os dados atuais serão substituídos por $(basename "$backup_abs"). Continuar? [s/N] " resposta
  [[ "$resposta" == "s" || "$resposta" == "S" ]] || { echo "Cancelado."; exit 1; }
fi

echo "Guardando os dados atuais antes de restaurar…"
scripts/backup.sh

docker compose stop app
docker compose run --rm --no-deps -T --user root \
  -v "$(dirname "$backup_abs"):/backup:ro" \
  --entrypoint sh app -c \
  "find /dados -mindepth 1 -delete && tar xzf '/backup/$(basename "$backup_abs")' -C /dados && chown -R conciliapay:conciliapay /dados && chmod 700 /dados"
docker compose up -d
echo "Dados restaurados de $(basename "$backup_abs")."
