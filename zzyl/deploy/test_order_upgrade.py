"""一次性 MySQL 升级库的历史订单、报警投递和护理轮班回归，由 exercise_migrations 调用。"""

DB = "zzyl_upgrade"

# 依赖 09 号的合成床位。所有编号固定，便于逐字段比对，不读取开发库。
SEED = """
START TRANSACTION;
-- 使用旧目录中的名称，但保留与原始样例相差一分钟的自定义时点。
INSERT INTO nursing_plan (sort_no,plan_name,status,create_by) VALUES (4,'日常起居与活动陪护',1,1);
INSERT INTO nursing_project_plan (plan_id,project_id,execute_time,execute_cycle,execute_frequency,create_by)
SELECT LAST_INSERT_ID(), id, '07:41:00', 0, 3, 1 FROM nursing_project WHERE name='协助进餐';
SET @bed = (SELECT MIN(id) FROM bed WHERE bed_status=0);
UPDATE bed SET bed_status=1 WHERE id=@bed;
INSERT INTO elder(id,name,id_card_no,sex,birthday,bed_id)
VALUES (77001,'模拟长者','CI-UPGRADE',1,'1950-01-01',@bed);
INSERT INTO check_in(id,elder_name,elder_id,id_card_no,start_date,end_date,nursing_level_name,bed_id,bed_number)
SELECT 77001,'模拟长者',77001,'CI-UPGRADE','2026-01-01','2026-12-31','模拟等级',id,bed_number
FROM bed WHERE id=@bed;
INSERT INTO family_member(id,open_id,name) VALUES (77001,'ci-order-member','模拟会员');
INSERT INTO family_watch_link(id,member_id,check_in_id,remark) VALUES (77001,77001,77001,'合成数据');

INSERT INTO care_order(id,member_id,elder_id,check_in_id,link_id,project_id,project_name,unit,
    amount,service_time,status,request_id,create_time,completed_at,completed_by,service_note,cancel_time,cancelled_by)
VALUES
(77101,77001,77001,77001,77001,1,'模拟项目','次',10,'2026-01-03 10:00',0,'ci-pending','2026-01-01',NULL,NULL,NULL,NULL,NULL),
(77102,77001,77001,77001,77001,1,'模拟项目','次',12.34,'2026-01-02 10:00',1,'ci-done','2026-01-01',
 '2026-01-02 10:45',17,'旧记录',NULL,NULL),
(77103,77001,77001,77001,77001,1,'模拟项目','次',15,'2026-01-04 10:00',2,'ci-cancelled','2026-01-01',
 NULL,NULL,NULL,'2026-01-02 15:00',19);
INSERT INTO care_bill(id,order_id,amount,create_time,confirmed_at)
VALUES (77201,77102,12.34,'2026-01-02 10:45','2026-01-02 11:30');

INSERT INTO alert_data(id,alert_rule_id,revision,alert_rule_name,period_at,alarm_time,device_id,binding_version,
    iot_id,device_name,product_key,product_name,function_id,function_name,access_location,location_type,
    physical_location_type,device_description,data_value,alert_reason,type,status,claimed_by,claimed_at)
VALUES (77301,1,1,'模拟处理中','2026-01-02 08:00','2026-01-02 08:00',77301,1,
    'ci-duty','模拟设备','ci','模拟产品','ci','模拟指标','模拟楼层',0,1,'合成','0','模拟报警',1,2,17,'2026-01-02 08:02');
INSERT INTO alert_recipient(alert_id,user_id) VALUES (77301,17),(77301,19);
INSERT INTO alert_delivery(id,alert_id,user_id,notify_type,status,attempts,next_retry_at,acknowledged_at)
VALUES (77401,77301,17,1,1,2,'2026-01-02 08:03','2026-01-02 08:01'),
       (77402,77301,19,4,0,1,'2026-01-02 08:04',NULL);
COMMIT;
"""

