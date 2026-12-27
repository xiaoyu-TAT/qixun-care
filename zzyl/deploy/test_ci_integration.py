"""模拟 CI 调度，防止缺失服务或跳过用例仍然通过。"""
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from ci_integration import ROOT, SUITES, check_reports, run_ci, run_tests


class IntegrationTests(unittest.TestCase):
    def test_integration_suites_are_registered_once(self):
        # Maven 的默认测试不执行 *IT，新增的临时库用例必须单独登记并核对报告。
        sources = ROOT / "zzyl-admin/src/test/java"
        names = [path.stem for path in sources.rglob("*IT.java")]
        self.assertCountEqual([*names, "RedisTest"], SUITES)
        self.assertEqual(len(SUITES), len(set(SUITES)))

    def test_never_falls_back_to_a_development_service(self):
        with patch("subprocess.run") as command:
            with self.assertRaises(ValueError):
                run_tests({})
            with self.assertRaises(ValueError):
                run_ci({})
            command.assert_not_called()

    def test_missing_skipped_and_failed_reports_rejected(self):
        with tempfile.TemporaryDirectory() as folder:
            reports = Path(folder)
            report = reports / "TEST-com.zzyl.redis.RedisTest.xml"
            for tests, skips, failures in [(0, 0, 0), (8, 8, 0), (8, 0, 1), (8, 0, 0)]:
                report.write_text(f'<testsuite tests="{tests}" skipped="{skips}" failures="{failures}" errors="0"/>')
                if tests and not skips and not failures:
                    check_reports(reports, ["RedisTest"])
                else:
                    with self.assertRaises(ValueError):
                        check_reports(reports, ["RedisTest"])
            with self.assertRaises(ValueError):
                check_reports(reports, ["RedisTest", "MemberWatchIT"])

    def test_migration_failure_cleans_only_the_two_ephemeral_containers(self):
        mysql, redis = "a" * 64, "b" * 64
        with patch("ci_integration.subprocess.check_output", side_effect=[
            mysql, "127.0.0.1:50101", redis, "127.0.0.1:50102", "PONG"
        ]), patch("ci_integration.subprocess.run") as process, \
                patch("ci_integration.exercise_migrations", side_effect=ValueError("不兼容")), \
                patch("ci_integration.run_tests") as tests:
            process.return_value.stdout = "1"
            with self.assertRaisesRegex(ValueError, "不兼容"):
                run_ci({"GITHUB_ACTIONS": "true", "RUNNER_ENVIRONMENT": "github-hosted"})
        tests.assert_not_called()
        commands = [call.args[0] for call in process.call_args_list]
        self.assertEqual([["docker", "stop", redis], ["docker", "stop", mysql]], commands[-2:])
