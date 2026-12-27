-- MySQL 8.4，在 33-care-orders.sql 之后执行。备份后暂停订单写入，按顺序整份重放。
-- 迁移账号需能读取本库表及其 information_schema 元数据，对 care_order 有 ALTER、CREATE、
-- INSERT、INDEX 权限，对 sys_menu 有 SELECT、INSERT 权限。应用账号沿用订单读写权限。
-- 0 待服务、1 已完成、2 已取消保留原值。不补造服务人、时间或评价，不重算账单。
-- 旧待服务订单正常开始或取消。单账单仍由 uk_care_bill_order 保证，评价直接保存在订单行上。
SET NAMES utf8mb4;

-- 只补缺少的列，支持中途停止后重新执行。
SET @order_fields = (
    SELECT GROUP_CONCAT(CONCAT('ADD COLUMN ', f.col, ' ', f.spec) ORDER BY f.seq SEPARATOR ', ')
    FROM (
        SELECT 1 AS seq, 'started_by' AS col, 'BIGINT NULL COMMENT ''服务员工编号''' AS spec
        UNION ALL SELECT 2, 'started_at', 'DATETIME NULL COMMENT ''开始时间，北京时间'''
        UNION ALL SELECT 3, 'aborted_by', 'BIGINT NULL COMMENT ''中止操作人编号'''
        UNION ALL SELECT 4, 'aborted_at', 'DATETIME NULL COMMENT ''中止时间，北京时间'''
        UNION ALL SELECT 5, 'abort_reason', 'VARCHAR(200) NULL COMMENT ''中止原因'''
        UNION ALL SELECT 6, 'rating', 'TINYINT NULL COMMENT ''下单会员评分，1 至 5 分'''
        UNION ALL SELECT 7, 'review_note', 'VARCHAR(200) NULL COMMENT ''下单会员评价'''
        UNION ALL SELECT 8, 'reviewed_at', 'DATETIME NULL COMMENT ''评价时间，北京时间'''
    ) f
    WHERE NOT EXISTS (
        SELECT 1 FROM information_schema.columns c
        WHERE c.table_schema = DATABASE() AND c.table_name = 'care_order' AND c.column_name = f.col
    )
);
SET @order_ddl = IFNULL(CONCAT('ALTER TABLE care_order ', @order_fields), 'DO 0');
PREPARE order_change FROM @order_ddl;
EXECUTE order_change;
DEALLOCATE PREPARE order_change;

-- 33 号的匿名 CHECK 同时限制金额和状态。按表达式识别，只替换该约束并保留非负金额检查。
SET @order_old_check = (
    SELECT t.constraint_name
    FROM information_schema.table_constraints t
    JOIN information_schema.check_constraints k
      ON k.constraint_schema = t.constraint_schema AND k.constraint_name = t.constraint_name
    WHERE t.table_schema = DATABASE() AND t.table_name = 'care_order' AND t.constraint_type = 'CHECK'
      AND REGEXP_REPLACE(LOWER(k.check_clause), '[()`[:space:]]', '') = 'amount>=0andstatusin0,1,2'
);
SET @order_ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.table_constraints
    WHERE table_schema = DATABASE() AND table_name = 'care_order' AND constraint_name = 'ck_care_order_service'
), 'DO 0', CONCAT(
    'ALTER TABLE care_order ',
    IF(@order_old_check IS NULL, '', CONCAT('DROP CHECK `', REPLACE(@order_old_check, '`', '``'), '`, ')),
    'MODIFY COLUMN status TINYINT NOT NULL DEFAULT 0 COMMENT ''0 待服务，1 已完成，2 已取消，3 服务中，4 已中止'', ',
    'ADD CONSTRAINT ck_care_order_service CHECK (amount >= 0 AND status IN (0,1,2,3,4) ',
    'AND (status NOT IN (3,4) OR (started_by IS NOT NULL AND started_at IS NOT NULL)) ',
    'AND (status <> 4 OR (aborted_by IS NOT NULL AND aborted_at IS NOT NULL ',
    'AND abort_reason IS NOT NULL AND CHAR_LENGTH(TRIM(abort_reason)) > 0)) ',
    'AND ((rating IS NULL AND reviewed_at IS NULL AND review_note IS NULL) ',
    'OR (status = 1 AND rating IS NOT NULL AND rating BETWEEN 1 AND 5 AND reviewed_at IS NOT NULL)))'
));
PREPARE order_change FROM @order_ddl;
EXECUTE order_change;
DEALLOCATE PREPARE order_change;

-- 管理端默认跨日期按状态和期望时间取单，保留 33 号用于日期筛选的原索引。
SET @order_ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'care_order' AND index_name = 'idx_care_order_status_time'
), 'DO 0', 'ALTER TABLE care_order ADD INDEX idx_care_order_status_time (status, service_time, id)');
PREPARE order_change FROM @order_ddl;
EXECUTE order_change;
DEALLOCATE PREPARE order_change;

-- 不自动给角色授权，按岗位分配开始和中止权限，沿用原有查询、完成和取消权限。
START TRANSACTION;
SET @order_menu = (
    SELECT c.menu_id FROM sys_menu c JOIN sys_menu p ON p.menu_id = c.parent_id
    WHERE p.parent_id = 0 AND p.path = 'nursing' AND p.menu_type = 'M'
      AND c.path = 'order' AND c.component = 'nursing/order/index' AND c.menu_type = 'C'
);
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, perms, create_by, create_time)
SELECT a.label, @order_menu, a.seq, '#', 'F', a.perms, 'admin', NOW()
FROM (
    SELECT '开始护理服务' AS label, 3 AS seq, 'nursing:order:start' AS perms
    UNION ALL SELECT '中止护理服务', 4, 'nursing:order:abort'
) a
WHERE @order_menu IS NOT NULL AND NOT EXISTS (
    SELECT 1 FROM sys_menu WHERE parent_id = @order_menu AND perms = a.perms
);
COMMIT;
