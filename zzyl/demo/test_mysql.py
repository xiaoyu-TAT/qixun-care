"""使用一次性的本地 MySQL 数据目录。无需已有数据库、应用凭据或 Docker。"""
import os
import secrets
import shutil
import socket
import subprocess
import sys
import tempfile
import time
from pathlib import Path

DEMO = Path(__file__).resolve().parent
sys.path.insert(0, str(DEMO.parent / "deploy"))
from migrations import init_files


def exercise(sql, env):
    def invoke(action, *flags, expected=(0,)):
        result = subprocess.run(["./run.sh", action, *flags], cwd=DEMO, env=env,
                                stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True, timeout=90)
        if result.returncode not in expected:
            raise AssertionError(action + " 返回状态不符")
        return result.stdout

    def check(query, expected):
        if sql(query) != str(expected):
            raise AssertionError("未满足演示样例约束")

    # 空业务库，第一次不暴露管理员收件关系。
    invoke("apply")
    report = invoke("verify")
    if "在住 72" not in report or "已完成报警 36" not in report:
        raise AssertionError("缺少业务汇总")
    invoke("apply", "--admin-history", expected=(3, 4))
    check("select count(*) from elder", 81)
    check("select count(*) from check_in where status=0", 72)
    check("select count(*) from sys_user where create_by='qx.demo.v1' and status='1' and password=''", 6)
    check("select count(*) from alert_recipient where user_id=1", 0)
    check("select count(*) from alert_delivery", 0)
    check("select count(*) from alert_data where not (owner_id <=> claimed_by) or duty_version<>0 "
          "or handover_to is not null or follow_due_at is not null or followed_at is not null", 0)
    check("select count(*) from care_order where started_by is not null or started_at is not null "
          "or aborted_by is not null or aborted_at is not null or abort_reason is not null "
          "or rating is not null or review_note is not null or reviewed_at is not null", 0)
    check("select count(*) from care_order where status=1 and "
          "(completed_by is null or completed_at is null or service_note is null)", 0)
    check("select count(*) from reservation_slot s where s.booked <> "
          "(select count(*) from reservation r where r.slot_id=s.id and r.status<>2)", 0)
    check("select count(*) from care_bill b join care_order o on o.id=b.order_id "
          "where o.status<>1 or o.amount<>b.amount", 0)
    check("select count(*) from care_task t join check_in c on c.id=t.check_in_id "
          "where t.scheduled_at not between c.start_date and c.end_date", 0)
    check("select count(*) from check_in c join elder e on e.id=c.elder_id and e.status=1 and e.bed_id=c.bed_id "
          "join bed b on b.id=c.bed_id and b.bed_status=1 join contract k on k.check_in_id=c.id and k.status=1 "
          "where c.status=0 and now() between c.start_date and c.end_date and now() between k.start_date and k.end_date", 72)
    check("select count(*) from care_task t left join care_reminder r on r.task_id=t.id and r.kind=2 "
          "where t.status=0 and r.task_id is null", 0)
    check("select count(*) from check_in_config c join nursing_level l on l.id=c.nursing_level_id "
          "join nursing_plan p on p.id=l.plan_id where l.status=1 and p.status=1", 0)
    check("select count(*) from device where product_name='模拟智能手表' and managed=0 "
          "and product_key='qx-demo-band' and iot_id like 'qx.demo.v1.band%'", 18)
    marker = sql("select remark from floor limit 1")
    if not marker.startswith("栖巡合成样例 v2 · "):
        raise AssertionError("新批次未使用升级后的核验范围")
    invoke("apply")
    check("select remark from floor limit 1", marker)
    check("select count(*) from elder", 81)
    print("空库、关联一致性及重复导入通过", flush=True)

    # 必须由批次保护主动阻止，不能靠执行删除时的外键报错。
    def protected():
        invoke("verify", expected=(3,))
        invoke("cleanup", expected=(3,))
        check("select remark from floor limit 1", marker)
        check("select count(*) from elder", 81)

    sql("insert into stay_change(check_in_id,revision,action_type,operator_name,old_bed_number,old_bed_fee) "
        "select id,1,'MOVE','fixture',bed_number,100 from check_in limit 1")
    protected()
    check("select count(*) from stay_change", 1)
    sql("delete from stay_change where operator_name='fixture'")
    sql("insert into alert_duty_event(alert_id,action_type) select id,'FOLLOW' from alert_data limit 1")
    protected()
    check("select count(*) from alert_duty_event", 1)
    sql("delete from alert_duty_event where action_type='FOLLOW'")

    # 非演示报警仅通过新负责人或交班事件关联样例员工。
    sql("insert into alert_data(alert_rule_id,revision,alert_rule_name,period_at,alarm_time,device_id,"
        "binding_version,iot_id,device_name,product_key,product_name,function_id,function_name,access_location,"
        "location_type,physical_location_type,device_description,data_value,alert_reason,type,status,owner_id) "
        "select 0,1,'外部合成报警',now(),now(),0,1,'fixture','模拟设备','fixture','模拟产品','test','指标',"
        "'演示位置',0,1,'模拟设备','0','合成记录',1,2,user_id from sys_user where create_by='qx.demo.v1' limit 1")
    protected()
    sql("update alert_data set owner_id=null where iot_id='fixture'")
    invoke("verify")
    sql("insert into alert_duty_event(alert_id,action_type,to_id) "
        "select a.id,'OFFER',u.user_id from alert_data a cross join sys_user u "
        "where a.iot_id='fixture' and u.create_by='qx.demo.v1' limit 1")
    protected()
    sql("delete from alert_duty_event where action_type='OFFER'")

    # 订单评价和外部家属的新关联都要保留，恢复合成测试现场后才可继续。
    sql("update care_order set rating=4,reviewed_at=now() where status=1 limit 1")
    protected()
    check("select count(*) from care_order where rating=4", 1)
    sql("update care_order set rating=null,reviewed_at=null where rating=4")
    sql("insert into family_member(open_id,name) values('fixture-family','外部合成家属');"
        "insert into family_watch_link(member_id,check_in_id,remark) "
        "select last_insert_id(),id,'合成关系' from check_in limit 1")
    protected()
    check("select count(*) from family_watch_link where remark='合成关系'", 1)
    sql("delete from family_watch_link where remark='合成关系'")
    invoke("verify")
    print("入住变更、值班记录、员工引用、订单评价和家属关联保护通过", flush=True)

    # 通过更新非标记字段、增加没有外键约束的引用，验证两种情况都不能自动清理。
    sql("update floor set code=72, update_time=update_time where code=71")
    invoke("apply", expected=(3, 4))
    invoke("cleanup", expected=(3, 4))
    check("select count(*) from floor where code=72", 2)
    sql("update floor set code=71, update_time=update_time where name='桂园一层（演）'")
    sql("insert into care_task (check_in_id,elder_id,plan_id,plan_name,project_id,project_name,"
        "scheduled_at,due_at,shift_no) select check_in_id,elder_id,plan_id,plan_name,project_id,project_name,"
        "'2100-01-01','2100-01-01',0 from care_task limit 1")
    invoke("cleanup", expected=(3, 4))
    check("select count(*) from care_task where scheduled_at='2100-01-01'", 1)
    sql("delete from care_task where scheduled_at='2100-01-01'")
    sql("insert into care_duty (check_in_id,shift_no,user_id,operator_id) "
        "select id,1,1,1 from check_in limit 1")
    invoke("cleanup", expected=(3, 4))
    check("select count(*) from care_duty", 1)
    sql("delete from care_duty where operator_id=1")
    invoke("cleanup")
    check("select count(*) from elder", 0)
    check("select count(*) from alert_data where iot_id='fixture'", 1)
    check("select count(*) from family_member where open_id='fixture-family'", 1)
    print("改动与新引用保护、完整清理通过", flush=True)

    # 模拟已有数据和后段唯一键冲突。失败时前段新写入也必须回滚。
    sql("insert into floor(name,code,create_by) values('既有样例',55,'fixture');"
        "insert into reservation_slot(visit_type,visit_time,capacity,update_by) "
        "values(1,timestamp(current_date,'15:30:00'),5,1)")
    invoke("apply", "--admin-history", expected=(3, 4))
    check("select count(*) from elder", 0)
    check("select count(*) from sys_user where create_by='qx.demo.v1'", 0)
    check("select count(*) from reservation_slot", 1)
    sql("delete from reservation_slot where update_by=1")
    print(invoke("apply", "--admin-history"), flush=True)
    check("select count(*) from alert_recipient r join alert_data a on a.id=r.alert_id where r.user_id=1 and a.status=1", 36)
    check("select count(*) from alert_recipient r join alert_data a on a.id=r.alert_id where r.user_id=1 and a.status<>1", 0)
    check("select count(*) from alert_delivery", 0)
    invoke("verify")
    invoke("cleanup")
    check("select count(*) from floor", 1)
    check("select count(*) from floor where create_by='fixture' and code=55", 1)
    print("冲突回滚、历史收件范围和既有数据保留通过")


