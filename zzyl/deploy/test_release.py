"""在临时目录模拟发布、审批至回退，不接触 Docker 或外部服务。"""
import json
import os
import subprocess
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import release


class DeliveryTests(unittest.TestCase):
    def setUp(self):
        sandbox = tempfile.TemporaryDirectory()
        self.addCleanup(sandbox.cleanup)
        self.base = Path(sandbox.name)
        self.ledger = self.base / "versions"
        self.ledger.mkdir(mode=0o700)
        self.config = self.base / "env"
        self.config.write_text("demo-only")
        self.sha = "a" * 40
        self.version = self.sha + "-7"
        self.ids = {"api": "sha256:" + "b" * 64, "web": "sha256:" + "c" * 64}
        self.mock(patch.dict(os.environ, {
            "ZZYL_ACTION": "DEPLOY", "ZZYL_CHECKOUT": self.sha, "ZZYL_CI": "123.4",
            "ZZYL_RELEASE": self.version, "BUILD_NUMBER": "7",
            "ZZYL_ENV_FILE": str(self.config), "ZZYL_RELEASE_DIR": str(self.ledger),
            "WORKSPACE": str(self.base / "work"), "PATH": "/usr/bin:/bin", "HOME": str(self.base),
        }, clear=True))
        self.mock(patch.object(release, "ARTIFACTS", self.base / "work/target"))
        self.mock(patch.object(release, "check_checkout"))
        self.verify = self.mock(patch.object(release, "verify"))
        self.images = self.mock(patch.object(release, "image_ids", return_value=self.ids))
        self.deploy = self.mock(patch.object(release, "run_deploy"))
        self.live = self.mock(patch("release.subprocess.check_output", return_value="api missing\nweb missing\n"))

    def mock(self, stub):
        self.addCleanup(stub.stop)
        return stub.start()

    def approve(self):
        release.run("prepare")
        os.environ["ZZYL_PLAN"] = release.run("preflight")
        os.environ["ZZYL_APPROVED_BY"] = "test"

    def observed(self, container="1", state="running healthy", image=None):
        return (f"api {container * 64} {image or self.ids['api']} {state}\n"
                f"web {'2' * 64} {self.ids['web']} running healthy\n")

    def first_release(self):
        self.approve()
        release.run("activate")
        self.live.return_value = self.observed()
        self.deploy.reset_mock()
        os.environ.update(ZZYL_RELEASE=self.sha + "-8", BUILD_NUMBER="8")

    def test_approval_and_rollback_are_bound_to_the_same_compose_project(self):
        os.environ.update(ZZYL_DEPLOY_PROJECT="zzyl-deploy-verify", ZZYL_WEB_PORT="18081")
        self.approve()
        record = json.loads((release.ARTIFACTS / "candidate.json").read_text())
        self.assertEqual("zzyl-deploy-verify", record["project"])
        self.assertEqual(record["project"], self.deploy.call_args.args[1]["ZZYL_DEPLOY_PROJECT"])
        with patch.dict(os.environ, ZZYL_DEPLOY_PROJECT="zzyl-deploy"), self.assertRaises(ValueError):
            release.run("activate")
        release.run("activate")
        self.live.return_value = self.observed()
        os.environ.update(ZZYL_DEPLOY_PROJECT="zzyl-deploy", BUILD_NUMBER="8", ZZYL_RELEASE=self.sha + "-8")
        with self.assertRaises(ValueError):
            self.approve()
        os.environ.update(ZZYL_ACTION="ROLLBACK", ZZYL_RELEASE=self.version)
        with self.assertRaises(ValueError):
            release.run("prepare")

    def test_legacy_receipts_can_only_restore_default_project(self):
        self.first_release()
        for path in (self.ledger / "current.json", self.ledger / (self.version + ".json")):
            record = json.loads(path.read_text())
            del record["candidate"]["project"]
            path.write_text(json.dumps(record))
        os.environ.update(ZZYL_ACTION="ROLLBACK", ZZYL_RELEASE=self.version)
        with patch.dict(os.environ, ZZYL_DEPLOY_PROJECT="zzyl-deploy-verify"), self.assertRaises(ValueError):
            release.run("prepare")
        self.approve()
        release.run("activate")
        self.assertEqual("zzyl-deploy", self.deploy.call_args.args[1]["ZZYL_DEPLOY_PROJECT"])
        os.environ.update(ZZYL_ACTION="DEPLOY", ZZYL_RELEASE=self.sha + "-8")
        self.approve()

    def test_invalid_deployment_target_never_calls_docker(self):
        for project in ("", "zzyl", "zzyl-deploy-verify-extra"):
            with self.subTest(project=project), patch.dict(os.environ, ZZYL_DEPLOY_PROJECT=project):
                with self.assertRaises(ValueError):
                    release.run("prepare")
        self.images.assert_not_called()

    def test_first_deploy_rejects_existing_untracked_and_stopped_services(self):
        release.run("prepare")
        for observed in (self.observed(), self.observed(state="exited unhealthy"), "api missing\nweb missing\nweb missing"):
            with self.subTest(observed=observed), self.assertRaises(ValueError):
                self.live.return_value = observed
                release.run("preflight")
        self.deploy.assert_not_called()

    def test_deploy_blocks_partial_switch_missing_history_and_unhealthy_apps(self):
        self.first_release()
        release.run("prepare")
        for observed in (self.observed(image="sha256:" + "e" * 64), self.observed(state="running unhealthy"),
                         self.observed(state="exited healthy"), "api missing\nweb missing\n"):
            with self.subTest(observed=observed), self.assertRaises(ValueError):
                self.live.return_value = observed
                release.run("preflight")
        (self.ledger / "current.json").unlink()
        with self.assertRaises(ValueError):
            release.run("preflight")
        self.deploy.assert_not_called()

    def test_approval_binds_same_image_replacement_and_health_transitions(self):
        self.first_release()
        self.approve()
        for observed in (self.observed(container="3"), self.observed(state="running unhealthy")):
            with self.subTest(observed=observed), self.assertRaises(ValueError):
                self.live.return_value = observed
                release.run("activate")
        self.live.return_value = self.observed()
        release.run("activate")
        self.assertEqual(self.observed().strip(), self.deploy.call_args.args[1]["ZZYL_ORIGIN"])
        self.assertEqual(["preflight", "activate"], [c.args[0] for c in self.deploy.call_args_list])

    def test_missing_original_receipt_never_counts_as_a_verified_version(self):
        self.first_release()
        (self.ledger / (self.version + ".json")).unlink()
        with self.assertRaisesRegex(ValueError, "成功发布记录"):
            self.approve()
        os.environ.update(ZZYL_ACTION="ROLLBACK", ZZYL_RELEASE=self.version)
        with self.assertRaises((FileNotFoundError, ValueError)):
            self.approve()
        self.deploy.assert_not_called()

    def test_only_explicit_recovery_can_restore_missing_current_pointer(self):
        self.first_release()
        (self.ledger / "current.json").unlink()
        with self.assertRaisesRegex(ValueError, "缺少当前版本台账"):
            self.approve()
        os.environ.update(ZZYL_ACTION="ROLLBACK", ZZYL_RELEASE=self.version)
        self.approve()
        (release.ARTIFACTS / "origin.json").write_text("{}")
        with self.assertRaisesRegex(ValueError, "审批"):
            release.run("activate")
        self.approve()
        release.run("activate")
        restored = json.loads((self.ledger / "current.json").read_text())
        self.assertEqual("ROLLBACK", restored["action"])
        self.assertEqual(self.version, restored["candidate"]["version"])

    def test_approved_recovery_from_partial_switch_or_stop_binds_actual_state(self):
        self.first_release()
        os.environ.update(ZZYL_ACTION="ROLLBACK", ZZYL_RELEASE=self.version)
        for observed in (self.observed(image="sha256:" + "e" * 64), self.observed(state="exited unhealthy"),
                         "api missing\nweb missing\n"):
            with self.subTest(observed=observed):
                self.live.return_value = observed
                self.approve()
                before = (release.ARTIFACTS / "origin.json").read_text()
                self.assertIn(self.version, before)
                self.assertIn("恢复", before)
                self.assertNotIn("demo-only", before)
                self.live.return_value = self.observed(container="4")
                with self.assertRaises(ValueError):
                    release.run("activate")
                self.live.return_value = observed
                release.run("activate")
                self.assertEqual(observed.strip(), self.deploy.call_args.args[1]["ZZYL_ORIGIN"])

    def test_build_records_candidate_without_deployment_credentials(self):
        os.environ["ZZYL_ACTION"] = "BUILD"
        del os.environ["ZZYL_ENV_FILE"], os.environ["ZZYL_RELEASE_DIR"]
        release.run("prepare")
        self.assertEqual(self.ids, json.loads((release.ARTIFACTS / "candidate.json").read_text())["images"])
        with self.assertRaises(ValueError):
            release.run("activate")
        self.deploy.assert_not_called()
        self.live.assert_not_called()

    def test_send_only_approved_images_and_recheck_original_ci_for_rollback(self):
        self.approve()
        release.run("activate")
        self.assertEqual(2, self.verify.call_count)
        self.verify.assert_called_with(self.sha, "123.4", historical=False)
        _, env = self.deploy.call_args.args
        self.assertEqual(self.ids["api"], env["ZZYL_API_ID"])
        self.assertNotIn("ZZYL_GITHUB_TOKEN", env)
        previous = self.ledger / (self.version + ".json")
        record = previous.read_text()
        self.assertNotIn("demo-only", record)
        os.environ.update(ZZYL_ACTION="ROLLBACK", ZZYL_CHECKOUT="f" * 40, BUILD_NUMBER="9")
        del os.environ["ZZYL_CI"]
        self.approve()
        release.run("activate")
        self.verify.assert_called_with(self.sha, "123.4", historical=True)
        self.assertEqual(record, previous.read_text())
        self.assertEqual("ROLLBACK", json.loads((self.ledger / "current.json").read_text())["action"])

    def test_unknown_or_incompatible_rollback_refused(self):
        os.environ["ZZYL_ACTION"] = "ROLLBACK"
        with self.assertRaises((ValueError, FileNotFoundError)):
            release.run("prepare")
        os.environ["ZZYL_ACTION"] = "DEPLOY"
        self.approve()
        release.run("activate")
        os.environ["ZZYL_ACTION"] = "ROLLBACK"
        with patch.object(release, "layout", return_value="changed"):
            with self.assertRaises(ValueError):
                release.run("prepare")

    def test_approval_covers_deploy_compose_and_both_care_migration_files(self):
        self.approve()
        read = Path.read_bytes
        for name in ("deploy/compose.yaml", "sql/43-care-plan-times.sql", "sql/44-care-rotation.sql"):
            target = release.ROOT / name

            def changed(path):
                return read(path) + (b"\n" if path == target else b"")

            with self.subTest(script=name), patch.object(Path, "read_bytes", changed):
                with self.assertRaisesRegex(ValueError, "候选清单"):
                    release.run("activate")
        self.assertEqual(["preflight"], [call.args[0] for call in self.deploy.call_args_list])

    def test_changed_config_or_image_or_approval_blocks_switch(self):
        self.approve()
        self.config.write_text("changed")
        with self.assertRaises(ValueError):
            release.run("activate")
        self.config.write_text("demo-only")
        self.images.return_value = {**self.ids, "api": "sha256:" + "d" * 64}
        with self.assertRaises(ValueError):
            release.run("activate")
        self.images.return_value = self.ids
        os.environ["ZZYL_APPROVED_BY"] = ""
        with self.assertRaises(ValueError):
            release.run("activate")
        self.assertEqual(["preflight"], [call.args[0] for call in self.deploy.call_args_list])

    def test_ci_rejection_after_approval_prevents_activation(self):
        self.approve()
        self.verify.side_effect = ValueError("CI 已变化")
        with self.assertRaises(ValueError):
            release.run("activate")
        self.assertEqual(1, self.deploy.call_count)

    def test_failed_health_check_never_promoted(self):
        self.approve()
        self.deploy.side_effect = subprocess.CalledProcessError(1, "verify")
        with self.assertRaises(subprocess.CalledProcessError):
            release.run("activate")
        self.assertFalse((self.ledger / "current.json").exists())
        self.assertFalse((self.ledger / (self.version + ".json")).exists())
        self.assertEqual("failure", json.loads((release.ARTIFACTS / "result.json").read_text())["status"])

    def test_workspace_or_ambiguous_version_forbidden(self):
        for version in ["short-1", "../bad", self.sha + "-8", "f" * 40 + "-7"]:
            with patch.dict(os.environ, ZZYL_RELEASE=version), self.assertRaises(ValueError):
                release.run("prepare")
        os.environ["ZZYL_RELEASE_DIR"] = os.environ["WORKSPACE"]
        with self.assertRaises(ValueError):
            release.run("prepare")

    def test_changed_candidate_or_active_version_requires_new_approval(self):
        self.approve()
        candidate = release.ARTIFACTS / "candidate.json"
        original = candidate.read_bytes()
        candidate.write_text("{}")
        with self.assertRaises(ValueError):
            release.run("activate")
        candidate.write_bytes(original)
        (self.ledger / "current.json").write_text('{"candidate":{"version":"newer"}}')
        with self.assertRaises(ValueError):
            release.run("activate")
        self.assertEqual(1, self.deploy.call_count)

    def test_rollback_never_accepts_failed_release_record(self):
        self.approve()
        release.run("activate")
        path = self.ledger / (self.version + ".json")
        record = json.loads(path.read_text())
        record["status"] = "failure"
        path.write_text(json.dumps(record))
        os.environ["ZZYL_ACTION"] = "ROLLBACK"
        with self.assertRaises(ValueError):
            release.run("prepare")


class ImageTests(unittest.TestCase):
    def test_require_local_image_id_and_matching_commit_label(self):
        sha, image = "a" * 40, "sha256:" + "e" * 64
        with patch("release.subprocess.check_output") as inspect:
            inspect.return_value = f"{image} {sha}\n"
            self.assertEqual({"api": image, "web": image}, release.image_ids(sha + "-1", sha))
            self.assertEqual({"PATH", "HOME"}, set(inspect.call_args.kwargs["env"]))
            for response in [f"{image} wrong", f"too-short {sha}"]:
                inspect.return_value = response
                with self.assertRaises(ValueError):
                    release.image_ids(sha + "-1", sha)
