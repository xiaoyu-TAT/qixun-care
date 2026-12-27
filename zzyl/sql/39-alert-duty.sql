-- MySQL 8，在 35-alert-delivery.sql 后执行，可重放。迁移账户需 SELECT、INSERT、CREATE、
-- ALTER、INDEX、REFERENCES。运行期需读原收件关系和若依用户/角色/菜单，写报警、投递和新增时间线。
-- 旧记录不回填时间、时限、操作或收件人。旧处理中 owner_id 为空时沿用 claimed_by，首次接单字段永不改写。
SET NAMES utf8mb4;

-- 一个原子 ALTER 增加值班状态和到期扫描索引。本人查询复用 ix_recipient_inbox，分组复用 ix_pending_device。
SET @duty_ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'alert_data' AND column_name = 'duty_version'
), 'DO 0', 'ALTER TABLE alert_data
    ADD COLUMN owner_id BIGINT NULL COMMENT ''当前负责人，旧记录沿用首次接单人'',
    ADD COLUMN handover_to BIGINT NULL COMMENT ''待确认的接班人'',
    ADD COLUMN duty_version BIGINT NOT NULL DEFAULT 0 COMMENT ''交接版本，防止旧确认作用于新交班'',
    ADD COLUMN follow_due_at DATETIME NULL COMMENT ''首次接单时约定的跟进时间'',
    ADD COLUMN followed_at DATETIME NULL COMMENT ''接单后超时提醒入队时间'',
    ADD KEY ix_alert_duty_due (status, followed_at, follow_due_at, id)');
PREPARE upgrade_alert_duty FROM @duty_ddl;
EXECUTE upgrade_alert_duty;
DEALLOCATE PREPARE upgrade_alert_duty;

CREATE TABLE IF NOT EXISTS alert_duty_event (
    id BIGINT NOT NULL AUTO_INCREMENT,
    alert_id BIGINT NOT NULL,
    action_type VARCHAR(16) NOT NULL COMMENT 'OFFER 交班，ACCEPT 接班，WITHDRAW 撤回，REASSIGN 转派，FOLLOW 超时跟进',
    actor_id BIGINT NULL COMMENT '操作人，系统跟进留空',
    from_id BIGINT NULL COMMENT '操作前负责人',
    to_id BIGINT NULL COMMENT '交接对象',
    reason VARCHAR(300) NULL COMMENT '交接说明或转派原因',
    event_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY ix_duty_timeline (alert_id, event_time, id),
    CONSTRAINT fk_duty_event_alert FOREIGN KEY (alert_id) REFERENCES alert_data(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='报警值班操作历史';

-- 原提醒版本为 0，保留已回执记录。不同交班申请即使接班人相同，也有各自的投递编号和回执。
SET @duty_notice_ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'alert_delivery' AND column_name = 'duty_version'
), 'DO 0', 'ALTER TABLE alert_delivery
    ADD COLUMN duty_version BIGINT NOT NULL DEFAULT 0 COMMENT ''交接版本，普通提醒为 0'',
    MODIFY COLUMN notify_type TINYINT NOT NULL COMMENT ''1 新报警，4 接单超时，5 处理超时，6 待接班，7 转派'',
    ADD UNIQUE KEY uk_delivery_version (alert_id, user_id, notify_type, duty_version)');
PREPARE upgrade_duty_notice FROM @duty_notice_ddl;
EXECUTE upgrade_duty_notice;
DEALLOCATE PREPARE upgrade_duty_notice;

-- 新唯一键先承接原收件外键，再移除限制重复交班的三列旧键。
SET @duty_old_key = IF(EXISTS (
    SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'alert_delivery' AND index_name = 'uk_delivery_notice'
), 'ALTER TABLE alert_delivery DROP INDEX uk_delivery_notice', 'DO 0');
PREPARE drop_old_notice_key FROM @duty_old_key;
EXECUTE drop_old_notice_key;
DEALLOCATE PREPARE drop_old_notice_key;

-- 普通交接仍需 list + handle。主管需 list + reassign 且在原收件范围内，不自动扩权。
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, perms, create_by, create_time)
SELECT '转派失效负责人报警', m.menu_id, 3, '#', 'F', 'nursing:alertData:reassign', 'admin', NOW()
FROM sys_menu m WHERE m.perms = 'nursing:alertData:list' AND m.menu_type = 'C'
    AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'nursing:alertData:reassign')
ORDER BY m.menu_id LIMIT 1;