def isolated(directory):
    with socket.socket() as free:
        free.bind(("127.0.0.1", 0))
        port = str(free.getsockname()[1])
    root, app = secrets.token_hex(24), secrets.token_hex(24)
    init = directory / "bootstrap.sql"
    init.write_text(f"alter user 'root'@'localhost' identified by '{root}'; create database zzyl;"
                    f"create user 'zzyl'@'%' identified by '{app}';"
                    "grant select,insert,update,delete on zzyl.* to 'zzyl'@'%';\n")
    sock = directory / "mysql.sock"
    base = Path(shutil.which("mysqld")).resolve().parents[1]
    server = ["mysqld", "--no-defaults", f"--basedir={base}", f"--datadir={directory / 'data'}",
              f"--socket={sock}", f"--port={port}", "--mysqlx=OFF", "--bind-address=127.0.0.1",
              "--skip-log-bin", "--secure-file-priv=NULL", "--default-time-zone=+08:00",
              "--character-set-server=utf8mb4", "--collation-server=utf8mb4_unicode_ci"]
    with open(directory / "server.log", "w") as log:
        def sql(statement):
            result = subprocess.run(["mysql", "--no-defaults", "--no-login-paths", "--protocol=SOCKET",
                                     f"--socket={sock}", "--user=root", "-N", "-B", "--default-character-set=utf8mb4",
                                     "zzyl"], text=True, input=statement, check=True, env={**os.environ, "MYSQL_PWD": root},
                                    stdout=subprocess.PIPE, stderr=log)
            return result.stdout.strip()

        subprocess.run([*server, "--initialize-insecure"], stdout=log, stderr=log, check=True)
        process = subprocess.Popen([*server, f"--init-file={init}"], stdout=log, stderr=log)
        try:
            for _ in range(200):
                if process.poll() is not None:
                    raise RuntimeError("临时 MySQL 启动失败")
                if sock.exists():
                    try:
                        if sql("select 1") == "1":
                            break
                    except subprocess.CalledProcessError:
                        pass
                time.sleep(.1)
            else:
                raise RuntimeError("临时 MySQL 启动超时")
            for path in init_files():
                if not path.name.startswith("09-"):
                    sql(path.read_text())
            exercise(sql, {**os.environ, "ZZYL_DEMO_ENV": "development", "ZZYL_DEMO_PORT": port,
                           "ZZYL_DEMO_PASSWORD": app})
        finally:
            if process.poll() is None:
                process.terminate()
            process.wait(timeout=30)


if __name__ == "__main__":
    with tempfile.TemporaryDirectory(prefix="qx-demo-", dir="/tmp") as temp:
        isolated(Path(temp))
