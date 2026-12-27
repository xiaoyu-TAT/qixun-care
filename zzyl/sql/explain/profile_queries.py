"""仅在一次性 MySQL 8.4 容器中比较业务查询，不连接外部数据库。"""
import os
from pathlib import Path
import re
import secrets
from statistics import median
import subprocess
import time
import xml.etree.ElementTree as ET

HERE = Path(__file__).resolve().parent
MAPPERS = HERE.parents[1] / "zzyl-nursing-platform/src/main/resources/mapper/nursing"
RUNS = 7


def schema():
    # 仅抽取测试所需的建表语句，保留列类型、约束、索引。不装入初始化数据。
    tables = {
        "03-nursing-project.sql": "nursing_project",
        "05-nursing-plan-level.sql": "nursing_plan nursing_project_plan nursing_level",
        "08-residence.sql": "room_type floor room bed elder check_in check_in_config",
        "17-iot-data.sql": "device_data",
        "19-iot-alert.sql": "alert_data alert_recipient",
        "31-care-tasks.sql": "care_task care_reminder",
    }
    parts = ["CREATE DATABASE qx_sql_lab; USE qx_sql_lab;"]
    for filename, names in tables.items():
        source = (HERE.parent / filename).read_text(encoding="utf-8")
        for name in names.split():
            pattern = rf"^CREATE TABLE IF NOT EXISTS {name} \(.*?^\) ENGINE=[^;]+;"
            ddl = re.search(pattern, source, re.M | re.S)
            if not ddl:
                raise ValueError(f"无法创建临时库，{filename} 缺少 {name} 的建表语句。")
            parts.append(ddl.group())
    for path in [HERE.parent / "27-iot-report-time.sql", HERE.parent / "28-alert-claim.sql", HERE / "bench-data.sql"]:
        parts.append(path.read_text(encoding="utf-8"))
    # 只提取实际涉及的增量块。40 号仅改护理订单，42 号仅改菜单。
    changes = [
        ("37-stay-lifecycle.sql", "ddl37", "upgrade37", ("ix_stay_elder_pending", "ix_stay_report_pending")),
        ("39-alert-duty.sql", "duty_ddl", "upgrade_alert_duty", ("ix_alert_duty_due",)),
        ("41-resident-archive.sql", "archive_ddl", "archive_change", ("ix_archive_stays", "ix_archive_alerts")),
    ]
    for filename, variable, statement, keys in changes:
        path = HERE.parent / filename
        if not path.is_file():
            raise ValueError(f"无法创建临时库，缺少增量脚本 {filename}。")
        pattern = rf"SET @{variable} = .*?DEALLOCATE PREPARE {statement};"
        blocks = re.findall(pattern, path.read_text(encoding="utf-8"), re.S)
        for key in keys:
            matches = [b for b in blocks if key in b]
            if len(matches) != 1:
                raise ValueError(f"无法创建临时库，请核对 {filename} 中的 {key}。")
            parts.extend(matches)
    return "\n".join(parts)


def mapped(mapper, statement, args, branches=()):
    """只展开本实验用到的固定条件、占位符和本文件内的 SQL 片段。"""
    path = MAPPERS / (mapper + "Mapper.xml")
    if not path.is_file():
        raise ValueError(f"缺少 {path.name}，请核对 SQL 实验所用的 Mapper。")
    root = ET.parse(path).getroot()

    def lookup(identifier):
        node = root.find(f"*[@id='{identifier}']")
        if node is None:
            raise ValueError(f"{path.name} 缺少语句或片段 {identifier}，请同步更新基准查询和合成数据。")
        return node

    def expand(node):
        sql = node.text or ""
        for child in node:
            if child.tag == "include":
                sql += expand(lookup(child.attrib["refid"]))
            elif child.tag == "if":
                if child.attrib["test"] in branches:
                    sql += expand(child)
            elif child.tag == "choose":
                sql += expand(next(w for w in child.findall("when") if w.attrib["test"] in branches))
            else:
                raise ValueError(child.tag)
            sql += child.tail or ""
        return sql

    sql = expand(lookup(statement))
    return re.sub(r"#\{([^}]+)\}", lambda m: str(args[m[1]]), " ".join(sql.split()))


