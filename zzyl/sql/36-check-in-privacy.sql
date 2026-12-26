-- 在 12 之后执行。只添加按钮，不自动授予普通角色。
SET NAMES utf8mb4;
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, perms, create_by, create_time)
SELECT '查看完整入住资料', m.menu_id, 3, '#', 'F', 'nursing:checkIn:sensitive', 'admin', NOW()
FROM sys_menu m WHERE m.menu_type = 'C' AND m.perms = 'nursing:checkIn:list'
    AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'nursing:checkIn:sensitive')
ORDER BY m.menu_id LIMIT 1;
