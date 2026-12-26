#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
classes=../.local/demo-classes
mkdir -p "$classes"
javac -encoding UTF-8 --release 17 -d "$classes" ./*.java
case ${1:-preview} in
  preview) java -cp "$classes" Samples ;;
  test) java -ea -cp "$classes" SamplesTest ;;
  *) echo '用法：./demo/run.sh [preview|test]' >&2; exit 1 ;;
esac
