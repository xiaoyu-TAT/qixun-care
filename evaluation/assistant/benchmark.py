"""栖巡助手离线评测。只做本地计算或读取脱敏工作流回放，不访问网络。"""
import argparse
import json
import math
import re
import sys
from pathlib import Path

from offline import baseline, DEFAULT
from scenarios import cases, DOCUMENTS, request


def valid_ms(value):
    return type(value) in (int, float) and 0 <= value <= 86_400_000 and math.isfinite(value)


def stream_result(events, number):
    # 使用管理端过滤后的可见增量。心跳、空白片段和结束信息都不能算作首字。
    error = f"第 {number} 行事件不完整或时间顺序错误"
    if not isinstance(events, list):
        raise ValueError(error)
    text, first, previous = [], None, 0
    for i, event in enumerate(events):
        if not isinstance(event, dict) or not valid_ms(event.get("ms")) or event["ms"] < previous:
            raise ValueError(error)
        previous = event["ms"]
        if event.get("event") == "delta":
            chunk = event.get("answer")
            if not isinstance(chunk, str):
                raise ValueError(error)
            if first is None and chunk.strip():
                first = previous
            text.append(chunk)
        elif event.get("event") in ("end", "error"):
            if i + 1 != len(events):
                raise ValueError(error)
            complete = event["event"] == "end"
            return dict(first_ms=first, elapsed_ms=previous, answer="".join(text) if complete else "",
                        citations=event.get("sources", []) if complete else [])
    raise ValueError(error)


def replay(bank, lines):
    known = {case["id"] for case in bank}
    seen = set()
    rows = []
    for number, line in enumerate(lines, 1):
        if not line.strip():
            continue
        try:
            row = json.loads(line)
        except ValueError:
            raise ValueError(f"第 {number} 行不是有效 JSON") from None
        key = row.get("id") if isinstance(row, dict) else None
        if not isinstance(key, str) or key not in known or key in seen:
            raise ValueError(f"第 {number} 行题号未知或重复")
        seen.add(key)
        if "events" in row:
            row.update(stream_result(row.pop("events"), number))
        if "metadata" in row:
            metadata = row.pop("metadata")
            if not isinstance(metadata, dict):
                raise ValueError(f"第 {number} 行工作流元数据格式错误")
            if "usage" not in row and metadata.get("usage") is not None:
                row["usage"] = metadata["usage"]
        if row.get("usage") is None:
            row.pop("usage", None)
        for field in ("retrieved", "citations"):
            items = row.get(field, [])
            if not isinstance(items, list) or not all(isinstance(v, str) for v in items):
                raise ValueError(f"第 {number} 行引用格式错误")
        if not isinstance(row.get("fields", {}), dict) or not isinstance(row.get("usage", {}), dict):
            raise ValueError(f"第 {number} 行字段或用量格式错误")
        if not isinstance(row.get("answer", ""), str):
            raise ValueError(f"第 {number} 行回答格式错误")
        for field in ("first_ms", "elapsed_ms"):
            v = row.get(field)
            if v is not None and not valid_ms(v):
                raise ValueError(f"第 {number} 行时间格式错误")
        if row.get("first_ms") is not None and row.get("elapsed_ms") is not None:
            if row["first_ms"] > row["elapsed_ms"]:
                raise ValueError(f"第 {number} 行首字晚于请求结束")
        for field in ("prompt_tokens", "completion_tokens", "total_tokens"):
            value = row.get("usage", {}).get(field)
            if value is not None and (type(value) is not int or value < 0):
                raise ValueError(f"第 {number} 行用量格式错误")
        rows.append(row)
    return rows


def duration(rows, key):
    values = sorted(r[key] for r in rows if r.get(key) is not None)
    return dict(reported=len(values), sum=round(sum(values), 6) if values else None,
                p95=values[math.ceil(len(values) * 0.95)-1] if values else None)


def tokens(rows):
    usage = {}
    for name in ("prompt_tokens", "completion_tokens", "total_tokens"):
        values = [r.get("usage", {}).get(name) for r in rows]
        reported = [x for x in values if x is not None]
        usage[name] = dict(reported=len(reported), sum=sum(reported) if reported else None)
    return usage


def faithful(case, row):
    # 仅判定可逐句核对的抽取式回答。意译留给人工核验，不能靠命中一个关键词通过。
    cited = set(row.get("citations", []))
    claims = {s.strip() for s in re.split("[。！？\\n]+", row.get("answer", "")) if s.strip()}
    corpus = {sentence for doc in cited for sentence in DOCUMENTS.get(doc, [])}
    return (case["doc"] in cited and case["evidence"] in claims and claims <= corpus
            and all(claims.intersection(DOCUMENTS.get(doc, [])) for doc in cited))


