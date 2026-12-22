-- 已执行过早期 08 的环境将日期扩为日期时间。旧日期保留为当天零时。
SET NAMES utf8mb4;

SET @upgrade = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'check_in'
      AND column_name IN ('start_date', 'end_date') AND data_type = 'date'
), 'ALTER TABLE check_in MODIFY start_date DATETIME NOT NULL COMMENT ''入住开始时间'',
                          MODIFY end_date DATETIME NOT NULL COMMENT ''入住结束时间''', 'DO 0');
PREPARE upgrade_time FROM @upgrade;
EXECUTE upgrade_time;
DEALLOCATE PREPARE upgrade_time;

SET @upgrade = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'check_in_config'
      AND column_name IN ('fee_start_date', 'fee_end_date') AND data_type = 'date'
), 'ALTER TABLE check_in_config MODIFY fee_start_date DATETIME NOT NULL COMMENT ''费用开始时间'',
                          MODIFY fee_end_date DATETIME NOT NULL COMMENT ''费用结束时间''', 'DO 0');
PREPARE upgrade_time FROM @upgrade;
EXECUTE upgrade_time;
DEALLOCATE PREPARE upgrade_time;

SET @upgrade = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'contract'
      AND column_name IN ('start_date', 'end_date') AND data_type = 'date'
), 'ALTER TABLE contract MODIFY start_date DATETIME NOT NULL COMMENT ''合同开始时间'',
                          MODIFY end_date DATETIME NOT NULL COMMENT ''合同结束时间''', 'DO 0');
PREPARE upgrade_time FROM @upgrade;
EXECUTE upgrade_time;
DEALLOCATE PREPARE upgrade_time;
