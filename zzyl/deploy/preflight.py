"""使用候选 API 的连接配置，只读探测同一部署项目中已运行的基础服务。"""
import json
import os
import re
import subprocess
import sys

from migrations import SCHEMA_QUERY, verify_schema


def probe(container, variable, password, args, statement=""):
    # 仅传递当前探针使用的环境变量名。配置、口令及客户端诊断均不进入命令行或日志。
    process = subprocess.run(
        ["docker", "exec", "-i", "-e", variable, container, *args],
        env={"PATH": os.environ["PATH"], "HOME": os.environ["HOME"], variable: password},
        input=statement, text=True, capture_output=True, timeout=30,
    )
    if process.returncode or process.stderr.strip():
        sys.exit("候选 API 无法通过连接检查，请核对部署配置和基础服务状态。")
    return process.stdout.strip()


def check(mysql, redis):
    try:
        env = json.load(sys.stdin)["services"]["api"]["environment"]
        db_password, redis_password = env["ZZYL_DB_PASSWORD"], env["ZZYL_REDIS_PASSWORD"]
        if not all(isinstance(value, str) and value for value in (db_password, redis_password)):
            raise ValueError()
    except (KeyError, TypeError, ValueError):
        sys.exit("候选 API 缺少有效的数据库或缓存连接配置，请检查独立部署文件。")
    if mysql == redis or not all(re.fullmatch("[0-9a-f]{12,64}", cid) for cid in (mysql, redis)):
        sys.exit("请确认部署项目中的 MySQL 和 Redis 各有一个正在运行的容器。")

    metadata = probe(mysql, "MYSQL_PWD", db_password,
                     ["mysql", "--protocol=tcp", "-h127.0.0.1", "-uzzyl", "-N", "-B", "zzyl"], SCHEMA_QUERY)
    try:
        verify_schema(metadata)
    except ValueError as error:
        sys.exit(str(error))
    if probe(redis, "REDISCLI_AUTH", redis_password, ["redis-cli", "ping"]) != "PONG":
        sys.exit("部署缓存未就绪，请检查 Redis。")


if __name__ == "__main__":
    try:
        check(*sys.argv[1:])
    except (OSError, ValueError, subprocess.TimeoutExpired):
        sys.exit("部署连接检查未完成，请核对本机容器和部署配置。")
