-- 依赖 03-nursing-project.sql。按路由查找父菜单，兼容不同的菜单编号。
SET NAMES utf8mb4;
START TRANSACTION;

SET @nursing = (SELECT menu_id FROM sys_menu WHERE parent_id = 0 AND path = 'nursing' AND menu_type = 'M');

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, perms, icon, create_by, create_time)
SELECT '护理项目', @nursing, 1, 'project', 'nursing/project/index', 'C', 'nursing:project:list', 'email', 'admin', NOW()
WHERE @nursing IS NOT NULL AND NOT EXISTS (
    SELECT 1 FROM sys_menu WHERE parent_id = @nursing AND path = 'project'
);

SET @project = (SELECT menu_id FROM sys_menu WHERE parent_id = @nursing AND path = 'project' AND menu_type = 'C');

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, perms, create_by, create_time)
SELECT CONCAT('护理项目', b.label), @project, b.seq, '#', 'F', CONCAT('nursing:project:', b.action), 'admin', NOW()
FROM (
    SELECT 1 AS seq, '查询' AS label, 'query' AS action
    UNION ALL SELECT 2, '新增', 'add'
    UNION ALL SELECT 3, '修改', 'edit'
    UNION ALL SELECT 4, '删除', 'remove'
    UNION ALL SELECT 5, '导出', 'export'
) b
WHERE @project IS NOT NULL AND NOT EXISTS (
    SELECT 1 FROM sys_menu WHERE parent_id = @project AND perms = CONCAT('nursing:project:', b.action)
);

-- 独立的路由练习页，可通过 /nursing/arrange 访问。
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, icon, create_by, create_time)
SELECT '护理安排', @nursing, 2, 'arrange', 'nursing/arrange/index', 'C', 'clipboard', 'admin', NOW()
WHERE @nursing IS NOT NULL AND NOT EXISTS (
    SELECT 1 FROM sys_menu WHERE parent_id = @nursing AND path = 'arrange'
);

COMMIT;
