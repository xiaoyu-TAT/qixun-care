#!/usr/bin/env bash
# 仅首次启动时为本机生成连接密码。Compose 和 Spring Boot 使用同一份 .env。
set -eu
cd "$(dirname "$0")/.."
if [[ ! -f .env ]]; then
  umask 077
  temp=$(mktemp .env.XXXXXXXX)
  trap 'rm -f "$temp"' EXIT
  {
    printf 'ZZYL_DB_ROOT_PASSWORD=%s\n' "$(openssl rand -hex 24)"
    printf 'ZZYL_DB_PASSWORD=%s\n' "$(openssl rand -hex 24)"
    printf 'ZZYL_REDIS_PASSWORD=%s\n' "$(openssl rand -hex 24)"
    printf 'ZZYL_DRUID_PASSWORD=%s\n' "$(openssl rand -hex 20)"
    printf 'ZZYL_TOKEN_SECRET=%s\n' "$(openssl rand -hex 48)"
    if docker image inspect mysql:8.4.13.1 >/dev/null 2>&1; then
      echo 'ZZYL_MYSQL_IMAGE=mysql:8.4.13.1'
    fi
  } > "$temp"
  if grep -q '=$' "$temp"; then
    echo '生成本机密码失败，请检查 openssl。' >&2
    exit 1
  fi
  mv "$temp" .env
fi
