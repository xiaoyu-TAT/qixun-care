"""从运行中的 Dify 1.11.3 读取响应模型，生成可只读挂载的兼容文件。"""
import argparse
from pathlib import Path
import subprocess


def external_resources(source: str) -> str:
    # 外部知识库引用由消息元数据提供，不一定有独立的引用行和消息外键。
    original = "class RetrieverResource(ResponseModel):\n    id: str\n    message_id: str\n"
    updated = original.replace(": str\n", ": str | None = None\n")
    if updated in source:
        return source
    if source.count(original) != 1:
        raise ValueError("响应模型与 Dify 1.11.3 不符，请先检查是否仍需兼容处理。")
    return source.replace(original, updated)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("container", help="当前 Dify API 容器名称")
    parser.add_argument("output", type=Path, help="本机私有目录下的 message_fields.py")
    args = parser.parse_args()
    source = subprocess.check_output(
        ["docker", "exec", args.container, "cat", "/app/api/fields/message_fields.py"],
        text=True,
    )
    result = external_resources(source)
    compile(result, args.output, "exec")
    with args.output.open("x", encoding="utf-8") as target:
        target.write(result)


if __name__ == "__main__":
    main()
