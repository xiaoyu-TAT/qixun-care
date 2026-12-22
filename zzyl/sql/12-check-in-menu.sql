-- 仅开放入住查询、新增和查看，避免绕过事务直接编辑入住、合同或费用表。
SET NAMES utf8mb4;
START TRANSACTION;

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, icon, create_by, create_time)
SELECT '入退管理', 0, 5, 'enterQuit', 'M', 'example', 'admin', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE parent_id = 0 AND path = 'enterQuit');

SET @root_id = (SELECT menu_id FROM sys_menu WHERE parent_id = 0 AND path = 'enterQuit' AND menu_type = 'M');
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, perms, icon, create_by, create_time)
SELECT '入住办理', @root_id, 1, 'checkIn', 'nursing/checkIn/index', 'C', 'nursing:checkIn:list', 'form', 'admin', NOW()
WHERE @root_id IS NOT NULL AND NOT EXISTS (
    SELECT 1 FROM sys_menu WHERE parent_id = @root_id AND path = 'checkIn'
);

SET @entry = (SELECT menu_id FROM sys_menu WHERE parent_id = @root_id AND path = 'checkIn' AND menu_type = 'C');
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, perms, create_by, create_time)
SELECT b.label, @entry, b.seq, '#', 'F', b.perm, 'admin', NOW()
FROM (
    SELECT '查看入住详情' AS label, 1 AS seq, 'nursing:checkIn:query' AS perm
    UNION ALL SELECT '发起入住申请', 2, 'nursing:checkIn:add'
) b
WHERE @entry IS NOT NULL AND NOT EXISTS (
    SELECT 1 FROM sys_menu WHERE parent_id = @entry AND perms = b.perm
);

COMMIT;
