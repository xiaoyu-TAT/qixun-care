-- 27 之后执行。0 未处理，2 处理中，1 已完成。历史报警不推测接单人和接单时间。
SET NAMES utf8mb4;
SET @claim_user_ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'alert_data' AND column_name = 'claimed_by'
), 'DO 0', 'ALTER TABLE alert_data ADD COLUMN claimed_by BIGINT NULL COMMENT ''接单员工编号''');
PREPARE add_claim_user FROM @claim_user_ddl;
EXECUTE add_claim_user;
DEALLOCATE PREPARE add_claim_user;

SET @claim_time_ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'alert_data' AND column_name = 'claimed_at'
), 'DO 0', 'ALTER TABLE alert_data ADD COLUMN claimed_at DATETIME NULL COMMENT ''接单时间''');
PREPARE add_claim_time FROM @claim_time_ddl;
EXECUTE add_claim_time;
DEALLOCATE PREPARE add_claim_time;
