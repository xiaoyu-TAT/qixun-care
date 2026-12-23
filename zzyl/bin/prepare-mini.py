#!/usr/bin/env python3
"""用公开模板补齐小程序本机配置，并从 Picture 导入可选的院区照片。"""

import argparse
import json
import os
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2] / "zzyl-mp-weixin"
URLS = ("http://127.0.0.1:18080/member", "http://127.0.0.1:8081/member")
SCENES = {"谈心": "conversation", "整体床铺": "housekeeping", "复建运动": "walking"}


def prepare_scenes() -> None:
    """只复制院区介绍用的三张场景图，保留已有本机图片。"""
    source = ROOT.parent / "Picture" / "09_素材" / "素材图片（执行记录+身份证+发票）" / "执行记录"
    folder = ROOT / "subPages/introduce/photos"
    if not source.is_dir():
        print("未找到 Picture 中的照护场景图，保留现有院区介绍。")
        return
    folder.mkdir(exist_ok=True)
    for name, filename in SCENES.items():
        photo = source / f"执行-{name}@4x.jpg"
        target = folder / f"{filename}.jpg"
        if photo.is_file() and not target.exists():
            with target.open("xb") as output:
                output.write(photo.read_bytes())
            print(f"已导入 {target.relative_to(ROOT)}")


def create_local(target: Path, content: str) -> None:
    """开发者工具可能已经写入个人配置，只允许新建。"""
    try:
        with target.open("x", encoding="utf-8") as output:
            output.write(content)
    except FileExistsError:
        print(f"保留已有配置 {target.relative_to(ROOT)}")
    else:
        print(f"已生成 {target.relative_to(ROOT)}")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-url", choices=URLS, default=URLS[0], help="仅在首次生成 utils/env.js 时生效")
    args = parser.parse_args()
    project = ROOT / "project.config.json"
    env = ROOT / "utils/env.js"
    if ROOT.is_symlink() or (ROOT / "utils").is_symlink() or not (ROOT / "app.json").is_file():
        parser.error("请检查仓库根目录下的 zzyl-mp-weixin 项目和 utils 目录")
    for target in (project, env):
        if target.is_symlink() or (target.exists() and not target.is_file()):
            parser.error(f"配置文件路径异常 {target.relative_to(ROOT)}")
    try:
        settings = json.loads((ROOT / "project.config.example.json").read_bytes())
        script = (ROOT / "utils/env.example.js").read_text(encoding="utf-8")
        if settings.get("compileType") != "miniprogram" or script.count(URLS[0]) != 1:
            parser.error("请检查小程序项目配置和接口地址模板")
        if not project.exists():
            app_id = os.environ.get("ZZYL_WECHAT_APP_ID", "").strip() or "touristappid"
            if app_id != "touristappid" and not re.fullmatch(r"wx[0-9A-Za-z]{16}", app_id):
                parser.error("请检查环境变量 ZZYL_WECHAT_APP_ID 的格式")
            settings["appid"] = app_id
        create_local(project, json.dumps(settings, ensure_ascii=False, indent=2) + "\n")
        create_local(env, script.replace(URLS[0], args.base_url))
        prepare_scenes()
    except (OSError, ValueError) as exc:
        parser.error(str(exc))
    print(f"请用微信开发者工具导入 {ROOT}")


if __name__ == "__main__":
    main()
