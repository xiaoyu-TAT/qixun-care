-- 在 32 后执行。保留既有路由与角色配置，照护分析、生成摘要和全院运营应分别授权。
SET NAMES utf8mb4;
START TRANSACTION;
SET @insights_root = (SELECT menu_id FROM sys_menu WHERE parent_id = 0 AND path = 'nursing' AND menu_type = 'M');
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, perms, icon, create_by, create_time)
SELECT '照护分析', @insights_root, 8, 'insights', 'nursing/insights/index', 'C',
       'nursing:insights:list', 'chart', 'admin', NOW()
WHERE @insights_root IS NOT NULL AND NOT EXISTS (SELECT 1 FROM sys_menu
    WHERE (parent_id = @insights_root AND path = 'insights') OR perms = 'nursing:insights:list');

SET @insights_page = (SELECT menu_id FROM sys_menu WHERE parent_id = @insights_root AND path = 'insights'
    AND component = 'nursing/insights/index' AND menu_type = 'C' AND perms = 'nursing:insights:list');
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, perms, create_by, create_time)
SELECT x.label, @insights_page, x.seq, '#', 'F', x.perm, 'admin', NOW() FROM (
    SELECT '生成摘要重点' AS label, 1 AS seq, 'nursing:insights:summarize' AS perm
    UNION ALL SELECT '全院运营统计', 2, 'nursing:insights:operations'
) x WHERE @insights_page IS NOT NULL AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = x.perm);
COMMIT;
