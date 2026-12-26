#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
classes=../.local/demo-classes
mkdir -p "$classes"
env -u ZZYL_DEMO_PASSWORD javac -proc:none -encoding UTF-8 --release 17 -d "$classes" ./*.java
case ${1:-preview} in
  preview) env -u ZZYL_DEMO_PASSWORD java -cp "$classes" Samples "$@" ;;
  test) env -u ZZYL_DEMO_PASSWORD java -ea -cp "$classes" SamplesTest ;;
  apply|verify|cleanup)
    jar="${ZZYL_DEMO_JDBC_JAR:-$HOME/.m2/repository/com/mysql/mysql-connector-j/8.0.33/mysql-connector-j-8.0.33.jar}"
    [[ -s $jar ]] || { echo '请提供项目的 MySQL JDBC 驱动路径 ZZYL_DEMO_JDBC_JAR。' >&2; exit 2; }
    java -cp "$classes:$jar" Demo "$@" ;;
  *) echo '用法：./demo/run.sh [preview [--admin-history]|test|apply [--admin-history]|verify|cleanup]' >&2; exit 1 ;;
esac
