#!/usr/bin/env bash
# 从项目根目录运行。只管理由此脚本启动的两个进程和本项目的容器。
set -euo pipefail
cd "$(dirname "$0")"
root="$PWD"
frontend="$(dirname "$root")/zzyl-vue3"
packaged_jar="$root/zzyl-admin/target/zzyl-admin.jar"
jar="$root/.local/zzyl-admin.jar"
vite="$frontend/node_modules/vite/bin/vite.js"
api="http://127.0.0.1:${ZZYL_API_PORT:-8081}"
ui="http://127.0.0.1:${VITE_PORT:-5173}"
mkdir -p .local

infra() {
  if ! docker info >/dev/null 2>&1; then
    echo '请先启动 Docker Desktop。' >&2
    exit 1
  fi
  ./bin/init-env.sh
  docker compose up -d --wait --wait-timeout 120
}

running() {
  local pid cmd
  [[ -f .local/$1.pid ]] || return 1
  pid=$(cat ".local/$1.pid")
  [[ $pid =~ ^[1-9][0-9]*$ ]] || return 1
  cmd=$(ps -ww -p "$pid" -o command=) || return 1
  # 第一次升级脚本时，仍能识别从 target 目录启动的旧进程。
  if [[ $1 == backend && $cmd == *" -jar $packaged_jar" ]]; then return 0; fi
  [[ $cmd == *"$2"* ]]
}

stop_one() {
  local pid
  if running "$1" "$2"; then
    pid=$(cat ".local/$1.pid")
    kill -TERM "$pid"
    for i in {1..60}; do
      kill -0 "$pid" 2>/dev/null || break
      sleep .25
    done
    if running "$1" "$2"; then
      echo "$1 仍在退出，请稍后重试。" >&2
      return 1
    fi
  fi
  rm -f ".local/$1.pid"
}

stop_apps() {
  stop_one frontend "$vite"
  stop_one backend "$jar"
}

check_port() {
  if command -v lsof >/dev/null && lsof -nP -iTCP:"${1##*:}" -sTCP:LISTEN >/dev/null; then
    echo "$1 已被占用，请检查是否已在 IDE 中启动，或设置 $2 更换端口。" >&2
    return 1
  fi
}

wait_for() {
  local name=$1 executable=$2 url=$3 pid
  pid=$(cat ".local/$name.pid")
  [[ $pid =~ ^[1-9][0-9]*$ ]] || return 1
  for i in {1..90}; do
    # 刚创建的子进程可能还没从 shell 切换到 Java 或 Node。
    kill -0 "$pid" 2>/dev/null || break
    if running "$name" "$executable" && curl --noproxy '*' -fs --max-time 3 "$url" >/dev/null; then
      return 0
    fi
    sleep .5
  done
  echo "$name 启动失败，请查看 .local/$name.log。" >&2
  tail -20 ".local/$name.log" >&2
  return 1
}

start() {
  if [[ ! -f "$frontend/package.json" || ! -f "$frontend/package-lock.json" ]]; then
    echo "未找到完整的前端项目，请确认 zzyl-vue3 与 zzyl 并列：$frontend" >&2
    return 1
  fi
  if ! running backend "$jar"; then check_port "$api" ZZYL_API_PORT; fi
  if ! running frontend "$vite"; then check_port "$ui" VITE_PORT; fi
  infra
  if ! running backend "$jar"; then
    if [[ -x /opt/homebrew/opt/openjdk@17/bin/java ]]; then
      export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
    fi
    export PATH="${JAVA_HOME:+$JAVA_HOME/bin:}$PATH"
    mvn -B -ntp package
    # Spring Boot 会按需读取 JAR。隔离运行副本，避免再次打包破坏在用的文件。
    local runtime_tmp
    runtime_tmp=$(mktemp "$jar.XXXXXXXX")
    cp "$packaged_jar" "$runtime_tmp"
    mv -f "$runtime_tmp" "$jar"
    nohup java -jar "$jar" </dev/null >.local/backend.log 2>&1 &
    echo $! > .local/backend.pid
  fi
  wait_for backend "$jar" "$api/"
  if ! running frontend "$vite"; then
    if [[ ! -f "$vite" || "$frontend/package-lock.json" -nt "$frontend/node_modules/.package-lock.json" ]]; then
      (cd "$frontend" && npm ci --no-audit --no-fund)
    fi
    export VITE_API_TARGET="$api"
    export VITE_PORT="${VITE_PORT:-5173}"
    (
      cd "$frontend"
      exec nohup node "$vite"
    ) </dev/null >.local/frontend.log 2>&1 &
    echo $! > .local/frontend.pid
  fi
  wait_for frontend "$vite" "$ui/login"
  if ! curl --noproxy '*' -fsS --max-time 10 "$ui/dev-api/captchaImage" | grep -E '"code" *: *200' >/dev/null; then
    echo '验证码接口未就绪，请查看 .local/ 下的日志。' >&2
    return 1
  fi
  printf '\n栖巡照护管理平台已启动\n登录页  %s/login\n后端    %s/\n' "$ui" "$api"
}

case "${1:-start}" in
  start) start ;;
  infra) infra ;;
  stop) stop_apps; if [[ -f .env ]]; then docker compose stop; fi ;;
  restart) stop_apps; start ;;
  status)
    if running backend "$jar"; then echo "后端运行中 $api/"; else echo '脚本未启动后端'; fi
    if running frontend "$vite"; then echo "前端运行中 $ui/login"; else echo '脚本未启动前端'; fi
    if [[ -f .env ]]; then docker compose ps; fi ;;
  *) echo '用法 ./dev.sh [start|stop|restart|status|infra]' >&2; exit 2 ;;
esac
