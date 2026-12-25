-- 在已有服务管理目录下注册护理等级、护理计划及各自的按钮权限。
SET NAMES utf8mb4;
START TRANSACTION;

SET @nursing = (SELECT menu_id FROM sys_menu WHERE parent_id = 0 AND path = 'nursing' AND menu_type = 'M');

-- 保留 04 脚本注册的护理安排路由，仅隐藏尚未由管理员调整的侧栏入口。
UPDATE sys_menu SET visible = '1'
WHERE parent_id = @nursing AND path = 'arrange' AND component = 'nursing/arrange/index'
  AND menu_name = '护理安排' AND menu_type = 'C' AND visible = '0' AND update_time IS NULL;

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, perms, icon, create_by, create_time)
SELECT m.label, @nursing, m.seq, m.route, CONCAT('nursing/', m.route, '/index'), 'C',
       CONCAT('nursing:', m.route, ':list'), m.icon, 'admin', NOW()
FROM (
    SELECT '护理等级' AS label, 2 AS seq, 'level' AS route, 'monitor' AS icon
    UNION ALL SELECT '护理计划', 3, 'plan', 'date'
) m
WHERE @nursing IS NOT NULL AND NOT EXISTS (
    SELECT 1 FROM sys_menu WHERE parent_id = @nursing AND path = m.route
);

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, perms, create_by, create_time)
SELECT CONCAT(m.menu_name, b.label), m.menu_id, b.seq, '#', 'F', CONCAT('nursing:', m.path, ':', b.action),
       'admin', NOW()
FROM sys_menu m
CROSS JOIN (
    SELECT 1 AS seq, '查询' AS label, 'query' AS action
    UNION ALL SELECT 2, '新增', 'add'
    UNION ALL SELECT 3, '修改', 'edit'
    UNION ALL SELECT 4, '删除', 'remove'
    UNION ALL SELECT 5, '导出', 'export'
) b
WHERE m.parent_id = @nursing AND m.menu_type = 'C' AND m.path IN ('level', 'plan')
  AND NOT EXISTS (
    SELECT 1 FROM sys_menu f WHERE f.parent_id = m.menu_id AND f.perms = CONCAT('nursing:', m.path, ':', b.action)
);

COMMIT;
