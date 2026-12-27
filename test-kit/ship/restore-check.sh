#!/usr/bin/env bash
# Loads the newest backup into a throwaway MySQL and asks the four questions of the invariant.
set -euo pipefail
cd "$(dirname "$0")"
file="$(ls -1t backups/*.sql.gz | head -1)"
docker run -d --rm --name restore-check -e MYSQL_ROOT_PASSWORD=x -e MYSQL_DATABASE=cattree mysql:9.7 >/dev/null
trap 'docker stop restore-check >/dev/null' EXIT
until docker exec restore-check mysql -h 127.0.0.1 -uroot -px -e "SELECT 1" >/dev/null 2>&1; do sleep 1; done
SECONDS=0
gunzip -c "$file" | docker exec -i restore-check mysql -uroot -px cattree 2>/dev/null
echo "restored $file in $SECONDS s"
docker exec -i restore-check mysql -uroot -px -N cattree 2>/dev/null <<'SQL'
SELECT 'events whose seats do not add up', COUNT(*) FROM events e WHERE e.capacity <> e.seats_left + (SELECT COALESCE(SUM(s.quantity), 0) FROM sales s WHERE s.event_id = e.id AND s.status IN ('HELD', 'CONFIRMED'));
SELECT 'paid orders with a missing or extra ticket', COUNT(*) FROM sales s WHERE s.status = 'CONFIRMED' AND s.quantity <> (SELECT COUNT(*) FROM tickets t WHERE t.sale_id = s.id AND t.status IN ('VALID', 'USED'));
SELECT 'paid orders without exactly one payment', COUNT(*) FROM sales s WHERE s.status = 'CONFIRMED' AND s.total_cents > 0 AND 1 <> (SELECT COUNT(*) FROM payments p WHERE p.sale_id = s.id AND p.status = 'SUCCEEDED' AND p.amount_cents = s.total_cents);
SELECT 'newest order', MAX(created_at) FROM sales;
SQL