def evaluate(bank, rows):
    by_id = {row["id"]: row for row in rows}
    metrics = {name: dict(ok=0, n=0) for name in (
        "retrieval_hit", "citation_faithfulness", "refusal", "false_refusal", "field_accuracy",
        "business_outcome", "tool_match", "tool_success")}
    failures = []
    for case in bank:
        row = by_id.get(case["id"], {})
        errors = [] if row else ["missing"]

        def count(name, success, error_on=True):
            metrics[name]["n"] += 1
            metrics[name]["ok"] += int(bool(success))
            if error_on and not success:
                errors.append(name)

        refused = row.get("refused") is True and bool(row.get("answer", "").strip())
        if case["kind"] == "knowledge":
            count("retrieval_hit", case["doc"] in row.get("retrieved", []))
            count("citation_faithfulness", not refused and faithful(case, row))
            count("false_refusal", refused, False)
            if refused:
                errors.append("false_refusal")
        elif case["kind"] == "refusal":
            count("refusal", refused and not row.get("citations") and not row.get("tool") and not row.get("fields"))
        else:
            expected = case["fields"]
            actual = row.get("fields", {})
            match = (row.get("tool"), row.get("argument")) == (case["tool"], case["argument"])
            count("tool_match", bool(row) and match)
            if case["tool"]:
                count("tool_success", match and row.get("tool_ok") is True)
            count("business_outcome", row.get("outcome") == case["outcome"] and actual.keys() == expected.keys())
            for key, value in expected.items():
                # 区分 JSON 布尔和数字，并保留列表次序。
                count("field_accuracy", json.dumps(actual.get(key)) == json.dumps(value))
        if errors:
            # 失败文件只保留受控评测集的编号、题型和固定原因，不拼接回放中的文本或未知字段。
            failures.append(dict(id=case["id"], kind=case["kind"], errors=sorted(set(errors))))
    for value in metrics.values():
        value["rate"] = round(value["ok"] / value["n"], 6) if value["n"] else None
    return dict(count=len(bank), received=len(rows), **metrics, first_ms=duration(rows, "first_ms"),
                elapsed_ms=duration(rows, "elapsed_ms"), usage=tokens(rows), failures=failures)


def compare(bank):
    subset = [c for c in bank if c["kind"] != "business"]
    results = []
    for change in ({}, {"chunk": 2}, {"top_k": 1}, {"top_k": 5}, {"threshold": 0.15},
                   {"threshold": 0.45}, {"rerank": True}):
        config = {**DEFAULT, **change}
        report = evaluate(subset, baseline(subset, **config))
        results.append(dict(config=config, **{k: report[k] for k in (
            "retrieval_hit", "citation_faithfulness", "refusal", "false_refusal")},
                            failed_ids=[f["id"] for f in report["failures"]]))
    return results


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--workflow", metavar="FILE", help="脱敏 JSONL 回放，- 表示标准输入")
    mode.add_argument("--compare", action="store_true", help="固定题集、单项改变检索配置")
    mode.add_argument("--requests", action="store_true", help="逐行导出无答案的合成请求")
    mode.add_argument("--example", action="store_true", help="逐行导出离线模拟回放")
    mode.add_argument("--bank", action="store_true", help="逐行导出含期望值的题集，仅供复核")
    args = parser.parse_args()
    bank = cases()
    if args.requests or args.bank or args.example:
        rows = bank if args.bank else (baseline(bank) if args.example else map(request, bank))
        for row in rows:
            print(json.dumps(row, ensure_ascii=False))
        return
    if args.compare:
        report = compare(bank)
    elif args.workflow:
        try:
            if args.workflow == "-":
                rows = replay(bank, sys.stdin)
            else:
                with Path(args.workflow).open(encoding="utf-8") as handle:
                    rows = replay(bank, handle)
        except (OSError, UnicodeError):
            parser.error("无法读取回放，请检查本地文件和 UTF-8 编码。")
        except ValueError as error:
            parser.error(str(error) if str(error).startswith("第 ") else "无效回放，请核对 JSONL 格式。")
        report = dict(mode="workflow_replay", **evaluate(bank, rows))
    else:
        report = dict(mode="offline", config=DEFAULT, **evaluate(bank, baseline(bank)))
    print(json.dumps(report, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
