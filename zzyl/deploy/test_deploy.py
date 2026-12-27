"""在独立沙箱检查 Compose 渲染和部署时序，模拟所有容器操作。"""
import json
import shutil
import subprocess
import tarfile
import tempfile
import unittest
from pathlib import Path

from migrations import ROOT, init_files, required_objects


class DeploymentTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.work = Path(temp.name) / "zzyl"
        self.work.mkdir()
        self.env = {"PATH": f"{self.work}:/usr/bin:/bin", "HOME": str(self.work)}
        for name in ("deploy/deploy.sh", "bin/init-env.sh"):
            (self.work / name).parent.mkdir()
            shutil.copy2(ROOT / name, self.work / name)
        self.calls = self.work / "called"
        self.executable("docker", """
if [ -n "${ZZYL_DB_PASSWORD:-}" ]; then exit 7; fi
printf '%s\\n' "$*" >> called
""")

    def executable(self, name, code):
        file = self.work / name
        file.write_text("#!/bin/bash\nset -eu\n" + code)
        file.chmod(0o700)

    def command(self, *args, **env):
        return subprocess.run(args, cwd=self.work, env={**self.env, **env}, capture_output=True, text=True)

    def test_no_fallback_to_development_file_or_alias(self):
        dev = self.work / ".env"
        dev.write_text("development")
        alias = self.work / "alias"
        alias.symlink_to(dev)
        for path in ("", str(dev), str(alias)):
            result = self.command("./deploy/deploy.sh", "config", ZZYL_ENV_FILE=path)
            self.assertNotEqual(0, result.returncode)
            self.assertFalse(self.calls.exists())

    def test_isolated_config_ignores_development_environment(self):
        path = self.work / "deployment"
        path.write_text("independent")
        result = self.command("./deploy/deploy.sh", "config", ZZYL_ENV_FILE=str(path),
                              ZZYL_DB_PASSWORD="development")
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn(f"--project-name zzyl-deploy --env-file {path} ", self.calls.read_text())

    def compose_sandbox(self):
        for name in ("compose.yaml", "deploy/compose.yaml"):
            shutil.copy2(ROOT / name, self.work / name)
        (self.work / "bin/docker").symlink_to(shutil.which("docker"))
        # Docker Desktop 的 Compose 插件通常注册在个人目录，沙箱只链接程序本身。
        plugin = shutil.which("docker-compose")
        if plugin:
            plugins = self.work / ".docker/cli-plugins"
            plugins.mkdir(parents=True)
            (plugins / "docker-compose").symlink_to(plugin)
        self.executable("docker", """
[[ $1 == compose && "${*: -2}" == "config --quiet" ]] || exit 2
export DOCKER_HOST="unix://$HOME/unused.sock"
bin/docker "$@"
bin/docker "${@:1:$#-1}" --format json > rendered.json
""")
        (self.work / ".env").write_text("ZZYL_IOT_SK=sample-development\n")
        config = self.work / "deployment"
        config.write_text("".join(f"ZZYL_{key}=sample-required\n" for key in (
            "DB_ROOT_PASSWORD", "DB_PASSWORD", "REDIS_PASSWORD", "DRUID_PASSWORD", "TOKEN_SECRET")))
        return config

    def test_compose_api_settings_defaults_overrides_and_isolation(self):
        defaults = {
            "ZZYL_IOT_AK": "", "ZZYL_IOT_SK": "", "ZZYL_IOT_REGION": "cn-east-3", "ZZYL_IOT_ENDPOINT": "",
            "ZZYL_IOT_PROJECT_ID": "", "ZZYL_IOT_APP_ID": "", "ZZYL_IOT_INSTANCE_ID": "",
            "ZZYL_IOT_AMQP_KEY": "", "ZZYL_IOT_AMQP_CODE": "", "ZZYL_IOT_AMQP_QUEUE": "DefaultQueue",
            "ZZYL_IOT_AMQP_ENABLED": "true", "ZZYL_IOT_DOOR_SERVICE": "", "ZZYL_IOT_DOOR_COMMAND": "",
            "ZZYL_IOT_DOOR_RESULT": "result", "ZZYL_IOT_REPORT_TIMEOUT_MINUTES": "15",
            "ZZYL_ALERT_CLAIM_MINUTES": "10", "ZZYL_ALERT_HANDLE_MINUTES": "30", "ZZYL_CARE_GRACE_MINUTES": "60",
        }
        custom = {key: "sample-" + key for key in defaults}
        custom.update(ZZYL_IOT_AMQP_ENABLED="false", ZZYL_IOT_REPORT_TIMEOUT_MINUTES="0",
                      ZZYL_ALERT_CLAIM_MINUTES="0", ZZYL_ALERT_HANDLE_MINUTES="17", ZZYL_CARE_GRACE_MINUTES="45")
        config = self.compose_sandbox()
        required = config.read_text() + "ZZYL_IOT_UNUSED=sample-unused\n"
        for case, values in (("missing", {}), ("empty", dict.fromkeys(defaults, "")), ("custom", custom)):
            with self.subTest(case=case):
                config.write_text(required + "".join(f"{key}={value}\n" for key, value in values.items()))
                result = self.command("./deploy/deploy.sh", "config", ZZYL_ENV_FILE=str(config),
                                      ZZYL_IOT_SK="sample-terminal", ZZYL_ALERT_CLAIM_MINUTES="99")
                self.assertNotIn("sample-", result.stdout + result.stderr)
                self.assertEqual(0, result.returncode, result.stderr)
                services = json.loads((self.work / "rendered.json").read_text())["services"]
                self.assertIn("api", services)
                expected = custom if case == "custom" else defaults
                for name, service in services.items():
                    settings = {key: value for key, value in service.get("environment", {}).items()
                                if key.startswith(("ZZYL_IOT_", "ZZYL_ALERT_", "ZZYL_CARE_GRACE_MINUTES"))}
                    self.assertEqual(expected if name == "api" else {}, settings, name)

    def test_compose_parse_error_hides_private_values(self):
        config = self.compose_sandbox()
        config.write_text(config.read_text() + 'ZZYL_IOT_SK="sample-unclosed\n')
        result = self.command("./deploy/deploy.sh", "config", ZZYL_ENV_FILE=str(config))
        self.assertNotEqual(0, result.returncode)
        self.assertNotIn("sample-", result.stderr + result.stdout)
        self.assertIn("配置", result.stderr)

    def test_compose_preserves_command_failure_status_without_raw_error(self):
        config = self.work / "deployment"
        config.write_text("independent")
        self.executable("docker", "echo 'sample-private-value' >&2; exit 27")
        result = self.command("./deploy/deploy.sh", "status", ZZYL_ENV_FILE=str(config))
        self.assertEqual(27, result.returncode)
        self.assertIn("Compose ps", result.stderr)
        self.assertNotIn("sample-", result.stderr + result.stdout)

    def test_verification_project_requires_explicit_configuration_and_excludes_dev(self):
        target = self.work / "verification"
        target.write_text("independent")
        result = self.command("./deploy/deploy.sh", "config", ZZYL_ENV_FILE=str(target),
                              ZZYL_DEPLOY_PROJECT="zzyl-deploy-verify", ZZYL_WEB_PORT="18081")
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn("--project-name zzyl-deploy-verify ", self.calls.read_text())
        self.calls.unlink()
        for name in ("zzyl", "zzyl-iot-test", "", "zzyl-deploy-verify "):
            with self.subTest(project=name):
                result = self.command("./deploy/deploy.sh", "config", ZZYL_ENV_FILE=str(target),
                                      ZZYL_DEPLOY_PROJECT=name, ZZYL_WEB_PORT="18081")
                self.assertNotEqual(0, result.returncode)
        self.assertNotEqual(0, self.command("./deploy/deploy.sh", "config", ZZYL_ENV_FILE=str(target),
                                           ZZYL_DEPLOY_PROJECT="zzyl-deploy-verify").returncode)
        self.assertFalse(self.calls.exists())

    def test_deploy_init_preserves_both_existing_files(self):
        dev = self.work / ".env"
        dev.write_text("development")
        target = self.work / ".local/deploy.env"
        self.assertEqual(0, self.command("./bin/init-env.sh", "--deploy").returncode)
        self.assertTrue(target.is_file())
        self.assertEqual(0, target.stat().st_mode & 0o077)
        target.write_text("kept")
        self.assertEqual(0, self.command("./bin/init-env.sh", "--deploy").returncode)
        self.assertEqual("kept", target.read_text())
        self.assertEqual("development", dev.read_text())

    def probe_sandbox(self, extra=""):
        path = self.work / "deployment"
        path.write_text("independent")
        shutil.copy2(ROOT / "deploy/preflight.py", self.work / "deploy")
        shutil.copy2(ROOT / "deploy/migrations.py", self.work / "deploy")
        shutil.copy2(ROOT / "compose.yaml", self.work)
        shutil.copytree(ROOT / "sql", self.work / "sql")
        (self.work / "schema").write_text("\n".join(set().union(*required_objects(init_files()).values())))
        self.render_config()
        self.executable("docker", """
printf '%s\\n' "$*" >> called
case "$*" in
  *"config --format json") cat candidate ;;
  *"ps -q mysql") printf '%064d\\n' 1 ;;
  *"ps -q redis") if [[ ! -f missing ]]; then printf '%064d\\n' 2; fi ;;
  *"com.docker.compose.project"*)
    if [[ ${!#} == *1 ]]; then cat mysql-site; else cat redis-site; fi ;;
  *"exec -T mysql"*) cat >/dev/null; cat schema ;;
  *"exec -T redis"*) echo PONG ;;
  "exec -i -e MYSQL_PWD "*)
    grep -q 'information_schema.columns' || exit 8
    [[ "$MYSQL_PWD" == 'sample db $*' && -z "${REDISCLI_AUTH:-}" ]] || exit 3
    cat schema ;;
  "exec -i -e REDISCLI_AUTH "*)
    [[ "$REDISCLI_AUTH" == 'sample redis $*' && -z "${MYSQL_PWD:-}" ]] || exit 4
    if [[ -f auth-error ]]; then echo 'sample auth failure' >&2; fi
    echo PONG ;;
""" + extra + "\nesac\n")
        (self.work / "mysql-site").write_text(
            f"{1:064d} zzyl-deploy mysql 0 zzyl-deploy_default volume zzyl-deploy_mysql-data /var/lib/mysql")
        (self.work / "redis-site").write_text(
            f"{2:064d} zzyl-deploy redis 0 zzyl-deploy_default volume zzyl-deploy_redis-data /data")
        return path

    def render_config(self, db="sample db $*", redis="sample redis $*", **settings):
        env = {"ZZYL_DB_PASSWORD": db, "ZZYL_REDIS_PASSWORD": redis, **settings}
        (self.work / "candidate").write_text(json.dumps({"services": {"api": {"environment": env}}}))

    def test_invalid_api_settings_block_probes_and_switch(self):
        path = self.probe_sandbox()
        for name, value in (
                ("ZZYL_CARE_GRACE_MINUTES", "0"),
                ("ZZYL_CARE_GRACE_MINUTES", "-1"),
                ("ZZYL_CARE_GRACE_MINUTES", "2147483648"),
                ("ZZYL_IOT_REPORT_TIMEOUT_MINUTES", "1_0"),
                ("ZZYL_ALERT_CLAIM_MINUTES", "-2147483649"),
                ("ZZYL_ALERT_HANDLE_MINUTES", "sample-private"),
                ("ZZYL_IOT_AMQP_ENABLED", "sample-private")):
            with self.subTest(setting=name):
                self.render_config(**{name: value})
                result = self.command("./deploy/deploy.sh", "activate", ZZYL_ENV_FILE=str(path))
                commands = self.calls.read_text()
                self.calls.unlink()
                self.assertNotEqual(0, result.returncode)
                self.assertNotIn("api web", commands)
                self.assertNotIn("exec -i", commands)
                self.assertIn(name, result.stderr)
                self.assertNotIn("sample", result.stdout + result.stderr + commands)

    def test_preflight_allows_disabled_timeouts_and_spring_boolean_forms(self):
        path = self.probe_sandbox()
        for enabled in ("true", " FALSE ", "On", "off", "yes", "NO", "1", "0"):
            with self.subTest(enabled=enabled):
                self.render_config(ZZYL_IOT_AMQP_ENABLED=enabled, ZZYL_IOT_REPORT_TIMEOUT_MINUTES="-2147483648",
                                   ZZYL_ALERT_CLAIM_MINUTES="0", ZZYL_ALERT_HANDLE_MINUTES="-1",
                                   ZZYL_CARE_GRACE_MINUTES="2147483647")
                result = self.command("./deploy/deploy.sh", "preflight", ZZYL_ENV_FILE=str(path))
                self.assertEqual(0, result.returncode, result.stderr)

    def test_misplaced_database_or_cache_stops_before_connection_or_switch(self):
        config = self.probe_sandbox()
        for service, expected, replaced in (
                ("mysql", "zzyl-deploy_mysql-data", "zzyl_mysql-data"),
                ("redis", "zzyl-deploy_redis-data", "zzyl_redis-data"),
                ("mysql", "zzyl-deploy_default", "zzyl_default"),
                ("redis", "zzyl-deploy_default", "zzyl-deploy_default zzyl_default"),
                ("mysql", "mysql 0", "mysql 1"),
                ("redis", "volume", "bind"),
                ("mysql", "zzyl-deploy mysql", "zzyl-deploy-verify mysql")):
            with self.subTest(service=service, replaced=replaced):
                site = self.work / (service + "-site")
                prior = site.read_text()
                site.write_text(prior.replace(expected, replaced))
                result = self.command("./deploy/deploy.sh", "activate", ZZYL_ENV_FILE=str(config))
                commands = self.calls.read_text()
                site.write_text(prior)
                self.calls.unlink()
                self.assertNotEqual(0, result.returncode)
                self.assertIn("隔离", result.stderr)
                self.assertNotIn("exec -i", commands)
                self.assertNotIn("--pull never", commands)

    def test_candidate_credentials_override_old_working_credentials(self):
        path = self.probe_sandbox()
        options = {"ZZYL_ENV_FILE": str(path), "MYSQL_PWD": "development", "REDISCLI_AUTH": "development"}
        result = self.command("./deploy/deploy.sh", "preflight", **options)
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertNotIn("sample", result.stdout + result.stderr + self.calls.read_text())
        for override in ({"db": "sample wrong"}, {"redis": "sample wrong"}, {"db": ""}, {"redis": None}):
            with self.subTest(override=override):
                self.render_config(**override)
                result = self.command("./deploy/deploy.sh", "activate", **options)
                self.assertNotEqual(0, result.returncode)
                self.assertNotIn("api web", self.calls.read_text())
                self.assertNotIn("sample", result.stdout + result.stderr + self.calls.read_text())
        self.render_config()
        (self.work / "auth-error").touch()
        result = self.command("./deploy/deploy.sh", "preflight", **options)
        self.assertNotEqual(0, result.returncode)
        self.assertNotIn("sample", result.stderr)

    def test_missing_service_or_invalid_config_blocks_all_probes(self):
        path = self.probe_sandbox()
        for issue in ("config", "container"):
            with self.subTest(issue=issue):
                if issue == "config":
                    (self.work / "candidate").write_text("sample broken")
                else:
                    self.render_config()
                    (self.work / "missing").touch()
                result = self.command("./deploy/deploy.sh", "activate", ZZYL_ENV_FILE=str(path))
                self.assertNotEqual(0, result.returncode)
                self.assertNotIn("sample", result.stderr + result.stdout)
                self.assertNotIn("exec ", self.calls.read_text())
                self.assertNotIn("api web", self.calls.read_text())

    def test_incompatible_schema_never_switches_application_images(self):
        path = self.probe_sandbox()
        (self.work / "schema").write_text("table:sys_config")
        result = self.command("./deploy/deploy.sh", "up", ZZYL_ENV_FILE=str(path))
        self.assertNotEqual(0, result.returncode)
        self.assertIn("28-alert-claim.sql", result.stderr)
        self.assertIn("-e MYSQL_PWD", self.calls.read_text())
        self.assertNotIn("api web", self.calls.read_text())

    def test_missing_rotation_unique_key_stops_before_switch(self):
        config = self.probe_sandbox()
        schema = self.work / "schema"
        key = "unique:care_rotation.uk_rotation_day(day_no,user_id)"
        schema.write_text(schema.read_text().replace(key, "index:care_rotation.uk_rotation_day(day_no,user_id)"))
        result = self.command("./deploy/deploy.sh", "activate", ZZYL_ENV_FILE=str(config))
        self.assertNotEqual(0, result.returncode)
        self.assertIn("44-care-rotation.sql", result.stderr)
        self.assertNotIn("--pull never", self.calls.read_text())

    def test_health_checks_include_websocket_denial_and_application_codes(self):
        config = self.work / "deployment"
        config.write_text("independent")
        (self.work / "node").symlink_to(shutil.which("node"))
        self.executable("docker", "echo '127.0.0.1:51088'")
        self.executable("curl", """
case "${!#}" in
  */login) echo '<div id="app">' ;;
  */captchaImage) echo "{\\"code\\":${CAPTCHA:-200}}" ;;
  */member/roomTypes*) echo '{"code":200,"data":[]}' ;;
  */cancelled-count) echo '{"code":401}'; printf 401 ;;
  */ws/alerts)
    [[ "$*" == *"Upgrade: websocket"* ]] || exit 1
    echo "$SOCKET_RESULT" ;;
  *) exit 2 ;;
esac
""")
        for ws, captcha, success in [("403", "200", True), ("200", "200", False), ("403", "500", False)]:
            result = self.command("./deploy/deploy.sh", "verify", ZZYL_ENV_FILE=str(config),
                                  SOCKET_RESULT=ws, CAPTCHA=captcha)
            self.assertEqual(success, result.returncode == 0, result.stderr)

    def test_versioned_build_records_revision_and_rejects_tag_reuse(self):
        target = self.work / "zzyl-admin/target"
        target.mkdir(parents=True)
        (target / "zzyl-admin.jar").write_text("synthetic")
        self.executable("jar", "echo BOOT-INF/classes/com/zzyl/RuoYiApplication.class")
        frontend = self.work.parent / "zzyl-vue3/dist"
        frontend.mkdir(parents=True)
        (frontend / "index.html").write_text('<script src="/static/js/app.js"></script>')
        for name in ("api.Dockerfile", "web.Dockerfile", "zzyl-vue.conf"):
            (self.work / "deploy" / name).touch()
        self.executable("docker", """
printf '%s\\n' "$*" >> called
if [[ $1 == build ]]; then
  case "$*" in
    *" -f api.Dockerfile "*) cat > api.tgz ;;
    *" -f web.Dockerfile "*) cat > web.tgz ;;
    *) exit 3 ;;
  esac
fi
if [[ "$*" == "image ls "* && -f occupied ]]; then echo occupied; fi
""")
        sha = "a" * 40
        options = {"ZZYL_RELEASE": sha + "-7", "ZZYL_SHA": sha}
        result = self.command("./deploy/deploy.sh", "images", **options)
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertEqual(2, self.calls.read_text().count("--label org.opencontainers.image.revision=" + sha))
        for service, expected in [
                ("api", {"api.Dockerfile", "zzyl-admin.jar"}),
                ("web", {"web.Dockerfile", "zzyl-vue.conf", "dist/index.html"})]:
            with tarfile.open(self.work / (service + ".tgz"), "r:gz") as archive:
                self.assertEqual(expected, {item.name for item in archive if item.isfile()})
        self.calls.unlink()
        (self.work / "occupied").touch()
        self.assertNotEqual(0, self.command("./deploy/deploy.sh", "images", **options).returncode)
        self.assertNotIn("build ", self.calls.read_text())

    def test_compare_approved_image_ids_before_and_after_switch(self):
        config = self.probe_sandbox("""
  "image inspect "*) cat image-id ;;
  *"ps -q"*) echo container ;;
  "container inspect "*) echo wrong ;;
""")
        image = "sha256:" + "b" * 64
        options = {"ZZYL_ENV_FILE": str(config), "ZZYL_API_ID": image, "ZZYL_WEB_ID": image,
                   "ZZYL_ORIGIN": "api missing\nweb missing"}
        for tag, switched in [("wrong", False), (image, True)]:
            (self.work / "image-id").write_text(tag)
            result = self.command("./deploy/deploy.sh", "activate", **options)
            self.assertNotEqual(0, result.returncode)
            self.assertEqual(switched, "--pull never" in self.calls.read_text(), result.stderr)
            self.assertIn("镜像", result.stderr)
            self.calls.unlink()

    def test_stopped_container_is_visible_and_changed_origin_blocks_final_switch(self):
        config = self.probe_sandbox("""
  *"ps -a -q api") printf '%064d\\n' 3 ;;
  "container inspect "*) printf '%064d sha256:%064d exited unhealthy\\n' 3 4 ;;
  "image inspect "*) printf 'sha256:%064d\\n' 5 ;;
""")
        options = {"ZZYL_ENV_FILE": str(config)}
        result = self.command("./deploy/deploy.sh", "snapshot", **options)
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn(f"api {3:064d} sha256:{4:064d} exited unhealthy\nweb missing", result.stdout)
        image = f"sha256:{5:064d}"
        result = self.command("./deploy/deploy.sh", "activate", **options, ZZYL_API_ID=image,
                              ZZYL_WEB_ID=image, ZZYL_ORIGIN="api missing\nweb missing")
        self.assertNotEqual(0, result.returncode)
        self.assertIn("审批", result.stderr)
        self.assertNotIn("--pull never", self.calls.read_text())
        for command in self.calls.read_text().splitlines():
            if command.startswith("compose "):
                self.assertIn("--project-name zzyl-deploy ", command)

    def test_ambiguous_container_ids_never_count_as_an_empty_site(self):
        config = self.probe_sandbox("""
  *"ps -a -q web") printf '%064d\\n' 1 2 ;;
""")
        result = self.command("./deploy/deploy.sh", "snapshot", ZZYL_ENV_FILE=str(config))
        self.assertNotEqual(0, result.returncode)
        self.assertIn("唯一", result.stderr)
        self.assertNotIn("inspect ", self.calls.read_text())
