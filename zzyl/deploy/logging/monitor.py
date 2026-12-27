"""读取内网 Elasticsearch 聚合，输出本地看板和供巡检使用的退出码。"""
import argparse
from datetime import datetime
from html import escape
import json
import math
from pathlib import Path
import subprocess
import sys

CACHE = {"LEVEL": "护理等级", "PLAN": "护理计划", "PROJECT": "护理项目", "ROOM": "房间价格"}
JOBS = {"CARE": "护理排期", "CONTRACT": "合同状态", "IOT": "报警判断",
        "DELIVERY": "报警投递", "HEARTBEAT": "调度心跳", "OTHER": "其他任务"}
READS = ("HIT", "MISS", "READ_ERROR", "INVALID")
CACHE_RESULTS = READS + ("BYPASS", "WRITE_ERROR", "CLEAR", "CLEAR_ERROR")
JOB_RESULTS = ("OK", "PARTIAL", "FAILED")
WINDOW = 15
ERROR_LIMIT = 3


def query():
    scopes = {key: {"term": {"qx_scope.keyword": key}} for key in (*CACHE, *JOBS)}
    return {
        "size": 0,
        "query": {"bool": {"filter": [
            {"range": {"@timestamp": {"gte": f"now-{WINDOW}m", "lte": "now"}}},
            {"terms": {"qx_kind.keyword": ["CACHE", "JOB"]}}
        ]}},
        "aggs": {"scopes": {
            "filters": {"filters": scopes},
            "aggs": {
                "outcomes": {"terms": {"field": "qx_result.keyword", "size": 16}},
                "mean": {"avg": {"field": "qx_duration_ms"}},
                "peak": {"max": {"field": "qx_duration_ms"}},
                "failed_items": {"sum": {"field": "qx_failed_items"}}
            }
        }}
    }


def collect():
    compose = Path(__file__).with_name("compose.yaml").resolve()
    result = subprocess.run(
        ["docker", "compose", "-f", str(compose), "exec", "-T", "elasticsearch",
         "curl", "-fsS", "--max-time", "10", "-H", "Content-Type: application/json",
         "--data-binary", "@-", "http://localhost:9200/zzyl-admin-*/_search?allow_partial_search_results=false"],
        input=json.dumps(query()), text=True, capture_output=True, timeout=15, check=True)
    return json.loads(result.stdout)


def counts(bucket, allowed):
    values = dict.fromkeys(allowed, 0)
    for entry in bucket["outcomes"]["buckets"]:
        key, count = entry["key"], entry["doc_count"]
        if key not in values or type(count) is not int or count < 0:
            raise ValueError()
        values[key] = count
    if sum(values.values()) != bucket["doc_count"]:
        raise ValueError()
    return values


def value(bucket, field):
    number = bucket[field]["value"]
    if type(number) not in (int, float) or not math.isfinite(number) or number < 0:
        raise ValueError()
    return number


