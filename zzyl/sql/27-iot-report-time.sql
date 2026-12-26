-- 在 19-iot-alert.sql 之后执行。上报和入库按毫秒比较，避免同秒内的未来上报被当成恢复。
-- 先按原列精度标记存量，再一起提升时间精度及新行默认值。历史时间不回填，大表请安排维护窗口。
SET @report_precision = (SELECT datetime_precision FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'device_data' AND column_name = 'create_time');
SET @precision_ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'device_data' AND column_name = 'create_time_precision'
), 'DO 0', CONCAT('ALTER TABLE device_data ADD COLUMN create_time_precision TINYINT NOT NULL DEFAULT ', @report_precision));
PREPARE add_report_precision FROM @precision_ddl;
EXECUTE add_report_precision;
DEALLOCATE PREPARE add_report_precision;

SET @report_time_ddl = IF(@report_precision >= 3, 'DO 0',
    'ALTER TABLE device_data MODIFY COLUMN create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
     ALTER COLUMN create_time_precision SET DEFAULT 3');
PREPARE upgrade_report_time FROM @report_time_ddl;
EXECUTE upgrade_report_time;
DEALLOCATE PREPARE upgrade_report_time;

-- 同一秒内退住再入住时，按入住编号区分两次静默。普通报警及历史记录保持空值。
SET @report_stay_ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'alert_data' AND column_name = 'report_check_in_id'
), 'DO 0', 'ALTER TABLE alert_data ADD COLUMN report_check_in_id BIGINT NULL COMMENT ''仅用于区分设备上报超时所属的入住记录''');
PREPARE upgrade_report_stay FROM @report_stay_ddl;
EXECUTE upgrade_report_stay;
DEALLOCATE PREPARE upgrade_report_stay;

-- 保留原六列顺序。普通报警的空入住统一按 0 去重，避免唯一索引允许多条 NULL。
SET @report_key_ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'alert_data'
      AND index_name = 'uk_alert_period' AND seq_in_index = 7
), 'DO 0', 'ALTER TABLE alert_data DROP INDEX uk_alert_period,
    ADD UNIQUE KEY uk_alert_period (alert_rule_id, revision, device_id, binding_version, elder_id, period_at,
                                    (COALESCE(report_check_in_id, 0)))');
PREPARE upgrade_report_key FROM @report_key_ddl;
EXECUTE upgrade_report_key;
DEALLOCATE PREPARE upgrade_report_key;
