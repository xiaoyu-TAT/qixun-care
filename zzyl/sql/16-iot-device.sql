-- 先完成 08 的房间、床位和老人表。老库只追加智能监测的表、菜单和字典。
SET NAMES utf8mb4;
CREATE TABLE IF NOT EXISTS device (
    id BIGINT NOT NULL AUTO_INCREMENT,
    iot_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    node_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    device_name VARCHAR(64) NOT NULL,
    product_key VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    product_name VARCHAR(128) NOT NULL,
    location_type TINYINT NOT NULL COMMENT '0随身 1固定',
    physical_location_type TINYINT NOT NULL COMMENT '-1老人 0楼层 1房间 2床位',
    binding_location BIGINT NOT NULL,
    device_description VARCHAR(80) NOT NULL COMMENT '绑定路径，按层级存储编号',
    remark VARCHAR(200) NOT NULL COMMENT '绑定时的显示名称',
    managed TINYINT NOT NULL DEFAULT 1 COMMENT '0仅绑定已有设备 1由本系统注册',
    create_by VARCHAR(64) NOT NULL,
    update_by VARCHAR(64),
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_iot_device (iot_id),
    UNIQUE KEY uk_node (node_id),
    UNIQUE KEY uk_device_name (device_name),
    UNIQUE KEY uk_location_product (location_type, physical_location_type, binding_location, product_key),
    KEY ix_device_product (product_key, id),
    CHECK ((location_type = 0 AND physical_location_type = -1)
        OR (location_type = 1 AND physical_location_type IN (0,1,2)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='设备与在住老人或设施的绑定，不保存设备密钥';

CREATE TABLE IF NOT EXISTS device_command (
    id BIGINT NOT NULL AUTO_INCREMENT,
    iot_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    command_name VARCHAR(64) NOT NULL,
    success TINYINT NOT NULL,
    create_by VARCHAR(64) NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY ix_command_time (iot_id, create_time, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='设备服务调用结果';

START TRANSACTION;
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, icon, create_by, create_time)
SELECT '智能监测', 0, 7, 'iot', 'M', 'monitor', 'admin', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE parent_id = 0 AND path = 'iot');

SET @iot = (SELECT menu_id FROM sys_menu WHERE parent_id = 0 AND path = 'iot' AND menu_type = 'M');
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, perms, icon, create_by, create_time)
SELECT '设备管理', @iot, 1, 'device', 'nursing/device/index', 'C', 'nursing:device:list', 'component', 'admin', NOW()
WHERE @iot IS NOT NULL AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE parent_id = @iot AND path = 'device');

SET @device = (SELECT menu_id FROM sys_menu WHERE parent_id = @iot AND path = 'device' AND menu_type = 'C');
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, perms, create_by, create_time)
SELECT a.label, @device, a.seq, '#', 'F', CONCAT('nursing:device:', a.action), 'admin', NOW()
FROM (
    SELECT '查看设备' AS label, 'query' AS action, 1 AS seq
    UNION ALL SELECT '同步产品', 'sync', 2
    UNION ALL SELECT '注册设备', 'add', 3
    UNION ALL SELECT '编辑设备', 'edit', 4
    UNION ALL SELECT '删除或解绑设备', 'remove', 5
    UNION ALL SELECT '门禁开门', 'open', 6
) a
WHERE @device IS NOT NULL AND NOT EXISTS (
    SELECT 1 FROM sys_menu WHERE parent_id = @device AND perms = CONCAT('nursing:device:', a.action)
);

INSERT INTO sys_dict_type (dict_name, dict_type, create_by, create_time)
SELECT '设备类型', 'iot_location_type', 'admin', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'iot_location_type');
INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, create_by, create_time)
SELECT d.seq, d.title, d.val, 'iot_location_type', d.tag, 'admin', NOW()
FROM (
    SELECT 1 AS seq, '随身设备' AS title, '0' AS val, 'success' AS tag
    UNION ALL SELECT 2, '固定设备', '1', 'primary'
) d
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'iot_location_type' AND dict_value = d.val);
COMMIT;