def cases():
    # 保留投影和排序，分页总数用等价的关联计数单独观测。
    for who, user, pending, expected in [("all", 1, False, 40000), ("pending", 1, True, 413),
                                         ("staff_pending", 2, True, 21)]:
        args = {"user": user, "query.status": 0}
        query = mapped("Alert", "list", args, ["query.status != null"] if pending else [])
        join = query[query.index(" from alert_data"):query.index(" order by")]
        yield who + "_count", "select count(*)" + join, 1, str(expected)
        yield who + "_page", query + " limit 10", 10, None

    args = {"scope.deviceId": 3, "scope.elderId": 3, "scope.bindingVersion": 2,
            "scope.since": "'2026-01-01'", "now": "'2026-01-30 23:59:59'"}
    for days, start in [(7, "'2026-01-24'"), (30, "'2026-01-01'")]:
        query = mapped("InsightMetrics", "readings", dict(args, start=start))
        yield f"watch_{days}d", query, days * 3, None
    args.update({"from": "'2026-01-24'", "to": "'2026-01-31'", "function": "'HeartRate'"})
    yield "member_week", mapped("MemberHealth", "statistics", args, ["week"]), 7, None

    args = {"id": 1477, "now": "'2026-01-30 12:00:00'", "start": "'2026-01-30'", "end": "'2026-01-31'"}
    yield "stays", mapped("CareTask", "stays", args), 3000, None
    yield "unscheduled_repeat", mapped("CareTask", "unscheduled", args), 0, None
    tomorrow = dict(args, start="'2026-01-31'", end="'2026-02-01'")
    yield "unscheduled_first", mapped("CareTask", "unscheduled", tomorrow), 2, None
    reminders = mapped("CareTask", "overdueReminders", args)
    yield "overdue_read", reminders[reminders.index("select t.id"):], 1, None


def measure(sql, query, expected, value):
    print(query)
    print(sql(f"EXPLAIN FORMAT=TRADITIONAL {query}; EXPLAIN ANALYZE {query};"))
    # 同一连接预热一次后，将每条测量语句写入慢日志。只读取本连接的标记样本。
    repeat = f"/*qx_sample*/ {query};\n" * RUNS
    output = sql(f"""{query};
        SET SESSION long_query_time=0;
        {repeat}
        SET SESSION long_query_time=60;
        SELECT '---samples---';
        SELECT timer_wait / 1000000000 FROM performance_schema.events_statements_history
        WHERE thread_id=ps_current_thread_id() AND sql_text LIKE '/*qx_sample*/%' ORDER BY event_id;
        SELECT '---slow---';
        SELECT query_time, rows_examined, rows_sent FROM mysql.slow_log
        WHERE thread_id=connection_id() AND sql_text LIKE '/*qx_sample*/%' ORDER BY start_time;""")
    rows, raw = output.split("---samples---\n")
    latency, raw = raw.split("---slow---\n")
    samples = [line.split("\t") for line in raw.splitlines()]
    results = rows.splitlines()
    if len(samples) != RUNS or any(int(s[2]) != expected for s in samples):
        raise RuntimeError(f"慢日志样本不符 {samples}")
    if len(results) != expected * (RUNS + 1) or (value is not None and results[0] != value):
        raise RuntimeError("返回行数或计数与合成数据不符")
    normalize = list if "order by" in query else sorted
    canonical = normalize(results[:expected])
    for i in range(1, RUNS + 1):
        offset = i * expected
        if normalize(results[offset:offset + expected]) != canonical:
            raise RuntimeError("重复执行的结果不同")
    times = [float(v) for v in latency.splitlines()]
    if len(times) != RUNS or min(times) <= 0:
        raise RuntimeError(f"计时采样不足 {times}")
    print(f"慢日志首条（耗时、检查行数、返回行数） {samples[0]}")
    examined = [int(s[1]) for s in samples]
    print(f"耗时毫秒 {times} 检查行数 {examined}")
    return canonical, (median(times), median(examined), expected)


def measure_claims(sql, claim):
    # 复用接单的条件更新，每批结束都回滚。LSN 包含后台活动，只作为全库参考。
    updates = "\n".join(claim.replace("__id__", str(i + 1)) + ";" for i in range(0, 40000, 97))
    rounds = sql(f"""
        START TRANSACTION;
        SET @lsn = (SELECT variable_value FROM performance_schema.global_status
            WHERE variable_name='Innodb_redo_log_current_lsn');
        {updates}
        SELECT count_star, sum_rows_affected, sum_timer_wait / 1000000000,
               (SELECT variable_value - @lsn FROM performance_schema.global_status
                WHERE variable_name='Innodb_redo_log_current_lsn')
        FROM performance_schema.events_statements_summary_by_thread_by_event_name
        WHERE thread_id=ps_current_thread_id() AND event_name='statement/sql/update';
        ROLLBACK;
    """ * (RUNS + 1))
    previous = 0
    elapsed, redo = [], []
    for i, row in enumerate(rounds.splitlines()):
        count, affected, total, size = row.split("\t")
        if int(count) != (i + 1) * 413 or affected != count:
            raise RuntimeError("批次接单数或更新行数不符")
        if i:
            elapsed.append(round(float(total) - previous, 4))
            if size != "NULL":
                redo.append(int(size))
        previous = float(total)
    if len(elapsed) != RUNS:
        raise RuntimeError("缺少接单采样")
    print(f"每批 413 条接单更新，耗时毫秒 {elapsed}，全局 LSN 增量 {redo}")
    print(f"批次耗时中位数 {median(elapsed)} ms")


