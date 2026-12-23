#!/usr/bin/env python3
"""将课程小程序准备到本机 .local 目录，不运行压缩包中的代码。"""

import argparse
import json
import os
import re
import stat
from pathlib import Path
from tempfile import TemporaryDirectory
from zipfile import BadZipFile, ZipFile

LOCAL = Path(__file__).resolve().parents[1] / ".local"
URLS = ("http://127.0.0.1:18080/member", "http://127.0.0.1:8081/member")
MAX_BYTES = 64 * 1024 * 1024


def extract(archive: Path, stage: Path) -> None:
    """只接受 mp-weixin 下的普通文件和目录，先检查整个清单再解压。"""
    if archive.suffix.lower() != ".zip" or not archive.is_file():
        raise ValueError("请指定课程 mp-weixin.zip 文件")
    if archive.stat().st_size > MAX_BYTES:
        raise ValueError("压缩包超过 64 MiB")
    with ZipFile(archive) as package:
        entries = package.infolist()
        if len(entries) > 4096 or sum(item.file_size for item in entries) > MAX_BYTES:
            raise ValueError("压缩包中的文件过多或解压后超过 64 MiB")
        seen: set[str] = set()
        for item in entries:
            name = item.orig_filename
            parts = name.removesuffix("/").split("/")
            key = "/".join(parts).casefold()
            kind = stat.S_IFMT(item.external_attr >> 16)
            if (
                not name.startswith("mp-weixin/")
                or any(part in ("", ".", "..") for part in parts)
                or any(char in name for char in ("\\", ":", "\0"))
                or key in seen
                or item.flag_bits & 1
                or kind not in (0, stat.S_IFDIR if item.is_dir() else stat.S_IFREG)
            ):
                raise ValueError("压缩包包含异常路径、重复文件、加密或特殊文件")
            seen.add(key)
        package.extractall(stage)


def configure(root: Path, base_url: str) -> None:
    """只替换服务地址和公开的 AppID，保留课程文件的换行与格式。"""
    app_id = os.environ.get("ZZYL_WECHAT_APP_ID", "").strip() or "touristappid"
    if app_id != "touristappid" and not re.fullmatch(r"wx[0-9A-Za-z]{16}", app_id):
        raise ValueError("请检查环境变量 ZZYL_WECHAT_APP_ID 的格式")
    project = root / "project.config.json"
    env = root / "utils/env.js"
    app = json.loads((root / "app.json").read_bytes())
    config = project.read_bytes()
    settings = json.loads(config)
    required = ("pages/index/index", "pages/login/index")
    if (
        not isinstance(settings, dict)
        or settings.get("compileType") != "miniprogram"
        or not isinstance(app, dict)
        or not isinstance(app.get("pages"), list)
        or not all(page in app["pages"] for page in required)
        or not all((root / f"{page}.js").is_file() for page in (*required, "app"))
    ):
        raise ValueError("未找到课程小程序的项目配置、首页或登录页")
    config, ids = re.subn(
        rb'("appid"\s*:\s*)"[^"]*"', rb'\g<1>"' + app_id.encode() + b'"', config
    )
    script, urls = re.subn(
        rb'(?m)^(const baseUrl\s*=\s*)"[^"]*";',
        rb'\g<1>"' + base_url.encode() + b'";',
        env.read_bytes(),
    )
    if ids != 1 or urls != 1 or json.loads(config).get("appid") != app_id:
        raise ValueError("无法定位唯一的 appid 或 baseUrl，请核对课程包版本")
    project.write_bytes(config)
    env.write_bytes(script)


def main() -> None:
    """临时目录校验通过后再发布到固定位置，拒绝覆盖本地修改。"""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path, help="课程 mp-weixin.zip 文件路径")
    parser.add_argument("--base-url", choices=URLS, default=URLS[0])
    args = parser.parse_args()
    target = LOCAL / "mp-weixin"
    if LOCAL.is_symlink() or target.is_symlink() or target.exists():
        parser.error("目标目录已存在或路径包含符号链接，请检查 .local/mp-weixin")
    try:
        LOCAL.mkdir(mode=0o700, exist_ok=True)
        with TemporaryDirectory(dir=LOCAL) as folder:
            stage = Path(folder)
            extract(args.archive.expanduser(), stage)
            root = stage / "mp-weixin"
            configure(root, args.base_url)
            root.rename(target)
    except (OSError, BadZipFile, ValueError, RuntimeError) as exc:
        parser.error(str(exc))
    print(f"请用微信开发者工具导入 {target}")
    print(f"小程序将连接 {args.base_url}")


if __name__ == "__main__":
    main()
