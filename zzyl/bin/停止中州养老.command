#!/bin/bash
set -e
cd "$(dirname "$0")/.."
export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"
./dev.sh stop
echo '中州养老已停止，数据库和上传文件已保留。'
