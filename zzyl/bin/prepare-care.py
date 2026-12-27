#!/usr/bin/env python3
"""归档 Picture 原图，并将可在本机执行的增量 SQL 写到标准输出。"""

import argparse
import hashlib
import os
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT.parent / "Picture" / "09_素材"
DOCUMENTS = SOURCE / "素材图片（执行记录+身份证+发票）"
OUTPUT = Path(os.getenv("ZZYL_ATTACH_DIR") or ROOT / ".local/attachments")
FILES = {
    "room-type": ("房型图片", "普通单人间 双人间 三人间 四人间 特护房 豪华单人间 豪华双人间 豪华三人间 单人套房 双人套房"),
    "nursing-project": ("服务项目图片", "洗脸 助餐 整体床铺 洗头 洗脚 助浴 修剪指甲 衣物清洁 谈心 复建运动 翻身拍背 公共空间清洁"),
}


def archive(target: Path, content: bytes) -> None:
    target.parent.mkdir(parents=True, exist_ok=True)
    if not target.exists():
        with target.open("xb") as dest:
            dest.write(content)
    if target.read_bytes() != content:
        raise SystemExit(f"{target.name} 与已归档文件不一致，请核对附件目录。")


def store(category: str, path: Path) -> str:
    if not path.is_file():
        raise SystemExit(f"请补齐 {path.name} 后重试。")
    content = path.read_bytes()
    header = {".png": b"\x89PNG\r\n\x1a\n", ".jpg": b"\xff\xd8\xff"}[path.suffix]
    if not content.startswith(header):
        raise SystemExit(f"请核对 {path.name} 的图片格式。")
    # 固定素材批次和内容标识，重复执行不会在每个月都复制一份原图。
    key = f"{category}/2026/12/{hashlib.sha256(content).hexdigest()[:32]}{path.suffix}"
    archive(OUTPUT / key, content)
    return key


def prepare() -> str:
    values = []
    for category, (folder, names) in FILES.items():
        sources = {path.stem.removesuffix("@2x").strip(): path for path in (SOURCE / folder).glob("*@2x.png")}
        for name in names.split():
            if name not in sources:
                raise SystemExit(f"请在 {folder} 补齐 {name}@2x.png 后重试。")
            key = store(category, sources[name])
            if category == "nursing-project":
                scene = DOCUMENTS / "执行记录" / f"执行-{name}@4x.jpg"
                if scene.is_file():
                    detail = scene.read_bytes()
                    if not detail.startswith(b"\xff\xd8\xff"):
                        raise SystemExit(f"请核对 {scene.name} 的 JPEG 文件格式。")
                    archive((OUTPUT / key).with_suffix(".jpg"), detail)
            values.append(f"('{name}','/common/attachments/local/{key}')")

    # 22 会从临时表中剔除已有计划。只在本次导入的事务里修正剩余计划。
    seed = (ROOT / "sql/22-care-catalog.sql").read_text(encoding="utf-8").rstrip()
    repair = (ROOT / "sql/43-care-plan-times.sql").read_text(encoding="utf-8")
    marker = "-- 导入时限定本批新增计划"
    if not seed.endswith("COMMIT;") or repair.count(marker) != 1:
        raise SystemExit("请核对护理目录的事务边界和时点修正范围。")
    repair = repair.replace(marker, "JOIN care_plan added ON added.seq = p.sort_no AND added.name = p.plan_name")
    sql = seed[:-len("COMMIT;")] + repair + "\nCOMMIT;\n"
    return (
        "SET NAMES utf8mb4;\n"
        "CREATE TEMPORARY TABLE care_image (asset VARCHAR(50) PRIMARY KEY, path VARCHAR(255) NOT NULL) "
        "DEFAULT CHARSET=utf8mb4;\n"
        "INSERT INTO care_image VALUES\n" + ",\n".join(values) + ";\n" + sql
    )


def prepare_documents(mapping: Path) -> str:
    if not mapping.is_file():
        raise SystemExit("请指定本机素材与合同编号的对应文件。")
    contracts = {}
    for line, row in enumerate(mapping.read_text(encoding="utf-8").splitlines(), 1):
        if not row.strip():
            continue
        match = re.fullmatch(r"([1-9][0-9]*)\s+(HT[0-9]{18})", row.strip())
        if not match:
            raise SystemExit(f"请检查第 {line} 行的素材序号和合同编号。")
        index, number = match.groups()
        if index in contracts or number in contracts.values():
            raise SystemExit(f"第 {line} 行的素材序号或合同编号重复，请核对。")
        contracts[index] = number
    if not contracts:
        raise SystemExit("请先填写本机素材与合同编号的对应关系。")

    # 素材包中带序号的“背面”实际是人像面，无序号的“正面”是共用国徽面。
    prefix = "/common/attachments/local/"
    emblem = store("identity", DOCUMENTS / "身份证/身份证正面@2x.jpg")
    values = []
    for index, number in contracts.items():
        portrait = store("identity", DOCUMENTS / f"身份证/身份证背面{index}@2x.jpg")
        bill = DOCUMENTS / f"发票/票据详情{index}.png"
        invoice = f"'{prefix}{store('invoice', bill)}'" if bill.is_file() else "NULL"
        values.append(f"('{number}','{prefix}{portrait}',{invoice})")
    rows = ",\n".join(values)
    return f"""SET NAMES utf8mb4;
CREATE TEMPORARY TABLE care_document (
    contract_no VARCHAR(50) PRIMARY KEY, portrait VARCHAR(255) NOT NULL, invoice VARCHAR(255)
) DEFAULT CHARSET=utf8mb4;
INSERT INTO care_document VALUES
{rows};
UPDATE contract k JOIN care_document d ON d.contract_no=k.contract_number
JOIN check_in i ON i.id=k.check_in_id AND i.elder_id=k.elder_id
JOIN elder e ON e.id=i.elder_id JOIN check_in_config c ON c.check_in_id=i.id
SET e.id_card_portrait_img=COALESCE(NULLIF(e.id_card_portrait_img,''),d.portrait),
    e.id_card_national_emblem_img=COALESCE(NULLIF(e.id_card_national_emblem_img,''),'{prefix}{emblem}'),
    c.invoice_image=COALESCE(NULLIF(c.invoice_image,''),d.invoice)
WHERE i.status=0 AND k.status=1;"""


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check-in", type=Path, help="仅导入入住附件，每行填写素材序号和对应的开发库合同编号")
    args = parser.parse_args()
    print(prepare_documents(args.check_in) if args.check_in else prepare())