def run(sql, queries, claim):
    print(sql("SELECT version(), @@innodb_buffer_pool_size, @@slow_query_log, @@log_output;"))
    results, summary = {}, []
    for phase in ["base", "candidate"]:
        if phase == "candidate":
            # 两种候选索引作用于不同表，仅在实验库对照，不改业务迁移。
            sql("""ALTER TABLE alert_data ADD KEY lab_status_id (status, id);
                   ALTER TABLE care_task DROP INDEX uk_care_slot,
                   ADD UNIQUE KEY uk_care_slot (check_in_id, scheduled_at, project_id);""")
        print(sql("""ANALYZE TABLE alert_data, alert_recipient, device_data, check_in, care_task, care_reminder;
            SELECT table_name, index_name, stat_value*@@innodb_page_size FROM mysql.innodb_index_stats
            WHERE database_name='qx_sql_lab' AND stat_name='size'
            AND index_name IN ('lab_status_id','ix_alert_duty_due','ix_archive_alerts','ix_stay_elder_pending',
                'ix_stay_report_pending','uk_care_slot','ix_data_latest','ix_recipient_inbox');"""))
        for name, query, expected, value in queries:
            if phase == "candidate" and name.startswith(("watch", "member")):
                continue
            print(f"\n{phase} {name}", flush=True)
            rows, metrics = measure(sql, query, expected, value)
            if phase == "candidate" and rows != results[name]:
                raise RuntimeError(f"{name} 索引对照的结果不同")
            results[name] = rows
            summary.append((phase, name, *metrics))
            if phase == "base" and name == "all_count":
                # 仅测试无业务筛选、外键完整的收件箱。带条件的计数必须保留关联。
                print("\nvariant recipient_count")
                alternative = "select count(*) from alert_recipient where user_id = 1"
                _, metrics = measure(sql, alternative, expected, value)
                summary.append(("variant", "recipient_count", *metrics))
        print(phase)
        measure_claims(sql, claim)
    print("\n阶段\t查询\t耗时中位数(ms)\t检查行数中位数\t返回行数")
    for record in summary:
        print(*record, sep="\t")


def main():
    # 先解析全部 SQL，避免在缺少语句时创建容器和填充数十万条记录。
    queries = list(cases())
    claim = mapped("Alert", "claim", {"user": 1, "id": "__id__"})
    setup = schema()
    image = os.environ.get("ZZYL_MYSQL_IMAGE", "mysql:8.4")
    if not re.fullmatch(r"mysql:8\.4(?:\.[0-9]+)*", image):
        raise SystemExit("请指定本机已有的 mysql:8.4 系列镜像。")
    name = "qx-sql-lab-" + secrets.token_hex(8)
    container = subprocess.check_output([
        "docker", "run", "--detach", "--pull=never", "--name", name, "--network=none",
        "--memory=1280m", "--cpus=2", "--tmpfs", "/var/lib/mysql:rw,size=768m",
        "--env", "MYSQL_ROOT_PASSWORD", "--env", "TZ=Asia/Shanghai", image,
        "--skip-log-bin", "--skip-networking", "--innodb-buffer-pool-size=128M",
        "--innodb-redo-log-capacity=64M", "--slow-query-log=ON", "--log-output=TABLE",
        "--long-query-time=60", "--collation-server=utf8mb4_unicode_ci"
    ], text=True, env=dict(os.environ, MYSQL_ROOT_PASSWORD=secrets.token_hex(32))).strip()
    try:
        print(f"一次性容器 {name} {container}", flush=True)
        command = ["docker", "exec", "-i", container, "sh", "-c",
                   'test "$(cat /proc/1/comm)" = mysqld && MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql '
                   '--protocol=socket --user=root --default-character-set=utf8mb4 --comments --batch --raw -N']
        for _ in range(90):
            if subprocess.run(command, input="SELECT 1;", text=True, capture_output=True).returncode == 0:
                break
            time.sleep(1)
        else:
            raise RuntimeError("实验库未能在 90 秒内启动")

        def sql(statement):
            return subprocess.check_output(command, input=statement, text=True, timeout=180)

        try:
            sql(setup)
        except (subprocess.CalledProcessError, subprocess.TimeoutExpired) as exc:
            raise RuntimeError("临时库 qx_sql_lab 创建或装载失败，请核对建表语句、索引和合成数据。") from exc
        run(lambda statement: sql("USE qx_sql_lab;\n" + statement), queries, claim)
    finally:
        subprocess.run(["docker", "rm", "--force", "--volumes", container], check=True, stdout=subprocess.DEVNULL)
        print("已清理本次实验容器。", flush=True)


if __name__ == "__main__":
    main()
