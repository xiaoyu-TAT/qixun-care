-- 仅由 profile_queries.py 在一次性容器内导入。日期、姓名、编号和读数全为合成数据。
USE qx_sql_lab;
CREATE TABLE seq (n INT PRIMARY KEY);
INSERT INTO seq WITH RECURSIVE s(n) AS (
    SELECT 0 UNION ALL SELECT n + 1 FROM s WHERE n < 999
) SELECT a.n + b.n * 1000 FROM s a CROSS JOIN s b WHERE b.n < 40;

-- 4 万条报警，每 97 条有一条待接单。管理员全收，20 名员工按设备分摊。
INSERT INTO alert_data (id, alert_rule_id, revision, alert_rule_name, period_at, alarm_time,
    device_id, binding_version, iot_id, device_name, product_key, product_name, function_id, function_name,
    access_location, location_type, physical_location_type, device_description, data_value, alert_reason,
    type, status, create_time)
SELECT n+1, 1, 1, '模拟规则', event_at, event_at, device_no, 1, CONCAT('lab_', device_no),
       '模拟设备', 'lab', '模拟设备', 'HeartRate', '模拟指标', '模拟区', 1, 1, '合成', '1', '模拟提醒',
       1, IF(MOD(n,97)=0, 0, 1), event_at
FROM (SELECT n, MOD(n,200)+1 device_no, TIMESTAMP('2026-01-01') + INTERVAL n MINUTE event_at FROM seq) s;
INSERT INTO alert_recipient SELECT id, 1 FROM alert_data;
INSERT INTO alert_recipient SELECT id, 2+MOD(device_id-1,20) FROM alert_data;

-- 12 台手表、35 天、每 15 分钟 3 项。前 5 天属于上一次绑定。
INSERT INTO device_data (device_id, binding_version, iot_id, device_name, product_key, product_name,
    service_id, function_id, access_location, location_type, physical_location_type, binding_location,
    device_description, data_value, alarm_time, create_time)
SELECT d.n+1, IF(t.n<480,1,2), CONCAT('watch_',d.n), '模拟手表', 'watch', '模拟手表',
       'watch_services', ELT(f.n+1,'HeartRate','BodyTemp','xueyang'), '模拟区', 1, -1,
       IF(t.n<480,101,1)+d.n, '合成', ELT(f.n+1,'70','36.5','97'),
       TIMESTAMP('2025-12-27') + INTERVAL (15*t.n) MINUTE,
       TIMESTAMP('2025-12-27') + INTERVAL (15*t.n) MINUTE
FROM seq t CROSS JOIN seq d CROSS JOIN seq f
WHERE t.n<3360 AND d.n<12 AND f.n<3 ORDER BY t.n,d.n,f.n;

-- 3000 次入住，每日 8 点和 16 点各一项，前 29 天已完成，最后一天待执行。
INSERT INTO room_type (id, name, bed_count, price) VALUES (1,'模拟房型',3,1);
INSERT INTO floor (id, name) VALUES (1,'模拟楼层');
INSERT INTO room (id, floor_id, room_type_id, code)
SELECT n+1, 1, 1, CONCAT('R',n) FROM seq WHERE n<1000;
INSERT INTO bed (id, room_id, bed_number, bed_status)
SELECT n+1, 1+(n DIV 3), CONCAT('B',n), 1 FROM seq WHERE n<3000;
INSERT INTO elder (id, name, id_card_no, sex, birthday, bed_id)
SELECT id, CONCAT('合成',id), CONCAT('LAB-',id), 1, '1950-01-01', id FROM bed;
INSERT INTO check_in (id, elder_name, elder_id, id_card_no, start_date, end_date, nursing_level_name,
                      bed_id, bed_number, create_time)
SELECT e.id, e.name, e.id, e.id_card_no, '2026-01-01', '2026-12-31', '模拟等级',
       b.id, b.bed_number, '2026-01-01' FROM elder e JOIN bed b ON b.id=e.bed_id;
INSERT INTO care_task (check_in_id, elder_id, plan_id, plan_name, project_id, project_name,
                       scheduled_at, due_at, shift_no, status, executed_at, created_at)
SELECT c.id, c.elder_id, 1, '模拟计划', t.shift_no, '模拟护理',
       t.at_time, t.at_time + INTERVAL 1 HOUR, t.shift_no, t.n<58,
       IF(t.n<58,t.at_time,NULL), DATE(t.at_time)
FROM check_in c CROSS JOIN (
    SELECT n, 1+MOD(n,2) shift_no, TIMESTAMP('2026-01-01') + INTERVAL (n DIV 2) DAY
           + INTERVAL (8+8*MOD(n,2)) HOUR at_time FROM seq WHERE n<60
) t ORDER BY t.n, c.id;

-- 与 CareTaskMapper.unscheduled 的真实关联一致，30 日已排齐，31 日尚未排期。
INSERT INTO nursing_project (id, name, status) VALUES (1,'合成晨间护理',1),(2,'合成午后护理',1);
INSERT INTO nursing_plan (id, plan_name, status) VALUES (1,'模拟计划',1);
INSERT INTO nursing_project_plan (plan_id, project_id, execute_time, execute_cycle, execute_frequency, create_time, update_time)
VALUES (1,1,'08:00:00',0,1,'2025-12-30','2025-12-30'),(1,2,'16:00:00',0,1,'2025-12-30','2025-12-30');
INSERT INTO nursing_level (id, name, plan_id, fee, status) VALUES (1,'模拟等级',1,1,1);
INSERT INTO check_in_config (check_in_id, nursing_level_id, nursing_level_name,
                             fee_start_date, fee_end_date, nursing_fee, bed_fee)
SELECT id, 1, nursing_level_name, start_date, end_date, 1, 1 FROM check_in;
