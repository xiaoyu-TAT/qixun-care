"""完全使用合成的聚合响应，不读取任何服务、日志或凭据。"""
import io
import json
import subprocess
import unittest
from contextlib import redirect_stdout, redirect_stderr
from unittest.mock import patch

import monitor


def response():
    # 模拟 Elasticsearch 中没有匹配事件时的具名桶。
    groups = {}
    for name in ("LEVEL", "PLAN", "PROJECT", "ROOM", "CARE", "CONTRACT", "IOT", "DELIVERY", "HEARTBEAT", "OTHER"):
        groups[name] = {"doc_count": 0, "outcomes": {"buckets": []}, "mean": {"value": None},
                        "peak": {"value": None}, "failed_items": {"value": 0}}
    return {"timed_out": False, "_shards": {"failed": 0}, "aggregations": {"scopes": {"buckets": groups}}}


def record(data, name, **counts):
    bucket = data["aggregations"]["scopes"]["buckets"][name]
    bucket["doc_count"] = sum(counts.values())
    bucket["outcomes"]["buckets"] = [{"key": label, "doc_count": value} for label, value in counts.items()]
    if name in monitor.JOBS:
        bucket.update({"mean": {"value": 15.5}, "peak": {"value": 21}, "failed_items": {"value": 2 if counts.get("PARTIAL") else 0}})


class MonitorTests(unittest.TestCase):
    def check_view(self, data, code, html=False):
        with redirect_stdout(io.StringIO()) as output, redirect_stderr(io.StringIO()) as errors, \
                patch("sys.stdin", io.StringIO(json.dumps(data))), patch("subprocess.run") as docker:
            actual = monitor.main(["--offline"] + (["--html"] if html else []))
            self.assertEqual(code, actual)
            docker.assert_not_called()
            return output.getvalue() + errors.getvalue()

    def test_query_is_local_aggregate_only(self):
        data = response()
        with patch("subprocess.run", return_value=subprocess.CompletedProcess([], 0, json.dumps(data))) as command:
            self.assertEqual(data, monitor.collect())
        request = command.call_args
        self.assertIn("http://localhost:9200/zzyl-admin-*/_search", " ".join(request.args[0]))
        self.assertIn("-T", request.args[0])
        body = json.loads(request.kwargs["input"])
        self.assertEqual(0, body["size"])
        self.assertIn("now-15m", json.dumps(body["query"]))
        scopes = body["aggs"]["scopes"]
        self.assertEqual(set(monitor.JOBS) | set(monitor.CACHE), set(scopes["filters"]["filters"]))
        self.assertEqual("qx_duration_ms", scopes["aggs"]["mean"]["avg"]["field"])

    def test_hit_rate_does_not_double_count_bypasses_and_evictions(self):
        data = response()
        record(data, "ROOM", HIT=8, MISS=2, BYPASS=3, CLEAR=4)
        record(data, "CARE", OK=2)
        text = self.check_view(data, 0)
        self.assertIn("80.0%", text)
        self.assertIn("15.5", text)
        self.assertIn("21", text)
        self.assertIn("未触发", text)

    def test_failed_job_and_partial_job_both_trigger_even_if_no_cache_data(self):
        for outcome in ("FAILED", "PARTIAL"):
            with self.subTest(outcome=outcome):
                data = response()
                record(data, "CARE", **{outcome: 1})
                data["unexpected"] = "合成敏感内容"
                page = self.check_view(data, 2, html=True)
                self.assertIn("<table", page)
                self.assertIn("护理排期", page)
                self.assertIn("告警", page)
                self.assertNotIn("合成敏感内容", page)

    def test_cache_error_thresholds_and_recovery(self):
        data = response()
        record(data, "CARE", OK=1)
        for counts in ({"READ_ERROR": 3}, {"INVALID": 1, "WRITE_ERROR": 2}, {"CLEAR_ERROR": 1}):
            record(data, "PLAN", **counts)
            self.assertIn("护理计划", self.check_view(data, 2))
        record(data, "PLAN", READ_ERROR=2)
        self.check_view(data, 0)

    def test_cache_alarm_survives_missing_job_sample(self):
        data = response()
        record(data, "PROJECT", CLEAR_ERROR=1)
        view = self.check_view(data, 2, html=True)
        self.assertIn("合成", view)
        self.assertIn("护理项目清理失败", view)
        self.assertIn("调度无样本", view)

    def test_no_sample_and_incomplete_response_cannot_claim_normal_operation(self):
        data = response()
        self.assertIn("无样本", self.check_view(data, 3))
        record(data, "LEVEL", HIT=5)
        self.assertIn("调度", self.check_view(data, 3))
        record(data, "CARE", OK=1)
        for fault in ({"_shards": {"failed": 1}}, {"timed_out": True}, {"aggregations": {}}):
            self.check_view({**data, **fault}, 3)
        record(data, "CARE", **{"<script>合成内容</script>": 1})
        self.assertNotIn("合成内容", self.check_view(data, 3, html=True))

    def test_unavailable_elasticsearch_is_distinct_from_no_failures(self):
        with patch("subprocess.run", side_effect=subprocess.TimeoutExpired("合成详情", 5)), \
                redirect_stderr(io.StringIO()) as output:
            self.assertEqual(3, monitor.main([]))
            self.assertNotIn("合成详情", output.getvalue())
