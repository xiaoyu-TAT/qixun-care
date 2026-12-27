"""GitHub 托管运行器专用。端口由 Docker 分配，容器、数据和随机密码仅供本次检查。"""
import os
import re
import secrets
import subprocess
import time
import xml.etree.ElementTree as ET
from contextlib import ExitStack

from migrations import ROOT, exercise_migrations

SUITES = ("RedisTest", "MemberPersistenceIT", "MemberWatchIT", "AlertClaimMysqlIT",
          "CareWorkflowMysqlIT", "BookingWorkflowMysqlIT", "InsightMetricsMysqlIT", "StayJourneyMysqlIT")


def check_reports(directory, suites):
    for suite in suites:
        reports = list(directory.glob(f"TEST-*.{suite}.xml"))
        if len(reports) != 1:
            raise ValueError(f"缺少唯一的 {suite} 测试报告。")
        result = ET.parse(reports[0]).getroot()
        if int(result.attrib["tests"]) < 1 or any(int(result.attrib[k]) for k in ("skipped", "errors", "failures")):
            raise ValueError(f"{suite} 有跳过、缺失或失败的测试。")


def run_tests(env):
    if not all(env.get(key) for key in ("ZZYL_DB_PORT", "ZZYL_DB_PASSWORD", "ZZYL_REDIS_PORT",
                                      "ZZYL_REDIS_PASSWORD", "ZZYL_CI_RUN")):
        raise ValueError("缺少本次临时服务信息，拒绝回退到开发环境。")
    subprocess.run(["mvn", "-B", "-ntp", "-pl", "zzyl-admin", "-am", "-Dtest=" + ",".join(SUITES),
                    "-Dsurefire.failIfNoSpecifiedTests=false", "clean", "test"], cwd=ROOT, check=True,
                   env={**env, "ZZYL_REDIS_TEST": "true"})
    check_reports(ROOT / "zzyl-admin/target/surefire-reports", SUITES)


def container(stack, port, image, environment, *args):
    flags = [flag for name in environment for flag in ("--env", name)]
    cid = subprocess.check_output(["docker", "run", "--rm", "--detach", "--publish",
                                   f"127.0.0.1::{port}", *flags, image, *args],
                                  text=True, env={**os.environ, **environment}).strip()
    if not re.fullmatch(r"[a-f0-9]{64}", cid):
        raise ValueError("未取得本次检查的容器编号。")
    stack.callback(subprocess.run, ["docker", "stop", cid], check=True, stdout=subprocess.DEVNULL)
    address = subprocess.check_output(["docker", "port", cid, str(port)], text=True).strip()
    if not re.fullmatch(r"127\.0\.0\.1:[0-9]+", address):
        raise ValueError("临时服务未绑定回环地址。")
    return cid, address.split(":")[1]


def run_ci(context):
    if context.get("GITHUB_ACTIONS") != "true" or context.get("RUNNER_ENVIRONMENT") != "github-hosted":
        raise ValueError("仅在 GitHub 托管的独立运行器执行。")
    env = {**context, "TZ": "Asia/Shanghai", "ZZYL_CI_RUN": secrets.token_hex(16)}
    for key in ("ZZYL_DB_PASSWORD", "ZZYL_REDIS_PASSWORD", "ZZYL_TOKEN_SECRET", "ZZYL_DRUID_PASSWORD"):
        env[key] = secrets.token_hex(32)
    root_password = secrets.token_hex(32)
    with ExitStack() as stack:
        mysql, env["ZZYL_DB_PORT"] = container(stack, 3306, "mysql:8.4", {
            "MYSQL_ROOT_PASSWORD": root_password, "MYSQL_DATABASE": "zzyl", "MYSQL_USER": "zzyl",
            "MYSQL_PASSWORD": env["ZZYL_DB_PASSWORD"], "TZ": env["TZ"]
        }, "--character-set-server=utf8mb4", "--collation-server=utf8mb4_unicode_ci")
        redis, env["ZZYL_REDIS_PORT"] = container(stack, 6379, "redis:6-alpine", {
            "REDISCLI_AUTH": env["ZZYL_REDIS_PASSWORD"]
        }, "sh", "-c", 'exec redis-server --requirepass "$REDISCLI_AUTH"')

        def sql(database, statement):
            result = subprocess.run(["docker", "exec", "-i", "-e", "MYSQL_PWD", mysql, "mysql", "-N", "-B",
                                     "--host=127.0.0.1", "--user=root", "--default-character-set=utf8mb4", database],
                                    env={**context, "MYSQL_PWD": root_password}, text=True, input=statement,
                                    stdout=subprocess.PIPE, check=True)
            return result.stdout.strip()

        for _ in range(90):
            try:
                if sql("zzyl", "select 1") == "1" and subprocess.check_output(
                        ["docker", "exec", redis, "redis-cli", "ping"], text=True).strip() == "PONG":
                    break
            except subprocess.CalledProcessError:
                pass
            time.sleep(1)
        else:
            raise RuntimeError("MySQL 或 Redis 未按时就绪。")
        sql("zzyl", "create database zzyl_upgrade")
        exercise_migrations(sql)
        sql("zzyl", f"create table ci_instance(id char(32)); insert into ci_instance values('{env['ZZYL_CI_RUN']}')")
        run_tests(env)


if __name__ == "__main__":
    run_ci(os.environ)
