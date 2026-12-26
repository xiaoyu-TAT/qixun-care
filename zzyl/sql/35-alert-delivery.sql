-- 在 29 之后执行。仅新提醒入队，接收关系解除时相应停止投递。
SET NAMES utf8mb4;
CREATE TABLE IF NOT EXISTS alert_delivery (
    id BIGINT NOT NULL AUTO_INCREMENT,
    alert_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    notify_type TINYINT NOT NULL COMMENT '1 报警产生，4 超时升级',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '0 待回执，1 浏览器已收到，2 已失效，3 重试耗尽',
    attempts TINYINT NOT NULL DEFAULT 0 COMMENT '已追加的重试次数',
    next_retry_at DATETIME NOT NULL,
    acknowledged_at DATETIME DEFAULT NULL COMMENT '浏览器收件时间，与员工接单分开记录',
    PRIMARY KEY (id),
    UNIQUE KEY uk_delivery_notice (alert_id, user_id, notify_type),
    KEY ix_delivery_due (status, next_retry_at, id),
    KEY ix_delivery_pending (user_id, status, id),
    CONSTRAINT fk_delivery_recipient FOREIGN KEY (alert_id, user_id)
        REFERENCES alert_recipient(alert_id, user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='报警提醒投递';

INSERT INTO sys_job (job_name, job_group, invoke_target, cron_expression, misfire_policy,
                     concurrent, status, create_by, create_time, remark)
SELECT '报警提醒补发', 'DEFAULT', 'alertDeliveryTask.dispatch', '35 * * * * ?', '3', '1', '0', 'admin', NOW(),
       '每分钟检查超时未接单和待回执的报警提醒'
WHERE NOT EXISTS (SELECT 1 FROM sys_job WHERE REPLACE(TRIM(invoke_target), '()', '') = 'alertDeliveryTask.dispatch');

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, perms, create_by, create_time)
SELECT '补发报警提醒', m.menu_id, 2, '#', 'F', 'nursing:alertData:retry', 'admin', NOW()
FROM sys_menu m WHERE m.perms = 'nursing:alertData:list' AND m.menu_type = 'C'
    AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'nursing:alertData:retry')
ORDER BY m.menu_id LIMIT 1;
