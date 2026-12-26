#!/usr/bin/env bash
# 开发与演示部署各自首次生成连接密码，已有配置保持不变。
set -eu
cd "$(dirname "$0")/.."
umask 077
case ${1:-} in
  '') target=.env ;;
  --deploy) mkdir -p .local; target=.local/deploy.env ;;
  *) echo '用法：./bin/init-env.sh [--deploy]' >&2; exit 1 ;;
esac
if [[ ! -e $target && ! -L $target ]]; then
  temp=$(mktemp "$target.XXXXXXXX")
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
  # 避免两个终端同时初始化时覆盖已写入的密码。
  ln "$temp" "$target"
fi
