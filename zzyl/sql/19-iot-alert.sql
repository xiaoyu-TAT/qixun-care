-- 第 15 章。在 18-smart-bed.sql 后执行。规则变更会开始新的统计周期，历史报警保留处理时的快照。
SET NAMES utf8mb4;
CREATE TABLE IF NOT EXISTS alert_rule (
    id BIGINT NOT NULL AUTO_INCREMENT,
    alert_rule_name VARCHAR(80) NOT NULL,
    product_key VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    product_name VARCHAR(128) NOT NULL,
    module_id VARCHAR(128) COLLATE utf8mb4_bin NOT NULL,
    module_name VARCHAR(128) NOT NULL,
    function_id VARCHAR(128) COLLATE utf8mb4_bin NOT NULL,
    function_name VARCHAR(255) NOT NULL,
    iot_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '-1 表示本产品的全部设备',
    device_name VARCHAR(64) NOT NULL,
    alert_data_type TINYINT NOT NULL COMMENT '0 老人异常，1 设备异常',
    operator VARCHAR(2) NOT NULL,
    `value` DECIMAL(18,6) NOT NULL,
    duration INT NOT NULL,
    alert_effective_period VARCHAR(17) NOT NULL,
    alert_silent_period INT NOT NULL,
    status TINYINT NOT NULL DEFAULT 1,
    revision INT NOT NULL DEFAULT 1,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by VARCHAR(64) NOT NULL,
    update_by VARCHAR(64),
    PRIMARY KEY (id),
    UNIQUE KEY uk_alert_name (alert_rule_name),
    KEY ix_rule_product (product_key, status),
    CHECK (status IN (0,1) AND alert_data_type IN (0,1) AND duration > 0 AND alert_silent_period >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='报警规则';

-- 一次异常对应一个事件，接收关系单独保存，所有接收人共享同一份处理结果。
CREATE TABLE IF NOT EXISTS alert_data (
    id BIGINT NOT NULL AUTO_INCREMENT,
    alert_rule_id BIGINT NOT NULL,
    revision INT NOT NULL,
    alert_rule_name VARCHAR(80) NOT NULL,
    period_at DATETIME NOT NULL COMMENT '上报所属分钟的起点',
    alarm_time DATETIME(3) NOT NULL,
    device_id BIGINT NOT NULL,
    binding_version INT NOT NULL,
    iot_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    device_name VARCHAR(64) NOT NULL,
    product_key VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    product_name VARCHAR(128) NOT NULL,
    function_id VARCHAR(128) NOT NULL,
    function_name VARCHAR(255) NOT NULL,
    access_location VARCHAR(200) NOT NULL,
    location_type TINYINT NOT NULL,
    physical_location_type TINYINT NOT NULL,
    device_description VARCHAR(80) NOT NULL,
    elder_id BIGINT NOT NULL DEFAULT 0 COMMENT '设备异常不关联住户，取 0',
    data_value VARCHAR(512) NOT NULL,
    alert_reason VARCHAR(500) NOT NULL,
    type TINYINT NOT NULL,
    status TINYINT NOT NULL DEFAULT 0,
    processing_result VARCHAR(500),
    processor_id BIGINT,
    processor_name VARCHAR(64),
    processing_time DATETIME,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_alert_period (alert_rule_id, revision, device_id, binding_version, elder_id, period_at),
    KEY ix_pending_device (device_id, binding_version, status),
    KEY ix_alert_time (create_time, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='报警与处理记录';

CREATE TABLE IF NOT EXISTS alert_recipient (
    alert_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    PRIMARY KEY (alert_id, user_id),
    KEY ix_recipient_inbox (user_id, alert_id),
    CONSTRAINT fk_recipient_event FOREIGN KEY (alert_id) REFERENCES alert_data(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='报警接收范围';

CREATE TABLE IF NOT EXISTS nursing_elder (
    elder_id BIGINT NOT NULL,
    nursing_id BIGINT NOT NULL,
    PRIMARY KEY (elder_id, nursing_id),
    CONSTRAINT fk_watch_elder FOREIGN KEY (elder_id) REFERENCES elder(id),
    CONSTRAINT fk_watch_nurse FOREIGN KEY (nursing_id) REFERENCES sys_user(user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='在住老人的负责护理员';

START TRANSACTION;
SET @iot = (SELECT menu_id FROM sys_menu WHERE parent_id = 0 AND path = 'iot' AND menu_type = 'M');
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, perms, icon, create_by, create_time)
SELECT x.title, @iot, x.seq, x.route, CONCAT('nursing/', x.route, '/index'), 'C',
       CONCAT('nursing:', x.route, ':list'), x.icon, 'admin', NOW()
FROM (
    SELECT '报警规则' AS title, 3 AS seq, 'alertRule' AS route, 'edit' AS icon
    UNION ALL SELECT '报警记录', 4, 'alertData', 'message'
) x WHERE @iot IS NOT NULL AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE parent_id = @iot AND path = x.route);

SET @rules = (SELECT menu_id FROM sys_menu WHERE parent_id = @iot AND path = 'alertRule' AND menu_type = 'C');
SET @events = (SELECT menu_id FROM sys_menu WHERE parent_id = @iot AND path = 'alertData' AND menu_type = 'C');
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, perms, create_by, create_time)
SELECT x.title, x.parent, x.seq, '#', 'F', x.perm, 'admin', NOW() FROM (
    SELECT '新增规则' AS title, @rules AS parent, 1 AS seq, 'nursing:alertRule:add' AS perm
    UNION ALL SELECT '编辑或启停规则', @rules, 2, 'nursing:alertRule:edit'
    UNION ALL SELECT '删除规则', @rules, 3, 'nursing:alertRule:remove'
    UNION ALL SELECT '分配护理员', @rules, 4, 'nursing:alertRule:assign'
    UNION ALL SELECT '处理报警', @events, 1, 'nursing:alertData:handle'
) x WHERE x.parent IS NOT NULL AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = x.perm);

-- 两个接收角色只获得报警记录及处理权限。用户由管理员按岗位分配。
INSERT INTO sys_role (role_name, role_key, role_sort, data_scope, status, create_by, create_time, remark)
SELECT x.title, x.role_key, x.seq, '5', '0', 'admin', NOW(), '智能监测报警接收角色'
FROM (SELECT '护理员' AS title, 'iot_nurse' AS role_key, 8 AS seq
      UNION ALL SELECT '维修工', 'iot_repair', 9) x
WHERE NOT EXISTS (SELECT 1 FROM sys_role r WHERE r.role_key = x.role_key);
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id FROM sys_role r CROSS JOIN sys_menu m
WHERE r.role_key IN ('iot_nurse', 'iot_repair') AND r.del_flag = '0'
    AND (m.menu_id IN (@iot, @events) OR m.perms = 'nursing:alertData:handle')
    AND NOT EXISTS (SELECT 1 FROM sys_role_menu t WHERE t.role_id = r.role_id AND t.menu_id = m.menu_id);

INSERT INTO sys_job (job_name, job_group, invoke_target, cron_expression, misfire_policy,
                     concurrent, status, create_by, create_time, remark)
SELECT '智能设备报警判断', 'DEFAULT', 'iotAlertTask.evaluate', '5 * * * * ?', '3', '1', '0', 'admin', NOW(),
       '每分钟第 5 秒检查上一完整分钟的各设备最新数据'
WHERE NOT EXISTS (SELECT 1 FROM sys_job WHERE REPLACE(TRIM(invoke_target), '()', '') = 'iotAlertTask.evaluate');
COMMIT;
