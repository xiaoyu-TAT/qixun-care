-- 复用护理管理目录，普通岗位由管理员分别授予聊天及数据查询权限。
SET NAMES utf8mb4;
START TRANSACTION;
SET @nursing = (SELECT menu_id FROM sys_menu WHERE parent_id = 0 AND path = 'nursing' AND menu_type = 'M');
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, perms, icon, create_by, create_time)
SELECT '栖巡护理助手', @nursing, 9, 'assistant', 'nursing/assistant/index', 'C',
       'nursing:assistant:chat', 'message', 'admin', NOW()
WHERE @nursing IS NOT NULL AND NOT EXISTS (
    SELECT 1 FROM sys_menu WHERE parent_id = @nursing AND path = 'assistant'
);

SET @assistant = (SELECT menu_id FROM sys_menu WHERE parent_id = @nursing AND path = 'assistant'
                  AND component = 'nursing/assistant/index' AND menu_type = 'C');
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, perms, create_by, create_time)
SELECT a.label, @assistant, a.seq, '#', 'F', CONCAT('nursing:assistant:', a.action), 'admin', NOW()
FROM (
    SELECT '查询探访预约' AS label, 1 AS seq, 'reservation' AS action
    UNION ALL SELECT '查询老人基本信息', 2, 'basic'
    UNION ALL SELECT '查询老人健康评估', 3, 'health'
) a
WHERE @assistant IS NOT NULL AND NOT EXISTS (
    SELECT 1 FROM sys_menu WHERE parent_id = @assistant AND perms = CONCAT('nursing:assistant:', a.action)
);
COMMIT;
