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


def check_site(project, service, container, destination):
    # 只取身份、网络和挂载元数据，不把容器环境变量送进审批或日志。
    template = ('{{.Id}} {{index .Config.Labels "com.docker.compose.project"}} '
                '{{index .Config.Labels "com.docker.compose.service"}} {{len .HostConfig.PortBindings}} '
                '{{range $name, $network := .NetworkSettings.Networks}}{{$name}} {{end}}'
                '{{range .Mounts}}{{if or (eq .Destination "/var/lib/mysql") (eq .Destination "/data")}}'
                '{{.Type}} {{.Name}} {{.Destination}} {{end}}{{end}}')
    result = subprocess.run(["docker", "container", "inspect", "--format", template, container],
                            text=True, capture_output=True, timeout=15)
    fields = result.stdout.split()
    expected = [project, service, "0", project + "_default", "volume", f"{project}_{service}-data", destination]
    if (result.returncode or len(fields) != len(expected) + 1 or not fields[0].startswith(container)
            or not re.fullmatch("[0-9a-f]{64}", fields[0]) or fields[1:] != expected):
        sys.exit(f"{service} 隔离检查未通过，请核对项目、数据卷、网络和端口。")
    return fields[0]


def check_api_settings(env):
    # 未配置时由应用使用默认值。三个监测和报警时限允许非正数，护理宽限必须为正。
    for name, minimum in (
            ("ZZYL_CARE_GRACE_MINUTES", 1),
            ("ZZYL_IOT_REPORT_TIMEOUT_MINUTES", -2147483648),
            ("ZZYL_ALERT_CLAIM_MINUTES", -2147483648),
            ("ZZYL_ALERT_HANDLE_MINUTES", -2147483648)):
        if name not in env:
            continue
        raw = str(env[name]).strip(" \t\r\n")
        try:
            if not re.fullmatch(r"[+-]?[0-9]+", raw) or not minimum <= int(raw) <= 2147483647:
                raise ValueError()
        except ValueError:
            sys.exit(f"请将 {name} 设为 {minimum} 至 2147483647 之间的整数。")

    enabled = str(env.get("ZZYL_IOT_AMQP_ENABLED", "true")).strip(" \t\r\n").lower()
    if enabled not in {"true", "false", "on", "off", "yes", "no", "1", "0"}:
        sys.exit("请将 ZZYL_IOT_AMQP_ENABLED 设为 true/false、on/off、yes/no 或 1/0。")


def check(project, mysql, redis):
    try:
        env = json.load(sys.stdin)["services"]["api"]["environment"]
        db_password, redis_password = env["ZZYL_DB_PASSWORD"], env["ZZYL_REDIS_PASSWORD"]
        if not all(isinstance(value, str) and value for value in (db_password, redis_password)):
            raise ValueError()
    except (KeyError, TypeError, ValueError):
        sys.exit("候选 API 缺少有效的数据库或缓存连接配置，请检查独立部署文件。")
    check_api_settings(env)
    if mysql == redis or not all(re.fullmatch("[0-9a-f]{12,64}", cid) for cid in (mysql, redis)):
        sys.exit("请确认部署项目中的 MySQL 和 Redis 各有一个正在运行的容器。")

    # 两项都核对完再发起第一次连接，后续探针固定使用刚核对过的完整容器 ID。
    mysql = check_site(project, "mysql", mysql, "/var/lib/mysql")
    redis = check_site(project, "redis", redis, "/data")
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
