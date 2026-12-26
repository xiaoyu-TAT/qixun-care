"""仅使用构造的 GitHub Actions 响应，不访问网络。"""
import unittest
from pathlib import Path

from ci_gate import REPOSITORY, REQUIREMENTS, verify


class CiGateTests(unittest.TestCase):
    SHA = "a" * 40

    def setUp(self):
        self.main = {"object": {"type": "commit", "sha": self.SHA}}
        self.workflow = {"id": 96, "path": ".github/workflows/ci.yml", "state": "active"}
        self.run = {
            "id": 42, "run_attempt": 2, "workflow_id": 96, "event": "push", "head_branch": "main",
            "head_sha": self.SHA, "path": self.workflow["path"], "repository": {"full_name": REPOSITORY},
            "head_repository": {"full_name": REPOSITORY}, "status": "completed", "conclusion": "success",
        }
        self.jobs = [{"name": name, "run_id": 42, "head_sha": self.SHA,
                      "status": "completed", "conclusion": "success"} for name in REQUIREMENTS]

    def api(self, path):
        if path == "git/ref/heads/main":
            return self.main
        if path == "actions/workflows/ci.yml":
            return self.workflow
        if path.startswith("actions/workflows/96/runs?"):
            for query in ("branch=main", "event=push", "head_sha=" + self.SHA):
                self.assertIn(query, path)
            self.assertNotIn("status=", path)
            return {"workflow_runs": [self.run]}
        self.assertEqual("actions/runs/42/attempts/2/jobs?per_page=100", path)
        return {"jobs": self.jobs, "total_count": len(self.jobs)}

    def test_exact_main_push_and_same_attempt(self):
        self.assertEqual("42.2", verify(self.SHA, fetch=self.api))
        self.assertEqual("42.2", verify(self.SHA, "42.2", self.api))
        for identity in ("42.1", "43.2"):
            with self.assertRaises(ValueError):
                verify(self.SHA, identity, self.api)

    def test_workflow_and_required_jobs_are_in_sync(self):
        workflow = Path(__file__).resolve().parents[2] / ".github/workflows/ci.yml"
        names = [line.split(": ", 1)[1] for line in workflow.read_text().splitlines() if line.startswith("    name: ")]
        self.assertCountEqual(REQUIREMENTS, names)

    def test_rejects_short_wrong_and_superseded_commits(self):
        for ref in (self.SHA[:12], "main", "b" * 40, self.SHA + "\n"):
            with self.assertRaises(ValueError):
                verify(ref, fetch=self.api)
        def moved(path):
            response = self.api(path)
            if "/jobs?" in path:
                self.main["object"]["sha"] = "c" * 40
            return response
        with self.assertRaises(ValueError):
            verify(self.SHA, fetch=moved)

    def test_rejects_wrong_source_failure_cancel_and_new_attempt(self):
        for key, value in [("event", "pull_request"), ("event", "workflow_dispatch"),
                           ("head_branch", "dev"), ("workflow_id", 12), ("path", "other.yml"),
                           ("repository", {"full_name": "other/fork"}), ("head_repository", None),
                           ("head_sha", "b" * 40), ("status", "in_progress"),
                           ("conclusion", "cancelled"), ("conclusion", "failure")]:
            with self.subTest(key=key, value=value), self.assertRaises(ValueError):
                self.setUp()
                self.run[key] = value
                verify(self.SHA, fetch=self.api)

    def test_rejects_missing_duplicate_skipped_and_mismatched_jobs(self):
        for key, value in [("name", "unknown"), ("run_id", 41), ("head_sha", "b" * 40),
                           ("status", "queued"), ("conclusion", "skipped"), ("conclusion", "failure")]:
            with self.subTest(key=key, value=value), self.assertRaises(ValueError):
                self.setUp()
                self.jobs[0][key] = value
                verify(self.SHA, fetch=self.api)
        self.setUp()
        self.jobs.pop()
        with self.assertRaises(ValueError):
            verify(self.SHA, fetch=self.api)
        self.jobs.append(self.jobs[0])
        with self.assertRaises(ValueError):
            verify(self.SHA, fetch=self.api)

    def test_rejects_inactive_workflow_and_empty_or_restarted_run(self):
        self.workflow["state"] = "disabled_manually"
        with self.assertRaises(ValueError):
            verify(self.SHA, fetch=self.api)

        def no_runs(path):
            if "/runs?" in path:
                return {"workflow_runs": []}
            return self.api(path)

        def restarted(path):
            response = self.api(path)
            if "/jobs?" in path:
                self.run["run_attempt"] += 1
            return response

        self.setUp()
        for api in (no_runs, restarted):
            with self.assertRaises(ValueError):
                verify(self.SHA, fetch=api)

    def test_rollback_checks_recorded_attempt_without_requiring_current_head(self):
        self.main["object"]["sha"] = "d" * 40
        def original(path):
            if path == "actions/runs/42/attempts/2":
                return self.run
            return self.api(path)
        self.assertEqual("42.2", verify(self.SHA, "42.2", original, historical=True))
        for key, value in [("id", 41), ("run_attempt", 3), ("head_sha", "b" * 40),
                           ("conclusion", "failure"), ("event", "pull_request")]:
            with self.subTest(key=key), self.assertRaises(ValueError):
                self.setUp()
                self.run[key] = value
                verify(self.SHA, "42.2", original, historical=True)
        with self.assertRaises(ValueError):
            verify(self.SHA, fetch=original, historical=True)
