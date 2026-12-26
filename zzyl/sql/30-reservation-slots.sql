-- 在 20、26 之后执行。时段由管理端开放，不预填床位、居民或预约。
SET NAMES utf8mb4;
CREATE TABLE IF NOT EXISTS reservation_slot (
    id BIGINT NOT NULL AUTO_INCREMENT,
    visit_type TINYINT NOT NULL COMMENT '0 参观，1 探访',
    visit_time DATETIME NOT NULL COMMENT '北京时间，半小时一个时段',
    capacity INT NOT NULL,
    booked INT NOT NULL DEFAULT 0 COMMENT '已占名额，取消时返还',
    enabled TINYINT NOT NULL DEFAULT 1,
    revision INT NOT NULL DEFAULT 0 COMMENT '管理端修改版本',
    update_by BIGINT NOT NULL,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_reservation_slot (visit_time, visit_type),
    CHECK (visit_type IN (0, 1) AND enabled IN (0, 1)),
    CHECK (capacity BETWEEN 1 AND 999 AND booked BETWEEN 0 AND capacity)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='家属参观和探访时段';

-- 既有取消记录及早期探访数据不补填入住或类型。手机号仅保留尾号用于核对。
SELECT CONCAT_WS(', ',
    IF(COUNT(IF(column_name = 'slot_id', 1, NULL)), NULL, 'ADD COLUMN slot_id BIGINT NULL'),
    IF(COUNT(IF(column_name = 'visit_type', 1, NULL)), NULL, 'ADD COLUMN visit_type TINYINT NULL'),
    IF(COUNT(IF(column_name = 'check_in_id', 1, NULL)), NULL, 'ADD COLUMN check_in_id BIGINT NULL'),
    IF(COUNT(IF(column_name = 'family_name', 1, NULL)), NULL, 'ADD COLUMN family_name VARCHAR(64) NULL'),
    IF(COUNT(IF(column_name = 'mobile_tail', 1, NULL)), NULL, 'ADD COLUMN mobile_tail CHAR(4) NULL'),
    IF(COUNT(IF(column_name = 'completed_by', 1, NULL)), NULL, 'ADD COLUMN completed_by BIGINT NULL'),
    IF(COUNT(IF(column_name = 'completed_at', 1, NULL)), NULL, 'ADD COLUMN completed_at DATETIME NULL'),
    IF(EXISTS (SELECT 1 FROM information_schema.statistics WHERE table_schema = DATABASE()
               AND table_name = 'reservation' AND index_name = 'idx_reservation_member_slot'), NULL,
       'ADD INDEX idx_reservation_member_slot (member_id, slot_id, status)'),
    IF(EXISTS (SELECT 1 FROM information_schema.key_column_usage WHERE table_schema = DATABASE()
               AND table_name = 'reservation' AND column_name = 'slot_id' AND referenced_table_name = 'reservation_slot'), NULL,
       'ADD CONSTRAINT fk_reservation_slot FOREIGN KEY (slot_id) REFERENCES reservation_slot(id)'),
    IF(EXISTS (SELECT 1 FROM information_schema.key_column_usage WHERE table_schema = DATABASE()
               AND table_name = 'reservation' AND column_name = 'check_in_id' AND referenced_table_name = 'check_in'), NULL,
       'ADD CONSTRAINT fk_reservation_stay FOREIGN KEY (check_in_id) REFERENCES check_in(id)')
) INTO @slot_changes
FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'reservation';
SET @ddl = IF(@slot_changes = '', 'DO 0', CONCAT('ALTER TABLE reservation ', @slot_changes));
PREPARE add_slots FROM @ddl;
EXECUTE add_slots;
DEALLOCATE PREPARE add_slots;

START TRANSACTION;
SET @nursing = (SELECT menu_id FROM sys_menu WHERE parent_id = 0 AND path = 'nursing' AND menu_type = 'M');
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, menu_type, perms, icon, create_by, create_time)
SELECT 7400, '到访预约', @nursing, 12, 'reservation', 'nursing/reservation/index', 'C',
       'nursing:reservation:list', 'date', 'admin', NOW()
WHERE @nursing IS NOT NULL AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE parent_id = @nursing AND path = 'reservation');

SET @reservation = (SELECT menu_id FROM sys_menu WHERE parent_id = @nursing AND path = 'reservation'
                    AND component = 'nursing/reservation/index' AND menu_type = 'C');
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, menu_type, perms, create_by, create_time)
SELECT a.id, a.label, @reservation, a.seq, '#', 'F', CONCAT('nursing:reservation:', a.action), 'admin', NOW()
FROM (
    SELECT 7401 AS id, '维护预约时段' AS label, 1 AS seq, 'edit' AS action
    UNION ALL SELECT 7402, '确认到访', 2, 'complete'
) a
WHERE @reservation IS NOT NULL AND NOT EXISTS (
    SELECT 1 FROM sys_menu WHERE parent_id = @reservation AND perms = CONCAT('nursing:reservation:', a.action)
);
COMMIT;
