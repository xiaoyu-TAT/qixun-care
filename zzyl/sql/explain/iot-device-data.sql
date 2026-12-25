-- 对比设备数据查询的索引执行计划，请在独立的 MySQL 8 会话中执行。临时表随连接关闭而释放。
-- 复制结构，不读取住户设备数据。以十台模拟设备各上报一千次为例。
CREATE TEMPORARY TABLE study_iot_events LIKE device_data;
INSERT INTO study_iot_events (
    device_id, binding_version, iot_id, device_name, product_key, product_name, service_id, function_id,
    access_location, location_type, physical_location_type, binding_location, device_description, data_value, alarm_time
)
WITH RECURSIVE seq AS (
    SELECT 0 AS n UNION ALL SELECT n + 1 FROM seq WHERE n < 999
)
SELECT s.n + 1, 1, CONCAT('lab_', s.n), CONCAT('模拟设备', s.n), 'demo', '模拟传感器', 'env', 'temp',
       '模拟位置', 1, 1, s.n + 1, '1', MOD(e.n, 40), TIMESTAMP('2026-01-01 00:00:00') + INTERVAL e.n MINUTE
FROM seq s CROSS JOIN seq e WHERE s.n < 10;

-- 看 key、type、rows 和 Extra，重点比较等值前缀、时间范围及倒序读取的代价。
SHOW INDEX FROM study_iot_events;
EXPLAIN SELECT data_value, alarm_time FROM study_iot_events
WHERE iot_id = 'lab_3' AND service_id = 'env' AND function_id = 'temp'
  AND alarm_time >= '2026-01-01 08:00:00' AND alarm_time < '2026-01-01 09:00:00'
ORDER BY alarm_time DESC LIMIT 10;

-- 同样是查询 8 点这一小时，包装时间列后，索引可用的前缀及检查范围会变化。
EXPLAIN SELECT data_value, alarm_time FROM study_iot_events
WHERE iot_id = 'lab_3' AND service_id = 'env' AND function_id = 'temp'
  AND DATE_FORMAT(alarm_time, '%Y-%m-%d %H') = '2026-01-01 08'
ORDER BY alarm_time DESC LIMIT 10;

-- 最新值查询按联合索引的左侧四列分组。对比指定设备和仅用名称中间部分搜索。
EXPLAIN SELECT device_id, binding_version, service_id, function_id, MAX(alarm_time)
FROM study_iot_events WHERE device_id IN (2,3,4)
GROUP BY device_id, binding_version, service_id, function_id;
EXPLAIN SELECT data_value FROM study_iot_events WHERE device_name LIKE '%设备3%';
DROP TEMPORARY TABLE study_iot_events;