def summarize(data):
    if data["timed_out"] or data["_shards"]["failed"]:
        raise ValueError()
    groups = data["aggregations"]["scopes"]["buckets"]
    alarms, cache, jobs = [], [], []
    for key, name in CACHE.items():
        c = counts(groups[key], CACHE_RESULTS)
        total = sum(c[k] for k in READS)
        rate = f"{c['HIT'] / total:.1%}" if total else "—"
        errors = c["READ_ERROR"] + c["WRITE_ERROR"] + c["INVALID"]
        if c["CLEAR_ERROR"]:
            alarms.append(f"{name}清理失败 {c['CLEAR_ERROR']} 次，请核对缓存失效和有效期。")
        if errors >= ERROR_LIMIT:
            alarms.append(f"{name}读写或内容异常 {errors} 次，请检查 Redis 和缓存格式。")
        cache.append([name, rate, c["HIT"], c["MISS"], c["BYPASS"], c["INVALID"], c["READ_ERROR"],
                      c["WRITE_ERROR"], c["CLEAR"], c["CLEAR_ERROR"]])

    samples = 0
    for key, name in JOBS.items():
        group = groups[key]
        c = counts(group, JOB_RESULTS)
        total = sum(c.values())
        samples += total
        if not total:
            jobs.append([name, 0, 0, 0, 0, "—", "—"])
            continue
        mean, peak = value(group, "mean"), value(group, "peak")
        items = int(value(group, "failed_items"))
        if c["FAILED"] or c["PARTIAL"]:
            alarms.append(f"{name}中断 {c['FAILED']} 轮，部分失败 {c['PARTIAL']} 轮，请核对调度记录。")
        jobs.append([name, total, c["FAILED"], c["PARTIAL"], items, f"{mean:.1f}", int(peak)])

    status = 2 if alarms else (0 if samples else 3)
    if not samples:
        alarms.append("调度无样本，请检查作业启用情况和日志采集。")
    tables = [
        ("调度执行", ["任务", "执行轮次", "中断", "部分失败", "捕获失败项", "平均毫秒", "最长毫秒"], jobs),
        ("护理选项缓存", ["范围", "命中率", "命中", "未命中", "绕过", "内容异常", "读失败", "写失败", "清理成功", "清理失败"], cache)
    ]
    return status, alarms, tables


def render(status, alarms, tables, html, offline):
    title = f"栖巡运行看板 · 近 {WINDOW} 分钟"
    if offline:
        title += " · 离线合成样例"
    captured = datetime.now().astimezone().strftime("%Y-%m-%d %H:%M:%S %z")
    heading = {0: "未触发告警", 2: "触发告警", 3: "数据不足"}[status]
    if not html:
        print(title, captured, heading)
        for warning in alarms:
            print(warning)
        for caption, columns, rows in tables:
            print("\n" + caption)
            for row in [columns, *rows]:
                print("\t".join(map(str, row)))
        return

    print(f'<!doctype html><html lang="zh-CN"><meta charset="utf-8"><title>{title}</title>')
    print("""<style>
body{font:16px/1.6 system-ui,sans-serif;background:#f5f7f8;color:#17364a;max-width:1150px;margin:3rem auto;padding:0 1rem}
h1{font-size:24px}h2{font-size:19px;margin:2rem 0 .5rem}strong{color:#146453}.warning{color:#a83413}
section{overflow:auto}table{width:100%;border-collapse:collapse;background:white}
th,td{text-align:right;padding:10px 14px;white-space:nowrap;border-bottom:1px solid #dae3ea}
th{background:#eaf1f5}th:first-child,td:first-child{text-align:left}
</style>""")
    print(f'<h1>{title}</h1><p>生成时间 {captured}　<strong class="{"warning" if status else ""}">{heading}</strong></p>')
    for warning in alarms:
        print(f'<p class="warning">{escape(warning)}</p>')
    for caption, columns, rows in tables:
        print(f"<h2>{caption}</h2><section><table><thead><tr>")
        print("".join(f"<th>{c}</th>" for c in columns) + "</tr></thead><tbody>")
        for row in rows:
            print("<tr>" + "".join(f"<td>{escape(str(c))}</td>" for c in row) + "</tr>")
        print("</tbody></table></section>")
    print("<p>按采集时间统计。破折号表示没有可用样本。命中率不含事务绕过和写操作。</p></html>")


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--html", action="store_true", help="输出独立 HTML 快照")
    parser.add_argument("--offline", action="store_true", help="仅读取标准输入中的合成聚合结果")
    args = parser.parse_args(argv)
    try:
        data = json.load(sys.stdin) if args.offline else collect()
        status, alarms, tables = summarize(data)
    except (OSError, subprocess.SubprocessError, ValueError, TypeError, KeyError, OverflowError):
        print("运行指标读取失败或聚合不完整，请检查日志栈、索引和字段映射。", file=sys.stderr)
        return 3
    render(status, alarms, tables, args.html, args.offline)
    return status


if __name__ == "__main__":
    sys.exit(main())
