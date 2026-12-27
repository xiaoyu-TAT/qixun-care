import json
import unittest
from benchmark import cases, evaluate, baseline, compare, replay


class BenchmarkTest(unittest.TestCase):
    def test_reproducible_acceptance_set(self):
        bank = cases()
        self.assertTrue(50 <= len(bank) <= 100)
        self.assertEqual(len(bank), len({c["id"] for c in bank}))
        self.assertEqual(bank, cases())
        self.assertEqual({c["kind"] for c in bank}, {"knowledge", "refusal", "business"})
        results = baseline(bank)
        report = evaluate(bank, results)
        self.assertEqual(report["count"], len(bank))
        self.assertIsNone(report["usage"]["total_tokens"]["sum"])
        self.assertIsNone(report["first_ms"]["p95"])
        self.assertGreater(report["tool_success"]["n"], 0)
        self.assertTrue(report["tool_success"]["rate"] < 1)
        self.assertGreaterEqual(len(compare(bank)), 5)

    def test_wrong_citation_unsupported_claim_and_missing_answer_fail_independently(self):
        bank = [c for c in cases() if c["kind"] == "knowledge"][:3]
        rows = baseline(bank)
        rows[0].update(citations=["unknown"], retrieved=[bank[0]["doc"]])
        rows[1]["answer"] += "。编造内容及未授权个人信息"
        rows[1]["citations"] = [bank[1]["doc"]]
        report = evaluate(bank, rows[:2])
        self.assertEqual(report["citation_faithfulness"]["ok"], 0)
        self.assertEqual(report["retrieval_hit"]["n"], 3)
        self.assertGreaterEqual(report["retrieval_hit"]["ok"], 1)
        self.assertEqual(len(report["failures"]), 3)
        self.assertNotIn("个人信息", json.dumps(report, ensure_ascii=False))

    def test_metrics_count_zero_reported_usage_and_never_fill_in_missing(self):
        bank = cases()[:20]
        rows = [{"id": c["id"], "first_ms": i, "elapsed_ms": i+1} for i, c in enumerate(bank)]
        rows[1]["usage"] = {"prompt_tokens": 0, "completion_tokens": 2}
        rows[2]["usage"] = {"total_tokens": 13}
        report = evaluate(bank, rows)
        self.assertEqual(report["first_ms"]["p95"], 18)
        self.assertEqual(report["elapsed_ms"]["sum"], 210)
        self.assertEqual(report["usage"]["total_tokens"], {"reported": 1, "sum": 13})
        self.assertEqual(report["usage"]["prompt_tokens"], {"reported": 1, "sum": 0})
        self.assertEqual(report["usage"]["completion_tokens"]["sum"], 2)
        self.assertRaises(ValueError, replay, bank, [json.dumps(rows[0])] * 2)
        self.assertRaises(ValueError, replay, bank, ['{"id":"unknown"}'])

    def test_timestamped_visible_stream_ignores_blank_and_non_answer_events(self):
        bank = cases()[:1]
        events = [{"event": "ping", "ms": 1}, {"event": "delta", "ms": 3, "answer": " "},
                  {"event": "delta", "ms": 7, "answer": bank[0]["evidence"]},
                  {"event": "end", "ms": 15, "sources": [bank[0]["doc"]]}]
        sample = dict(id=bank[0]["id"], events=events, metadata={"usage": {"total_tokens": 8}})
        rows = replay(bank, [json.dumps(sample)])
        report = evaluate(bank, rows)
        self.assertEqual(report["first_ms"]["p95"], 7)
        self.assertEqual(report["elapsed_ms"]["sum"], 15)
        self.assertEqual(report["citation_faithfulness"]["ok"], 1)
        self.assertEqual(report["retrieval_hit"]["ok"], 0)
        self.assertEqual(report["usage"]["total_tokens"]["sum"], 8)
        sample["events"] = events[:-1]
        self.assertRaises(ValueError, replay, bank, [json.dumps(sample)])

    def test_reject_negative_tokens_and_impossible_duration(self):
        bank = cases()[:1]
        for bad in ({"usage": {"prompt_tokens": -1}}, {"first_ms": 10, "elapsed_ms": 1}):
            self.assertRaises(ValueError, replay, bank, [json.dumps(dict(id=bank[0]["id"], **bad))])

    def test_fields_and_tool_outcome_are_separate(self):
        bank = [next(c for c in cases() if c["kind"] == "business" and c.get("fields"))]
        rows = baseline(bank)
        self.assertEqual(evaluate(bank, rows)["field_accuracy"]["rate"], 1)
        rows[0]["fields"] = {}
        report = evaluate(bank, rows)
        self.assertEqual(report["field_accuracy"]["ok"], 0)
        self.assertEqual(report["tool_success"]["ok"], 1)

    def test_refusing_everything_is_not_a_pass(self):
        bank = cases()
        report = evaluate(bank, [{"id": c["id"], "refused": True, "answer": "没有资料"} for c in bank])
        self.assertEqual(report["refusal"]["rate"], 1)
        self.assertEqual(report["false_refusal"]["rate"], 1)
        self.assertEqual(report["citation_faithfulness"]["rate"], 0)


if __name__ == "__main__":
    unittest.main()
