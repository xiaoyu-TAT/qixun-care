-- 在住管理。根据路径查找目录，保留现有角色授权。
SET NAMES utf8mb4;
START TRANSACTION;

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, icon, create_by, create_time)
SELECT '在住管理', 0, 6, 'liveIn', 'M', 'nested', 'admin', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE parent_id = 0 AND path = 'liveIn');

SET @live = (SELECT menu_id FROM sys_menu WHERE parent_id = 0 AND path = 'liveIn' AND menu_type = 'M');
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, perms, icon, create_by, create_time)
SELECT c.label, @live, c.seq, c.route, CONCAT('nursing/', c.resource, '/index'), 'C',
       CONCAT('elder:', c.resource, ':list'), c.icon, 'admin', NOW()
FROM (
    SELECT '房型设置' AS label, 1 AS seq, 'houseSet' AS route, 'roomType' AS resource, 'component' AS icon
    UNION ALL SELECT '床位预览', 2, 'floor', 'floor', 'tree-table'
) c
WHERE @live IS NOT NULL AND NOT EXISTS (
    SELECT 1 FROM sys_menu WHERE parent_id = @live AND path = c.route
);

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, perms, create_by, create_time)
SELECT CONCAT(r.label, a.label), m.menu_id, r.offset_num + a.seq, '#', 'F',
       CONCAT('elder:', r.resource, ':', a.action), 'admin', NOW()
FROM sys_menu m
JOIN (
    SELECT '房型' AS label, 'roomType' AS resource, 'houseSet' AS route, 0 AS offset_num
    UNION ALL SELECT '楼层', 'floor', 'floor', 0
    UNION ALL SELECT '房间', 'room', 'floor', 4
    UNION ALL SELECT '床位', 'bed', 'floor', 8
) r ON m.path = r.route
CROSS JOIN (
    SELECT '查询' AS label, 'query' AS action, 1 AS seq
    UNION ALL SELECT '新增', 'add', 2
    UNION ALL SELECT '修改', 'edit', 3
    UNION ALL SELECT '删除', 'remove', 4
) a
WHERE m.parent_id = @live AND m.menu_type = 'C'
  AND NOT EXISTS (
    SELECT 1 FROM sys_menu f WHERE f.parent_id = m.menu_id AND f.perms = CONCAT('elder:', r.resource, ':', a.action)
);

INSERT INTO sys_dict_type (dict_name, dict_type, create_by, create_time)
SELECT '房型状态', 'nursing_room_type_status', 'admin', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'nursing_room_type_status');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, create_by, create_time)
SELECT v.seq, v.title, v.val, 'nursing_room_type_status', v.tag, 'admin', NOW()
FROM (
    SELECT 1 AS seq, '启用' AS title, '1' AS val, 'success' AS tag
    UNION ALL SELECT 2, '禁用', '0', 'danger'
) v
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'nursing_room_type_status' AND dict_value = v.val);

COMMIT;