HISTORY = """
SELECT
    EXISTS (SELECT 1 FROM nursing_project_plan d JOIN nursing_plan p ON d.plan_id=p.id
            JOIN nursing_project j ON j.id=d.project_id WHERE p.plan_name='日常起居与活动陪护'
            AND j.name='协助进餐' AND d.execute_time='07:41:00' AND d.execute_cycle=0 AND d.execute_frequency=3)
AND (SELECT COUNT(*) FROM care_order WHERE member_id=77001)=3
AND (SELECT COUNT(*) FROM care_order WHERE member_id=77001 AND elder_id=77001 AND check_in_id=77001
    AND link_id=77001 AND project_id=1 AND project_name='模拟项目' AND unit='次' AND create_time='2026-01-01'
    AND ((id=77101 AND request_id='ci-pending' AND status=0 AND amount=10 AND service_time='2026-01-03 10:00'
        AND completed_at IS NULL AND cancel_time IS NULL)
    OR (id=77102 AND request_id='ci-done' AND status=1 AND amount=12.34 AND service_time='2026-01-02 10:00'
        AND completed_at='2026-01-02 10:45' AND completed_by=17 AND service_note='旧记录' AND cancel_time IS NULL)
    OR (id=77103 AND request_id='ci-cancelled' AND status=2 AND amount=15 AND service_time='2026-01-04 10:00'
        AND completed_at IS NULL AND cancel_time='2026-01-02 15:00' AND cancelled_by=19)))=3
AND (SELECT COUNT(*) FROM care_bill WHERE order_id IN (77101,77102,77103))=1
AND EXISTS (SELECT 1 FROM care_bill WHERE id=77201 AND order_id=77102 AND amount=12.34
            AND create_time='2026-01-02 10:45' AND confirmed_at='2026-01-02 11:30')
AND EXISTS (SELECT 1 FROM alert_data WHERE id=77301 AND iot_id='ci-duty' AND status=2
            AND claimed_by=17 AND claimed_at='2026-01-02 08:02')
AND (SELECT COUNT(*) FROM alert_recipient WHERE alert_id=77301)=2
AND (SELECT COUNT(*) FROM alert_delivery WHERE alert_id=77301)=2
AND EXISTS (SELECT 1 FROM alert_delivery WHERE id=77401 AND alert_id=77301 AND user_id=17 AND notify_type=1
            AND status=1 AND attempts=2 AND next_retry_at='2026-01-02 08:03' AND acknowledged_at='2026-01-02 08:01')
AND EXISTS (SELECT 1 FROM alert_delivery WHERE id=77402 AND alert_id=77301 AND user_id=19 AND notify_type=4
            AND status=0 AND attempts=1 AND next_retry_at='2026-01-02 08:04' AND acknowledged_at IS NULL);
"""

UPGRADED = """
SELECT NOT EXISTS (SELECT 1 FROM care_order WHERE member_id=77001 AND
    (started_by IS NOT NULL OR started_at IS NOT NULL OR aborted_by IS NOT NULL OR aborted_at IS NOT NULL
     OR abort_reason IS NOT NULL OR rating IS NOT NULL OR review_note IS NOT NULL OR reviewed_at IS NOT NULL))
AND EXISTS (SELECT 1 FROM alert_data WHERE id=77301 AND duty_version=0 AND owner_id IS NULL
    AND handover_to IS NULL AND follow_due_at IS NULL AND followed_at IS NULL)
AND NOT EXISTS (SELECT 1 FROM alert_duty_event WHERE alert_id=77301)
AND (SELECT COUNT(*) FROM alert_delivery WHERE alert_id=77301 AND duty_version=0)=2
AND (SELECT COUNT(*)=1 AND MIN(constraint_name)='ck_care_order_service' AND MIN(enforced)='YES'
     FROM information_schema.table_constraints WHERE table_schema=DATABASE()
     AND table_name='care_order' AND constraint_type='CHECK')
AND NOT EXISTS (SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE()
    AND table_name='alert_delivery' AND index_name='uk_delivery_notice')
AND (SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index) FROM information_schema.statistics
    WHERE table_schema=DATABASE() AND table_name='alert_delivery' AND non_unique=0
    AND index_name='uk_delivery_version')='alert_id,user_id,notify_type,duty_version';
"""


def _reject(statement, code, reason):
    # 仅捕获预期的 MySQL 错误码。语法、连接、外键等其他失败直接交给 CI。
    return f"""
    BEGIN
        DECLARE rejected BOOLEAN DEFAULT FALSE;
        DECLARE CONTINUE HANDLER FOR {code} SET rejected=TRUE;
        {statement};
        IF NOT rejected THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='{reason}'; END IF;
    END;
    """


