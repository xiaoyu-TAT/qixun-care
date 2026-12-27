#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
export ZZYL_RELEASE="${ZZYL_RELEASE:-local}"
env_file="${ZZYL_ENV_FILE:-$PWD/.local/deploy.env}"
project="${ZZYL_DEPLOY_PROJECT-zzyl-deploy}"
frontend="$PWD/../zzyl-vue3"
jar_path="$PWD/zzyl-admin/target/zzyl-admin.jar"

fail() { echo "$*" >&2; exit 1; }

local_docker() {
  env -i "PATH=$PATH" "HOME=$HOME" docker "$@"
}

compose() {
  case "$project" in
    zzyl-deploy) ;;
    zzyl-deploy-verify)
      [[ -n ${ZZYL_ENV_FILE:-} && -n ${ZZYL_WEB_PORT:-} ]] ||
        fail '演练需要独立配置和端口，请指定 ZZYL_ENV_FILE 和 ZZYL_WEB_PORT。' ;;
    *) fail '部署目标无效，请核对专用 Compose 项目。' ;;
  esac
  [[ $env_file == /* && -f $env_file && -s $env_file && ! $env_file -ef .env ]] ||
    fail '请指定独立部署配置的绝对路径 ZZYL_ENV_FILE，或检查 .local/deploy.env。'
  # 只传入部署所需的环境变量，避免开发终端已导出的密码覆盖独立配置。
  local -a allowed=("PATH=$PATH" "HOME=$HOME" "ZZYL_RELEASE=$ZZYL_RELEASE")
  if [[ -n ${ZZYL_WEB_PORT:-} ]]; then allowed+=("ZZYL_WEB_PORT=$ZZYL_WEB_PORT"); fi
  # Compose 解析配置时可能在错误或警告中回显私密值，即使使用 config --quiet。
  local status
  env -i "${allowed[@]}" docker compose --project-name "$project" --env-file "$env_file" \
    -f compose.yaml -f deploy/compose.yaml "$@" 2>/dev/null || {
    status=$?
    echo "Compose $1 失败，请检查独立部署配置的格式、必填项和 Docker 服务状态。" >&2
    return "$status"
  }
}

check_artifacts() {
  [[ -s $jar_path && -s $frontend/dist/index.html ]] || fail '缺少 JAR 或前端页面，请先运行 build。'
  jar tf "$jar_path" | grep -Fx 'BOOT-INF/classes/com/zzyl/RuoYiApplication.class' >/dev/null ||
    fail 'JAR 中未找到 Spring Boot 启动类。'
  grep -q 'src="/static/js/' "$frontend/dist/index.html" || fail '未找到生产环境脚本入口。'
}

build() {
  mvn -B -ntp -pl zzyl-admin -am clean package
  (cd "$frontend" && npm ci && npm run build)
  check_artifacts
}

images() {
  check_artifacts
  local revision="${ZZYL_SHA:-local}" existing service
  [[ $ZZYL_RELEASE =~ ^[A-Za-z0-9_][A-Za-z0-9_.-]{0,127}$ ]] || fail '请检查镜像版本号。'
  if [[ $ZZYL_RELEASE != local ]]; then
    for service in api web; do
      existing=$(local_docker image ls --quiet --filter "reference=zzyl-$service:$ZZYL_RELEASE")
      [[ -z $existing ]] || fail '镜像标签已存在，请使用新构建号。'
    done
  fi
  # 只发送构建产物和清单中的文件。gzip 让 BuildKit 能识别以 macOS 扩展头开头的归档。
  COPYFILE_DISABLE=1 tar -czf - -C "$PWD/deploy" api.Dockerfile -C "$(dirname "$jar_path")" zzyl-admin.jar |
    local_docker build --label "org.opencontainers.image.revision=$revision" -f api.Dockerfile -t "zzyl-api:$ZZYL_RELEASE" -
  COPYFILE_DISABLE=1 tar -czf - -C "$PWD/deploy" web.Dockerfile zzyl-vue.conf -C "$frontend" dist |
    local_docker build --label "org.opencontainers.image.revision=$revision" -f web.Dockerfile -t "zzyl-web:$ZZYL_RELEASE" -
}

verify() {
  local address page captcha rooms socket_status
  address=$(compose port web 80)
  [[ $address =~ ^127\.0\.0\.1:[0-9]{1,5}$ ]] || fail '未找到本机 Nginx 端口。'
  page=$(curl --noproxy '*' -fsS --max-time 10 "http://$address/login")
  [[ $page == *'id="app"'* ]] || fail '前端路由检查失败。'
  captcha=$(curl --noproxy '*' -fsS --max-time 15 "http://$address/prod-api/captchaImage")
  node -e 'if (JSON.parse(require("fs").readFileSync(0, "utf8")).code !== 200) process.exit(1)' <<<"$captcha" ||
    fail '验证码接口业务状态检查失败。'
  rooms=$(curl --noproxy '*' -fsS --max-time 15 "http://$address/member/roomTypes?status=1")
  node -e 'const r = JSON.parse(require("fs").readFileSync(0, "utf8"))
    if (r.code !== 200 || !Array.isArray(r.data)) process.exit(1)' <<<"$rooms" ||
    fail '小程序房型接口检查失败。'
  curl --noproxy '*' -sS --max-time 15 -w '\n%{http_code}' "http://$address/member/reservation/cancelled-count" |
    node -e 'const r = require("fs").readFileSync(0, "utf8").split("\n")
      if (r.pop() !== "401" || JSON.parse(r.join("\n")).code !== 401) process.exit(1)' ||
    fail '小程序预约接口应要求登录。'
  # 无凭证的握手应被报警通道拒绝，避免把错误的前端兜底页当成正常响应。
  socket_status=$(curl --http1.1 --noproxy '*' -sS -o /dev/null -w '%{http_code}' --max-time 10 \
    -H 'Connection: Upgrade' -H 'Upgrade: websocket' -H 'Sec-WebSocket-Version: 13' \
    -H "Sec-WebSocket-Key: $(openssl rand -base64 16)" -H "Origin: http://$address" \
    "http://$address/prod-api/ws/alerts")
  [[ $socket_status == 403 ]] || fail '报警通道未按预期拒绝无凭证连接，请检查代理和鉴权。'
  echo '已验证管理端、验证码、小程序房型、预约鉴权和报警通道的匿名访问限制。'
}

infra() {
  compose config --quiet
  compose up -d --no-recreate --wait --wait-timeout 240 mysql redis
}

preflight() {
  local mysql redis
  mysql=$(compose ps -q mysql 2>/dev/null) || fail '无法定位 MySQL，请检查独立部署配置和服务状态。'
  redis=$(compose ps -q redis 2>/dev/null) || fail '无法定位 Redis，请检查独立部署配置和服务状态。'
  # 已有容器保留旧配置。只在管道中读取候选 API 的实际连接参数。
  compose config --format json 2>/dev/null |
    env -i "PATH=$PATH" "HOME=$HOME" python3 -B deploy/preflight.py "$project" "$mysql" "$redis"
}

check_image_ids() {
  local service expected actual container
  if [[ -z ${ZZYL_API_ID:-} && -z ${ZZYL_WEB_ID:-} ]]; then return; fi
  for service in api web; do
    if [[ $service == api ]]; then expected="${ZZYL_API_ID:-}"; else expected="${ZZYL_WEB_ID:-}"; fi
    [[ $expected =~ ^sha256:[0-9a-f]{64}$ ]] || fail "缺少 $service 完整镜像 ID，请重新审批。"
    if [[ $1 == running ]]; then
      container=$(compose ps -q "$service")
      actual=$(local_docker container inspect --format '{{.Image}}' "$container")
    else
      actual=$(local_docker image inspect --format '{{.Id}}' "zzyl-$service:$ZZYL_RELEASE")
    fi
    [[ $actual == "$expected" ]] || fail "$service 镜像与审批记录不一致，请检查版本。"
  done
}

snapshot() {
  local service container
  for service in api web; do
    # 包括已停止的容器，避免把停机或未完成的切换误判为首次部署。
    container=$(compose ps -a -q "$service" 2>/dev/null) || fail '无法读取部署项目中的应用状态。'
    if [[ -z $container ]]; then
      echo "$service missing"
      continue
    fi
    [[ $container =~ ^[0-9a-f]{12,64}$ ]] || fail "无法确定唯一的 $service 容器，请核对部署项目。"
    printf '%s ' "$service"
    local_docker container inspect --format \
      '{{.Id}} {{.Image}} {{.State.Status}} {{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}}' \
      "$container" || fail "无法读取 $service 容器，请重新核对。"
  done
}

activate() {
  preflight
  check_image_ids tagged
  if [[ -n ${ZZYL_API_ID:-} || -n ${ZZYL_WEB_ID:-} ]]; then
    local actual
    actual=$(snapshot)
    [[ -n ${ZZYL_ORIGIN:-} && $actual == "$ZZYL_ORIGIN" ]] || fail '在役容器与审批起点不一致，请重新审批。'
  fi
  compose up -d --no-deps --no-build --pull never --wait --wait-timeout 240 api web
  check_image_ids running
  verify
}

case ${1:-all} in
  all)     compose config --quiet; build; images; infra; activate ;;
  build)   build ;;
  images)  images ;;
  infra)   infra ;;
  preflight) preflight ;;
  snapshot) snapshot ;;
  activate) activate ;;
  up)      infra; activate ;;
  verify)  verify ;;
  status)  compose ps -a ;;
  stop)    compose stop ;;
  config)  compose config --quiet ;;
  *)       fail '用法：./deploy/deploy.sh [all|build|images|infra|preflight|snapshot|activate|up|verify|status|stop|config]' ;;
esac
