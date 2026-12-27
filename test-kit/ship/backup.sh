#!/usr/bin/env bash
# Writes one compressed copy of the database, keeps the last 14, and fails loudly.
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p backups
file="backups/cattree-$(date -u +%Y%m%dT%H%M%SZ).sql.gz"
docker compose -f compose.prod.yaml exec -T mysql sh -c \
    'exec mysqldump --single-transaction --no-tablespaces --set-gtid-purged=OFF --skip-masking-policies -u cattree -p"$MYSQL_PASSWORD" cattree' | gzip > "$file.part"
gunzip -c "$file.part" | tail -n 1 | grep -q "Dump completed"       # a dump that stopped halfway has no last line
mv "$file.part" "$file"
ls -1t backups/*.sql.gz | tail -n +15 | xargs -r rm --
echo "$file $(stat -c %s "$file") bytes"