def _verify_writes():
    checks = [
        ("status=5", "未知状态"),
        ("amount=-1", "负数金额"),
        ("status=3", "缺少开始信息"),
        ("status=4, started_by=17, started_at=NOW()", "缺少中止信息"),
        ("status=4, started_by=17, started_at=NOW(), aborted_by=17, aborted_at=NOW(), abort_reason='  '", "空白中止原因"),
        ("rating=5, reviewed_at=NOW()", "未完成订单被评价"),
        ("review_note='仅文字'", "缺少评分和评价时间"),
    ]
    invalid = "".join(_reject(f"UPDATE care_order SET {fields} WHERE id=77101", 3819, reason)
                      for fields, reason in checks)
    for fields in ("rating=0, reviewed_at=NOW()", "rating=6, reviewed_at=NOW()", "rating=4", "reviewed_at=NOW()"):
        invalid += _reject(f"UPDATE care_order SET {fields} WHERE id=77102", 3819, "评价约束失效")
    invalid += _reject("INSERT INTO care_bill(order_id,amount) VALUES (77102,12.34)", 1062, "重复账单")
    rotation = "INSERT INTO care_rotation(shift_no,base_user_id,day_no,user_id,operator_id) VALUES "
    invalid += _reject(rotation + "(1,17,1,20,19)", 1062, "同一班次分工同日重复排班")
    invalid += _reject(rotation + "(2,20,1,17,19)", 1062, "同一护理员同日跨班重复值班")
    for shift, day in ((-1, 1), (3, 1), (0, 0), (0, 8)):
        invalid += _reject(rotation + f"({shift},20,{day},20,19)", 3819, "接受了非法班次或星期")
    notice = "INSERT INTO alert_delivery(alert_id,user_id,notify_type,next_retry_at,duty_version)"
    duplicate = _reject(notice + " VALUES (77301,19,6,NOW(),1)", 1062, "同一版本重复投递")
    # 单评价依赖条件更新。数据库 CHECK 只负责评价内容和状态组合。
    return f"""
DELIMITER $$
CREATE PROCEDURE ci_check_upgrade()
BEGIN
    {invalid}
    UPDATE care_order SET status=3, started_by=17, started_at=NOW() WHERE id=77101 AND status=0;
    IF ROW_COUNT()<>1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='旧订单未进入服务中'; END IF;
    UPDATE care_order SET status=4, aborted_by=19, aborted_at=NOW(), abort_reason='合成中止' WHERE id=77101 AND status=3;
    IF ROW_COUNT()<>1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='服务中订单未中止'; END IF;
    UPDATE care_order SET rating=5, review_note='首次', reviewed_at=NOW()
        WHERE id=77102 AND member_id=77001 AND status=1 AND reviewed_at IS NULL;
    IF ROW_COUNT()<>1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='旧完成单无法首次评价'; END IF;
    UPDATE care_order SET rating=1, review_note='重复', reviewed_at=NOW()
        WHERE id=77102 AND member_id=77001 AND status=1 AND reviewed_at IS NULL;
    IF ROW_COUNT()<>0 OR NOT EXISTS (SELECT 1 FROM care_order WHERE id=77102 AND rating=5 AND review_note='首次')
        THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='重复评价改写首次结果'; END IF;
    {notice} VALUES (77301,19,6,NOW(),1),(77301,19,6,NOW(),2);
    IF ROW_COUNT()<>2 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='不同版本投递不能共存'; END IF;
    {duplicate}
END$$
DELIMITER ;
START TRANSACTION;
CALL ci_check_upgrade();
ROLLBACK;
DROP PROCEDURE ci_check_upgrade;
"""


def seed_legacy(run):
    """在首轮 39 号脚本前放入旧结构的合成记录。仅用于 CI 预检过的空库。"""
    if run(DB, """SELECT DATABASE()='zzyl_upgrade' AND COUNT(*)=1
              AND MIN(constraint_name)<>'ck_care_order_service' AND MIN(enforced)='YES'
              FROM information_schema.table_constraints WHERE table_schema=DATABASE()
              AND table_name='care_order' AND constraint_type='CHECK';""") != "1":
        raise ValueError("升级回归需要 33 号原始订单约束。")
    if run(DB, SEED + HISTORY) != "1":
        raise ValueError("旧计划、订单、账单或报警投递的合成记录不完整。")


def verify_empty_rotation(run, database):
    if run(database, "SELECT NOT EXISTS (SELECT 1 FROM care_rotation)") != "1":
        raise ValueError("首次建表不应为护理员预设轮班。")


def verify_upgrade(run, attempt):
    """每轮升级后检查旧记录，再在事务中验证新旧状态及唯一性。"""
    if run(DB, HISTORY) != "1":
        raise ValueError("升级改变了自定义计划、历史订单、账单、报警或回执。")
    if attempt == 0:
        verify_empty_rotation(run, DB)
        # 仅在两轮之间写入合成模板，重放后须保留工作日和周末的分工。
        run(DB, """
            INSERT INTO care_rotation(shift_no,base_user_id,day_no,user_id,operator_id) VALUES
            (1,17,1,17,19),(1,17,2,17,19),(1,17,3,17,19),(1,17,4,17,19),(1,17,5,17,19),
            (1,17,6,18,19),(1,17,7,18,19);
        """)
    if run(DB, """
        SELECT COUNT(*)=7 AND COUNT(DISTINCT day_no)=7
            AND SUM(shift_no=1 AND base_user_id=17 AND user_id=IF(day_no<=5,17,18)
                    AND operator_id=19 AND updated_at IS NOT NULL)=7 FROM care_rotation;
    """) != "1":
        raise ValueError("升级没有保留原护理轮班。")
    if run(DB, UPGRADED) != "1":
        raise ValueError("升级错误回填历史字段或未正确替换订单、投递约束。")
    run(DB, _verify_writes())
    if run(DB, HISTORY) != "1" or run(DB, UPGRADED) != "1":
        raise ValueError("回归验证未恢复升级后的旧记录。")
