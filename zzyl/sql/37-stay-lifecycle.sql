-- MySQL 8.4，36 后执行。迁移账号需 SELECT、CREATE、REFERENCES、ALTER、INDEX、INSERT、UPDATE。
-- 运行账号读写入住、老人、床位、配置、合同，读写护理任务和交班，读订单及报警，变更表只需 SELECT、INSERT。
-- 只升级 13 原装规则。保留暂停、分组、人工修改的频率及错过执行策略。重启应用后 Quartz 重载。
SET NAMES utf8mb4;
UPDATE sys_job SET cron_expression = '0/30 * * * * ?', update_time = NOW(), update_by = 'admin',
    remark = '每分钟第 0、30 秒同步合同，在第 35 秒护理扫描前处理预约生效'
WHERE REPLACE(TRIM(invoke_target), '()', '') = 'contractTask.updateContractStatusTask'
  AND cron_expression IN ('0 0 1 * * ?') AND job_group = 'DEFAULT'
  AND remark = '每天凌晨一点启用有效期内的待生效合同';

-- 原有入住、合同、家属关联及附件原样保留，旧入住从版本 0 开始。首次变更才按锁内实值归档。
-- 一次入住仍只关联一条当前合同。按入住编号、版本倒序查变更，组合主键同时防止并发重复写入。
CREATE TABLE IF NOT EXISTS stay_change (
    check_in_id BIGINT NOT NULL,
    revision INT NOT NULL,
    action_type VARCHAR(16) NOT NULL COMMENT 'RENEW 续签，MOVE 换床，CHECKOUT 退住',
    operator_name VARCHAR(64) NOT NULL,
    changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    old_bed_id BIGINT,
    old_bed_number VARCHAR(50) NOT NULL,
    old_bed_fee DECIMAL(10,2) NOT NULL,
    new_bed_id BIGINT,
    new_bed_number VARCHAR(50),
    new_bed_fee DECIMAL(10,2),
    old_contract_number VARCHAR(50),
    old_contract_name VARCHAR(100),
    old_contract_from DATETIME,
    old_contract_until DATETIME,
    old_contract_status TINYINT,
    old_sign_date DATETIME,
    old_agreement_path VARCHAR(255) COMMENT '仅保留相对引用，不随档案接口返回',
    old_fee_end DATETIME,
    new_contract_number VARCHAR(50),
    new_contract_until DATETIME,
    cancelled_tasks INT NOT NULL DEFAULT 0,
    PRIMARY KEY (check_in_id, revision),
    CONSTRAINT fk_stay_change_check_in FOREIGN KEY (check_in_id) REFERENCES check_in(id),
    CHECK (revision > 0 AND action_type IN ('RENEW','MOVE','CHECKOUT'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='按入住保留合同、床位、退住变更';

-- 只补缺失的索引。按合同状态和时间扫描；按入住编号或老人和本次开始时间锁定未结报警。
SET @ddl37 = IF(EXISTS (SELECT 1 FROM information_schema.statistics WHERE table_schema = DATABASE()
    AND table_name = 'contract' AND index_name = 'ix_contract_activation'), 'DO 0',
    'ALTER TABLE contract ADD INDEX ix_contract_activation (status, start_date, end_date)');
PREPARE upgrade37 FROM @ddl37;
EXECUTE upgrade37;
DEALLOCATE PREPARE upgrade37;
SET @ddl37 = IF(EXISTS (SELECT 1 FROM information_schema.statistics WHERE table_schema = DATABASE()
    AND table_name = 'contract' AND index_name = 'ix_contract_expiry'), 'DO 0',
    'ALTER TABLE contract ADD INDEX ix_contract_expiry (status, end_date)');
PREPARE upgrade37 FROM @ddl37;
EXECUTE upgrade37;
DEALLOCATE PREPARE upgrade37;
SET @ddl37 = IF(EXISTS (SELECT 1 FROM information_schema.statistics WHERE table_schema = DATABASE()
    AND table_name = 'alert_data' AND index_name = 'ix_stay_elder_pending'), 'DO 0',
    'ALTER TABLE alert_data ADD INDEX ix_stay_elder_pending (elder_id, status, alarm_time)');
PREPARE upgrade37 FROM @ddl37;
EXECUTE upgrade37;
DEALLOCATE PREPARE upgrade37;
SET @ddl37 = IF(EXISTS (SELECT 1 FROM information_schema.statistics WHERE table_schema = DATABASE()
    AND table_name = 'alert_data' AND index_name = 'ix_stay_report_pending'), 'DO 0',
    'ALTER TABLE alert_data ADD INDEX ix_stay_report_pending (report_check_in_id, status)');
PREPARE upgrade37 FROM @ddl37;
EXECUTE upgrade37;
DEALLOCATE PREPARE upgrade37;

-- 仅登记按钮，不授予角色。续签合同上传复用入住新增权限，变更记录复用入住详情权限。
SET @stay_page = (SELECT MIN(menu_id) FROM sys_menu WHERE menu_type = 'C'
    AND component = 'nursing/checkIn/index' AND perms = 'nursing:checkIn:list');
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, perms, create_by, create_time)
SELECT b.label, @stay_page, b.seq, '#', 'F', b.perm, 'admin', NOW()
FROM (
    SELECT '续签入住合同' AS label, 4 AS seq, 'nursing:checkIn:renew' AS perm
    UNION ALL SELECT '办理换床', 5, 'nursing:checkIn:move'
    UNION ALL SELECT '核对并办理退住', 6, 'nursing:checkIn:checkout'
) b WHERE @stay_page IS NOT NULL AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = b.perm);
