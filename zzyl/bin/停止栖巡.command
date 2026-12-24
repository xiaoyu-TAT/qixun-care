#!/bin/bash
set -e
cd "$(dirname "$0")/.."
export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"
./dev.sh stop
echo '栖巡照护管理平台已停止，数据库和上传文件已保留。'
