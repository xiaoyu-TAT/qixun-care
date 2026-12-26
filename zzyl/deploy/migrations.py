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
    verify_schema(run(fresh, SCHEMA_QUERY))
    expected = run(fresh, STRUCTURE)
    for _ in range(2):
        for path in files[boundary:]:
            run(legacy, path.read_text())
        verify_schema(run(legacy, SCHEMA_QUERY))
        if not expected or run(legacy, STRUCTURE) != expected:
            raise ValueError("旧库升级后的列或索引与新库不一致。")
        if run(legacy, """
            select (select count(*) from reservation r join family_member f on r.member_id=f.id
                    where f.open_id='ci-old-member' and r.cancel_time is not null and r.status is null)=1
               and (select count(*) from alert_data where iot_id='ci-device' and status=1
                    and claimed_by is null and claimed_at is null and processing_result='已处理')=1
        """) != "1":
            raise ValueError("升级后历史预约或报警状态发生变化。")


# 仅输出元数据、权限名和调度入口。禁止在部署库中自动执行初始化或升级 SQL。
SCHEMA_QUERY = """
select concat('table:',lower(table_name)) from information_schema.tables where table_schema=database();
select concat('column:',lower(table_name),'.',lower(column_name))
from information_schema.columns where table_schema=database();
select concat('datetime:',lower(table_name),'.',lower(column_name))
from information_schema.columns where table_schema=database() and data_type='datetime'
    and table_name in ('check_in','check_in_config','contract','device');
select 'version:device.binding_version' from information_schema.columns
where table_schema=database() and table_name='device' and column_name='binding_version'
    and data_type='int' and is_nullable='NO' and column_default='1';
select concat('stored:device.',lower(column_name)) from information_schema.columns
where table_schema=database() and table_name='device' and data_type='bigint' and extra='STORED GENERATED'
    and generation_expression like '%physical_location_type%' and generation_expression like '%binding_location%';
select concat('foreign:device.',lower(column_name),'->',lower(referenced_table_name),'.',lower(referenced_column_name))
from information_schema.key_column_usage
where table_schema=database() and table_name='device' and referenced_table_schema=database();
select concat(if(non_unique=0,'unique:','index:'),lower(table_name),'.',lower(index_name),'(',
       group_concat(coalesce(lower(column_name), if(lower(expression) like '%report_check_in_id%',
           'report_check_in_id','?')) order by seq_in_index),')')
from information_schema.statistics where table_schema=database() group by table_name,index_name,non_unique;
select concat('device-time:', max(if(column_name='create_time', datetime_precision, null)), ':',
              max(if(column_name='create_time_precision',column_default,null)))
from information_schema.columns where table_schema=database() and table_name='device_data';
select 'phone:optional' from information_schema.columns where table_schema=database() and
    table_name='family_member' and column_name='phone' and is_nullable='YES';
select concat('permission:',perms) from sys_menu where perms like 'nursing:%';
select concat('job:',replace(trim(invoke_target),'()','')) from sys_job;
"""


def required_objects(files):
    # 新增表自动纳入。对已知的字段升级、并发约束和非建表迁移逐项确认。
    upgrades = {
        "08": {"column:check_in_config.invoice_image"},
        "11": {"datetime:" + table + "." + prefix + edge + "_date"
               for table, prefix in (("check_in", ""), ("check_in_config", "fee_"), ("contract", ""))
               for edge in ("start", "end")},
        "15": {"phone:optional"},
        "17": {"datetime:device.binding_time", "version:device.binding_version",
               "unique:device_data.uk_report(iot_id,service_id,function_id,alarm_time)"},
        "18": {marker for target in ("floor", "room", "bed", "elder")
               for marker in (f"stored:device.bound_{target}", f"foreign:device.bound_{target}->{target}.id")},
        "19": {"job:iotAlertTask.evaluate", "permission:nursing:alertData:handle"},
        "26": {"column:reservation." + name for name in ("elder_id", "visitor_name", "visit_time", "status")},
        "27": {"device-time:3:3", "column:alert_data.report_check_in_id",
               "unique:alert_data.uk_alert_period(alert_rule_id,revision,device_id,binding_version,"
               "elder_id,period_at,report_check_in_id)"},
        "28": {"column:alert_data.claimed_by", "column:alert_data.claimed_at"},
        "29": {"unique:alert_response.primary(alert_id)",
               "index:alert_response.ix_response_due(escalated_at,deadline_at)"},
        "30": {"unique:reservation_slot.uk_reservation_slot(visit_time,visit_type)",
               "index:reservation.idx_reservation_member_slot(member_id,slot_id,status)",
               "column:reservation_slot.revision", "column:reservation_slot.booked",
               "column:reservation.visit_type", "column:reservation.family_name",
               "column:reservation.check_in_id", "column:reservation.mobile_tail",
               "column:reservation.completed_by", "column:reservation.completed_at",
               "permission:nursing:reservation:list", "permission:nursing:reservation:edit",
               "permission:nursing:reservation:complete"},
        "31": {"unique:care_task.uk_care_slot(check_in_id,project_id,scheduled_at)",
               "unique:care_duty.primary(check_in_id,shift_no)", "unique:care_reminder.primary(task_id,kind)",
               "column:care_task.pending_to_id", "column:care_task.version", "column:care_transfer.operator_id"},
        "32": {"job:careTaskJob.run", "permission:nursing:care:list", "permission:nursing:care:execute",
               "permission:nursing:care:manage"},
        "33": {"unique:care_order.uk_care_order_request(member_id,request_id)",
               "unique:care_bill.uk_care_bill_order(order_id)", "column:care_bill.confirmed_at",
               "column:care_order.link_id", "column:care_order.service_note", "column:care_order.cancelled_by",
               "permission:nursing:order:list", "permission:nursing:order:complete", "permission:nursing:order:cancel"},
        "34": {"permission:nursing:insights:list", "permission:nursing:insights:summarize",
               "permission:nursing:insights:operations"},
        "36": {"permission:nursing:checkIn:sensitive"},
        "35": {"unique:alert_delivery.uk_delivery_notice(alert_id,user_id,notify_type)",
               "index:alert_delivery.ix_delivery_due(status,next_retry_at,id)",
               "column:alert_delivery.attempts", "column:alert_delivery.acknowledged_at",
               "job:alertDeliveryTask.dispatch", "permission:nursing:alertData:retry"},
    }
    table = re.compile(r"^\s*create\s+table\s+(?:if not exists )?[`]?([\w]+)", re.I | re.M)
    return {path.name: {"table:" + name.lower() for name in table.findall(path.read_text())}
            | upgrades.get(path.name[:2], set()) for path in files}


def verify_schema(output):
    present = set(output.splitlines())
    missing = [name for name, required in required_objects(init_files()).items() if required - present]
    if missing:
        raise ValueError("部署库与候选版本不兼容，请核对迁移和恢复预案：" + "、".join(missing))


if __name__ == "__main__":
    import sys
    if sys.argv[1:] == ["query"]:
        print(SCHEMA_QUERY)
    elif sys.argv[1:] == ["check"]:
        try:
            verify_schema(sys.stdin.read())
        except ValueError as error:
            sys.exit(str(error))
    else:
        sys.exit("用法：python3 deploy/migrations.py query|check")
