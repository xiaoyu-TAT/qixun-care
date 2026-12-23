-- 在 16-iot-device.sql 之后执行。记录每次绑定的起点，避免迟到消息归入新位置。
SET NAMES utf8mb4;
SET @add_binding = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'device' AND column_name = 'binding_time'
), 'SELECT 1', 'ALTER TABLE device ADD binding_time DATETIME NULL, ADD binding_version INT NOT NULL DEFAULT 1');
PREPARE add_binding FROM @add_binding;
EXECUTE add_binding;
DEALLOCATE PREPARE add_binding;
UPDATE device SET binding_time = create_time, update_time = update_time WHERE binding_time IS NULL;

CREATE TABLE IF NOT EXISTS device_data (
    id BIGINT NOT NULL AUTO_INCREMENT,
    device_id BIGINT NOT NULL,
    binding_version INT NOT NULL,
    iot_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    device_name VARCHAR(64) NOT NULL,
    product_key VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    product_name VARCHAR(128) NOT NULL,
    service_id VARCHAR(128) COLLATE utf8mb4_bin NOT NULL,
    function_id VARCHAR(128) COLLATE utf8mb4_bin NOT NULL,
    access_location VARCHAR(200) NOT NULL,
    location_type TINYINT NOT NULL,
    physical_location_type TINYINT NOT NULL,
    binding_location BIGINT NOT NULL,
    device_description VARCHAR(80) NOT NULL,
    data_value VARCHAR(512) NOT NULL,
    alarm_time DATETIME(3) NOT NULL COMMENT '设备上报时间，上海时间',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_report (iot_id, service_id, function_id, alarm_time),
    KEY ix_data_latest (device_id, binding_version, service_id, function_id, alarm_time),
    KEY ix_data_function_time (function_id, alarm_time, id),
    KEY ix_data_time (alarm_time, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='设备上报与当时的绑定快照';

SET @iot = (SELECT menu_id FROM sys_menu WHERE parent_id = 0 AND path = 'iot' AND menu_type = 'M');
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, perms, icon, create_by, create_time)
SELECT '设备数据', @iot, 2, 'data', 'nursing/deviceData/index', 'C', 'nursing:data:list', 'chart', 'admin', NOW()
WHERE @iot IS NOT NULL AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE parent_id = @iot AND path = 'data');
