#!/usr/bin/env bash
# deploy.sh <tag>: switches CatTree to one release, and goes back by itself when that release doesn't answer.
set -euo pipefail
cd "$(dirname "$0")"

new="${1:?usage: deploy.sh <tag>}"
[[ "$new" =~ ^[0-9a-zA-Z._-]{1,64}$ ]] || { echo "that isn't a tag"; exit 2; }
old="$(sed -n 's/^TAG=//p' .env)"
site="$(sed -n 's/^SITE=//p' .env)"

switch_to() {                                       # starts one release and waits until it answers with its own name
    sed -i "s/^TAG=.*/TAG=$1/" .env
    docker compose -f compose.prod.yaml up -d app
    SECONDS=0
    while (( SECONDS < 45 )); do
        if curl -fs -m 2 "https://$site/api/health" | grep -q "\"version\":\"$1\""; then return 0; fi
        sleep 1
    done
    return 1
}

if switch_to "$new"; then echo "$new is live"; exit 0; fi
echo "$new doesn't answer, going back to $old"
docker compose -f compose.prod.yaml logs --tail 40 app
switch_to "$old"
exit 1
