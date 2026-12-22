#!/usr/bin/env bash
# 兼容原若依脚本的命令名，统一使用本项目的启动配置和进程记录。
exec "$(dirname "$0")/dev.sh" "$@"
