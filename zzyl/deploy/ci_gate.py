"""只接收当前 main 上 CI 全部通过的 push。审批前后复核同一轮运行。"""
import argparse
import http.client
import json
import os
import re
import subprocess
import sys
from pathlib import Path

REPOSITORY = "xiaoyu-TAT/qixun-care"
WORKFLOW = ".github/workflows/ci.yml"
REQUIREMENTS = {"Backend Tests & Build", "Database Integration", "Frontend Tests & Build",
                "WeChat Mini Program", "AI & IoT Tests"}


def github(path):
    headers = {"Accept": "application/vnd.github+json", "User-Agent": "Qixun-Jenkins",
               "X-GitHub-Api-Version": "2026-03-10"}
    transport = os.environ.get("ZZYL_GITHUB_TRANSPORT", "https")
    if transport == "gh":
        if os.environ.get("ZZYL_GITHUB_TOKEN"):
            raise ValueError("请只选择一种 GitHub 只读访问方式。")
        # 仅由专用节点上的客户端处理认证。查询范围、请求方法和全部 CI 校验与直连一致。
        args = ["gh", "api", "--hostname", "github.com", "--method", "GET"]
        for key, value in headers.items():
            args.extend(["-H", f"{key}: {value}"])
        args.append(f"repos/{REPOSITORY}/{path}")
        env = {key: os.environ[key] for key in ("PATH", "HOME", "GH_CONFIG_DIR") if key in os.environ}
        env["GH_PROMPT_DISABLED"] = "1"
        try:
            result = subprocess.run(args, env=env, text=True, capture_output=True, timeout=30)
        except (OSError, subprocess.TimeoutExpired):
            raise ValueError("GitHub CLI 不可用，请核对专用节点和网络。") from None
        if result.returncode:
            raise ValueError("GitHub CLI 查询失败，请核对只读访问权限和请求额度。")
        return json.loads(result.stdout)
    if transport != "https":
        raise ValueError("请将 GitHub 读取方式设置为 https 或 gh。")
    if os.environ.get("ZZYL_GITHUB_TOKEN"):
        headers["Authorization"] = "Bearer " + os.environ["ZZYL_GITHUB_TOKEN"]
    connection = http.client.HTTPSConnection("api.github.com", timeout=20)
    try:
        connection.request("GET", f"/repos/{REPOSITORY}/{path}", headers=headers)
        response = connection.getresponse()
        if response.status != 200:
            raise ValueError("无法核验 GitHub Actions，请检查只读授权、服务状态和请求额度。")
        return json.load(response)
    finally:
        connection.close()


def successful(item, sha):
    return item.get("head_sha") == sha and item.get("status") == "completed" and item.get("conclusion") == "success"


def positive(value):
    return type(value) is int and value > 0


def verify(sha, approved=None, fetch=github, *, historical=False):
    def check_head():
        head = fetch("git/ref/heads/main")["object"]
        if head.get("type") != "commit" or head.get("sha") != sha:
            raise ValueError("候选提交与当前 main 不一致，请重新构建。")

    if not re.fullmatch("[0-9a-f]{40}", sha):
        raise ValueError("请指定小写的完整提交号。")
    if historical:
        if not approved or not re.fullmatch(r"[1-9]\d*\.[1-9]\d*", approved):
            raise ValueError("回退需要原发布记录中的 CI 编号与轮次。")
    else:
        check_head()
    workflow = fetch("actions/workflows/ci.yml")
    workflow_id = workflow.get("id")
    if not positive(workflow_id) or workflow.get("state") != "active" or workflow.get("path") != WORKFLOW:
        raise ValueError("指定的 CI 工作流未启用或路径不符。")

    def selected_run():
        if historical:
            number, retry = approved.split(".")
            run = fetch(f"actions/runs/{number}/attempts/{retry}")
        else:
            # 不能用 status=success 过滤，否则本次失败会被之前的成功掩盖。
            query = f"branch=main&event=push&head_sha={sha}&per_page=1"
            runs = fetch(f"actions/workflows/{workflow_id}/runs?{query}")["workflow_runs"]
            if not runs:
                raise ValueError("当前 main 尚无对应的 CI 推送记录。")
            run = runs[0]
        if (run.get("event") != "push" or run.get("head_branch") != "main"
                or run.get("path") != WORKFLOW or run.get("workflow_id") != workflow_id
                or any((run.get(key) or {}).get("full_name") != REPOSITORY for key in ("repository", "head_repository"))
                or not positive(run.get("id")) or not positive(run.get("run_attempt")) or not successful(run, sha)):
            raise ValueError("CI 来源或最新运行结果不符合发布条件。")
        return run["id"], run["run_attempt"]

    run_id, attempt = selected_run()
    identity = f"{run_id}.{attempt}"
    if approved is not None and identity != approved:
        raise ValueError("CI 运行或重试轮次发生变化，请重新构建和审批。")
    page = fetch(f"actions/runs/{run_id}/attempts/{attempt}/jobs?per_page=100")
    jobs = page["jobs"]
    if (page["total_count"] != len(jobs) or len(jobs) != len(REQUIREMENTS)
            or {job.get("name") for job in jobs} != REQUIREMENTS
            or any(job.get("run_id") != run_id or not successful(job, sha) for job in jobs)):
        raise ValueError("必要检查有缺失、重复、失败或跳过，请核对本次 CI 的所有任务。")
    if not historical:
        if selected_run() != (run_id, attempt):
            raise ValueError("核验期间 CI 已发生变化，请重新构建。")
        check_head()
    return identity


def check_checkout(sha):
    root = Path(__file__).resolve().parents[2]
    head = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=root, text=True).strip()
    if sha != head or subprocess.call(["git", "diff", "--quiet", "HEAD", "--"], cwd=root) != 0:
        sys.exit("检出版本与候选提交不一致或已跟踪文件有改动。")


def main():
    args = argparse.ArgumentParser()
    args.add_argument("sha")
    args.add_argument("approved", nargs="?")
    params = args.parse_args()
    check_checkout(params.sha)
    try:
        print(verify(params.sha, params.approved))
    except (OSError, http.client.HTTPException, ValueError, KeyError, AttributeError, TypeError, IndexError):
        sys.exit("未能核实当前 main、工作流和全部必要检查，请检查 CI 运行记录和只读授权。")


if __name__ == "__main__":
    main()
