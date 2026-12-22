-- 仅供本机学习。护理及设施分别判断，已有任何业务记录时跳过对应组。
SET NAMES utf8mb4;
START TRANSACTION;
SET @new_home = NOT EXISTS (SELECT 1 FROM floor) AND NOT EXISTS (SELECT 1 FROM room_type)
    AND NOT EXISTS (SELECT 1 FROM room) AND NOT EXISTS (SELECT 1 FROM bed);

INSERT INTO floor (name, code, create_by, remark)
SELECT name, code, 'admin', '教学示例' FROM (
    SELECT '1楼' AS name, 1 AS code UNION ALL SELECT '2楼', 2
) AS levels WHERE @new_home;

INSERT INTO room_type (name, bed_count, price, introduction, create_by, remark)
SELECT name, beds, price, intro, 'admin', '教学示例' FROM (
    SELECT '标准双人间' AS name, 2 AS beds, 2400 AS price, '双床，独立卫浴' AS intro
    UNION ALL SELECT '舒适单人间', 1, 3600, '单床，独立卫浴'
) AS types WHERE @new_home;

INSERT INTO room (floor_id, room_type_id, code, sort, create_by, remark)
SELECT f.id, t.id, CONCAT(f.code, '0', t.bed_count), t.bed_count, 'admin', '教学示例'
FROM floor f CROSS JOIN room_type t WHERE @new_home;

INSERT INTO bed (room_id, bed_number, sort, create_by, remark)
SELECT r.id, CONCAT(r.code, '-', b.num), b.num, 'admin', '教学示例'
FROM room r JOIN room_type t ON t.id = r.room_type_id
JOIN (SELECT 1 AS num UNION ALL SELECT 2) b ON b.num <= t.bed_count WHERE @new_home;

SET @new_care = NOT EXISTS (SELECT 1 FROM nursing_project) AND NOT EXISTS (SELECT 1 FROM nursing_plan)
    AND NOT EXISTS (SELECT 1 FROM nursing_level) AND NOT EXISTS (SELECT 1 FROM nursing_project_plan);

INSERT INTO nursing_project (name, order_no, unit, price, status, create_by, remark)
SELECT name, seq, '次', price, 1, 'admin', '教学示例' FROM (
    SELECT '晨间清洁' AS name, 1 AS seq, 15 AS price UNION ALL SELECT '协助进餐', 2, 10
) AS services WHERE @new_care;

INSERT INTO nursing_plan (plan_name, sort_no, status, create_by, remark)
SELECT '日常照护计划', 1, 1, 1, '教学示例' WHERE @new_care;

INSERT INTO nursing_project_plan (plan_id, project_id, execute_time, execute_cycle, execute_frequency, create_by)
SELECT p.id, j.id, IF(j.order_no = 1, '07:00:00', '11:30:00'), 0, 1, 1
FROM nursing_plan p CROSS JOIN nursing_project j WHERE @new_care;

INSERT INTO nursing_level (name, plan_id, fee, status, description, create_by, remark)
SELECT '基础照护', id, 1200, 1, '包含晨间清洁、协助进餐', 1, '教学示例'
FROM nursing_plan WHERE @new_care;
COMMIT;
