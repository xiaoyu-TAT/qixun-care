"""为专用 Jenkins 节点记录镜像与审批范围，只允许回退到已验证的历史发布。"""
import fcntl
import hashlib
import http.client
import json
import os
import re
import subprocess
import sys
import tempfile
from datetime import datetime, timezone
from pathlib import Path

from ci_gate import REPOSITORY, check_checkout, verify
from migrations import ROOT, init_files

ARTIFACTS = ROOT / "target/delivery"


def layout():
    """回退复用当前部署脚本，要求其 Compose 配置和 SQL 与原版本一致。"""
    digest = hashlib.sha256()
    for path in [ROOT / "compose.yaml", ROOT / "deploy/compose.yaml", *init_files()]:
        digest.update(path.relative_to(ROOT).as_posix().encode() + b"\0")
        digest.update(hashlib.sha256(path.read_bytes()).digest())
    return digest.hexdigest()


def local_env():
    return {key: os.environ[key] for key in ("PATH", "HOME")}


def image_ids(version, sha):
    images = {}
    for service in ("api", "web"):
        info = subprocess.check_output([
            "docker", "image", "inspect", "--format",
            '{{.Id}} {{index .Config.Labels "org.opencontainers.image.revision"}}',
            f"zzyl-{service}:{version}",
        ], env=local_env(), text=True)
        image, revision = info.strip().split()
        if not re.fullmatch(r"sha256:[a-f0-9]{64}", image) or revision != sha:
            raise ValueError("镜像提交号或标识不符，请核对本机镜像。")
        images[service] = image
    return images


def candidate(action, version, ledger):
    if not re.fullmatch(r"[a-f0-9]{40}-[1-9][0-9]*", version):
        raise ValueError("请使用完整提交号和原构建号指定版本。")
    sha, build = version.split("-")
    previous = None
    if action == "ROLLBACK":
        previous = json.loads((ledger / (version + ".json")).read_text())
        ci = previous["candidate"]["ci"]
    else:
        if sha != os.environ["ZZYL_CHECKOUT"] or build != os.environ["BUILD_NUMBER"]:
            raise ValueError("提交号或构建号与当前检出不一致。")
        if ledger and (ledger / (version + ".json")).exists():
            raise ValueError("该版本已发布，请核对构建号。")
        ci = os.environ["ZZYL_CI"]
    if not re.fullmatch(r"[1-9][0-9]*\.[1-9][0-9]*", ci):
        raise ValueError("缺少有效 CI 编号和轮次。")
    actual = {"repository": REPOSITORY, "version": version, "sha": sha, "ci": ci,
              "layout": layout(), "images": image_ids(version, sha)}
    if previous is not None and (previous["status"] != "success" or previous["action"] != "DEPLOY"
                                 or previous["candidate"] != actual):
        raise ValueError("原发布记录、镜像或数据库迁移与当前部署要求不符，请人工评估恢复方案。")
    return actual


def save(path, data):
    with tempfile.NamedTemporaryFile("w", dir=path.parent, delete=False) as handle:
        json.dump(data, handle, sort_keys=True, indent=2)
        handle.write("\n")
    os.replace(handle.name, path)


def run_deploy(stage, env):
    subprocess.run(["./deploy/deploy.sh", stage], cwd=ROOT, env=env, stdout=sys.stderr, check=True)


def run(stage):
    action, version = os.environ["ZZYL_ACTION"], os.environ["ZZYL_RELEASE"]
    if action not in {"BUILD", "DEPLOY", "ROLLBACK"} or (action == "BUILD" and stage != "prepare"):
        raise ValueError("本次操作不允许切换服务。")
    check_checkout(os.environ["ZZYL_CHECKOUT"])
    ledger = None
    if action != "BUILD":
        ledger = Path(os.environ["ZZYL_RELEASE_DIR"])
        if (not ledger.is_absolute() or not ledger.is_dir() or ledger.stat().st_mode & 0o077
                or ledger.resolve().is_relative_to(Path(os.environ["WORKSPACE"]).resolve())):
            raise ValueError("请在工作区外准备仅限部署用户访问的独立发布目录。")
    manifest = candidate(action, version, ledger)
    path = ARTIFACTS / "candidate.json"
    if stage == "prepare":
        ARTIFACTS.mkdir(parents=True, exist_ok=True)
        save(path, manifest)
        return
    if stage not in {"preflight", "activate"} or json.loads(path.read_text()) != manifest:
        raise ValueError("候选清单或镜像已变更，请重新构建。")

    config = Path(os.environ["ZZYL_ENV_FILE"])
    if not config.is_absolute() or not config.is_file():
        raise ValueError("缺少独立部署配置，请检查 Jenkins 的文件凭据。")
    env = dict(local_env(), ZZYL_ENV_FILE=str(config), ZZYL_RELEASE=version,
               ZZYL_API_ID=manifest["images"]["api"], ZZYL_WEB_ID=manifest["images"]["web"])
    if os.environ.get("ZZYL_WEB_PORT"):
        env["ZZYL_WEB_PORT"] = os.environ["ZZYL_WEB_PORT"]
    with (ledger / ".lock").open("a") as lock:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        active = ledger / "current.json"
        current = json.loads(active.read_text())["candidate"]["version"] if active.exists() else None
        # 审批仅对同一配置、镜像和切换起点生效，不在归档中存储配置内容或摘要。
        plan = [action, os.environ["BUILD_NUMBER"], os.environ["ZZYL_CHECKOUT"], manifest, current,
                env.get("ZZYL_WEB_PORT"), hashlib.sha256(config.read_bytes()).hexdigest()]
        digest = hashlib.sha256(json.dumps(plan, sort_keys=True).encode()).hexdigest()
        if stage == "activate" and (not os.environ.get("ZZYL_APPROVED_BY", "").strip()
                                    or digest != os.environ.get("ZZYL_PLAN")):
            raise ValueError("尚未审批或审批内容已变化，请重新核对。")
        verify(manifest["sha"], manifest["ci"], historical=action == "ROLLBACK")
        if stage == "preflight":
            run_deploy(stage, env)
            return digest
        result = {"candidate": manifest, "action": action, "previous": current,
                  "build": os.environ["BUILD_NUMBER"], "status": "failure"}
        try:
            run_deploy(stage, env)
            result["status"] = "success"
        finally:
            result["finished"] = datetime.now(timezone.utc).isoformat()
            save(ARTIFACTS / "result.json", result)
        if action == "DEPLOY":
            save(ledger / (version + ".json"), result)
        save(active, result)


if __name__ == "__main__":
    try:
        value = run(sys.argv[1])
        if value:
            print(value)
    except ValueError as error:
        sys.exit(str(error))
    except (OSError, http.client.HTTPException, KeyError, AttributeError, TypeError, IndexError,
            subprocess.CalledProcessError):
        sys.exit("未完成版本核验或服务切换，请核对 CI、发布记录、节点配置与容器状态。")
