#!/usr/bin/env bash

set -euo pipefail

put_config() {
    local service="$1"
    local port="$2"

    docker compose exec -T consul consul kv put \
        "config/${service}/data" \
        "$(printf 'server:\n  port: %s\n' "$port")"
}

put_config front-ui 8080
put_config gateway-service 8081
put_config accounts-service 8082
put_config cash-service 8083
put_config transfer-service 8084
put_config notifications-service 8085

echo "MyBank Consul configuration initialized."