"""使用 Compose 的空库清单做 CI 演练。部署阶段只读目标数据库。"""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
# 这些升级已合入建表脚本，或需要本机课程图片，不属于空库初始化。
OPTIONAL = {"21-member-phone-optional.sql", "22-care-catalog.sql", "23-check-in-invoice.sql"}
MOUNT = re.compile(r"^\s*- \./sql/([\w.-]+\.sql):/docker-entrypoint-initdb.d/(\d\d-[\w.-]+\.sql):ro\s*$")


def init_files(root=ROOT):
    mounts = []
    for line in (root / "compose.yaml").read_text().splitlines():
        match = MOUNT.fullmatch(line)
        if match:
            mounts.append((match[2], root / "sql" / match[1]))
    # MySQL 按挂载后的文件名执行，禁止漏挂新迁移或复用编号。
    paths = [path for _, path in sorted(mounts)]
    expected = {p for p in (root / "sql").glob("*.sql") if p.name not in OPTIONAL}
    if len({name[:2] for name, _ in mounts}) != len(mounts) or set(paths) != expected \
            or [p.name for p in paths[:2]] != ["ry_20240629.sql", "quartz.sql"] \
            or any(name != path.name for name, path in sorted(mounts)[2:]):
        raise ValueError("请核对 Compose 的初始化挂载、SQL 文件和唯一编号。")
    return paths


STRUCTURE = """
select table_name, column_name, column_type, is_nullable, extra from information_schema.columns
where table_schema=database() order by table_name, ordinal_position;
select table_name, index_name, seq_in_index, column_name, expression, non_unique
from information_schema.statistics where table_schema=database() order by table_name, index_name, seq_in_index;
"""

HISTORY = """
insert into family_member(open_id,name) values ('ci-old-member','模拟会员');
insert into reservation(member_id,cancel_time) values (last_insert_id(), now());
insert into alert_data(alert_rule_id,revision,alert_rule_name,period_at,alarm_time,device_id,binding_version,
    iot_id,device_name,product_key,product_name,function_id,function_name,access_location,location_type,
    physical_location_type,device_description,data_value,alert_reason,type,status,processing_result)
values(1,1,'模拟已完成报警',now(),now(),1,1,'ci-device','模拟设备','ci','模拟产品','ci','模拟指标',
    '模拟位置',0,1,'模拟设备','0','合成记录',1,1,'已处理');
"""


def exercise_migrations(run):
    """仅对 CI 当次创建的两个空库执行，旧库阶段只重放 26 起的增量。"""
    fresh, legacy = "zzyl", "zzyl_upgrade"
    for database in (fresh, legacy):
        if run(database, "select count(*) from information_schema.tables where table_schema=database()") != "0":
            raise ValueError("CI 数据库非空，拒绝执行任何初始化脚本。")
    files = init_files()
    boundary = next(i for i, p in enumerate(files) if p.name.startswith("26-"))
    for path in files:
        run(fresh, path.read_text())
    for path in files[:boundary]:
        run(legacy, path.read_text())
    run(legacy, HISTORY)
    expected = run(fresh, STRUCTURE)
    for _ in range(2):
        for path in files[boundary:]:
            run(legacy, path.read_text())
        if not expected or run(legacy, STRUCTURE) != expected:
            raise ValueError("旧库升级后的列或索引与新库不一致。")
        if run(legacy, """
            select (select count(*) from reservation r join family_member f on r.member_id=f.id
                    where f.open_id='ci-old-member' and r.cancel_time is not null and r.status is null)=1
               and (select count(*) from alert_data where iot_id='ci-device' and status=1
                    and claimed_by is null and claimed_at is null and processing_result='已处理')=1
        """) != "1":
            raise ValueError("升级后历史预约或报警状态发生变化。")
