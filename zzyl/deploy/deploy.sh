#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
export ZZYL_RELEASE="${ZZYL_RELEASE:-local}"
env_file="${ZZYL_ENV_FILE:-.env}"
frontend="$PWD/../zzyl-vue3"
jar_path="$PWD/zzyl-admin/target/zzyl-admin.jar"

fail() { echo "$*" >&2; exit 1; }

compose() {
  [[ -f $env_file ]] || fail '请先从 zzyl/ 运行 ./bin/init-env.sh 或指定 ZZYL_ENV_FILE。'
  docker compose --project-name zzyl-deploy --env-file "$env_file" \
    -f compose.yaml -f deploy/compose.yaml "$@"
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
  # 通过文件清单限制构建上下文，不发送工作区、配置或运行数据。
  tar -cf - -C "$PWD/deploy" api.Dockerfile -C "$(dirname "$jar_path")" zzyl-admin.jar |
    docker build -f api.Dockerfile -t "zzyl-api:$ZZYL_RELEASE" -
  tar -cf - -C "$PWD/deploy" web.Dockerfile zzyl-vue.conf -C "$frontend" dist |
    docker build -f web.Dockerfile -t "zzyl-web:$ZZYL_RELEASE" -
}

verify() {
  local address page captcha
  address=$(compose port web 80)
  [[ $address == 127.0.0.1:* ]] || fail '未找到本机 Nginx 端口。'
  page=$(curl --noproxy '*' -fsS --max-time 10 "http://$address/login")
  [[ $page == *'id="app"'* ]] || fail '前端路由检查失败。'
  captcha=$(curl --noproxy '*' -fsS --max-time 15 "http://$address/prod-api/captchaImage")
  node -e 'if (JSON.parse(require("fs").readFileSync(0, "utf8")).code !== 200) process.exit(1)' <<<"$captcha" ||
    fail '验证码接口业务状态检查失败。'
  echo "已验证管理端和验证码接口：http://$address/login"
}

up() {
  compose config --quiet
  compose up -d --wait --wait-timeout 240
  verify
}

case ${1:-all} in
  all)     compose config --quiet; build; images; up ;;
  build)   build ;;
  images)  images ;;
  up)      up ;;
  verify)  verify ;;
  status)  compose ps -a ;;
  stop)    compose stop ;;
  config)  compose config --quiet ;;
  *)       fail '用法：./deploy/deploy.sh [all|build|images|up|verify|status|stop|config]' ;;
esac
