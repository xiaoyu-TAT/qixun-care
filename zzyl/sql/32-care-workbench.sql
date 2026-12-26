-- 在 04、06、19、31 之后执行。沿用原菜单编号和路径，保留管理员对可见性、权限和调度的调整。
SET NAMES utf8mb4;
START TRANSACTION;
SET @care_root = (SELECT menu_id FROM sys_menu WHERE parent_id = 0 AND path = 'nursing' AND menu_type = 'M');
SET @care_install = NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'nursing:care:execute');

UPDATE sys_menu SET menu_name = '护理工作台', visible = '0', perms = 'nursing:care:list',
                    order_num = 4, update_time = NOW(), update_by = 'admin'
WHERE parent_id = @care_root AND path = 'arrange' AND component = 'nursing/arrange/index'
  AND menu_type = 'C' AND menu_name = '护理安排' AND COALESCE(perms, '') = '' AND update_time IS NULL;
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, perms, icon, create_by, create_time)
SELECT '护理工作台', @care_root, 4, 'arrange', 'nursing/arrange/index', 'C', 'nursing:care:list',
       'clipboard', 'admin', NOW()
WHERE @care_root IS NOT NULL AND NOT EXISTS
      (SELECT 1 FROM sys_menu WHERE parent_id = @care_root AND path = 'arrange');

SET @care_page = (SELECT menu_id FROM sys_menu WHERE parent_id = @care_root AND path = 'arrange'
    AND component = 'nursing/arrange/index' AND menu_type = 'C' AND perms = 'nursing:care:list');
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, perms, create_by, create_time)
SELECT x.label, @care_page, x.seq, '#', 'F', x.perm, 'admin', NOW() FROM (
    SELECT '执行任务与交接班' AS label, 1 AS seq, 'nursing:care:execute' AS perm
    UNION ALL SELECT '全员任务、补排与分工', 2, 'nursing:care:manage'
) x WHERE @care_page IS NOT NULL AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = x.perm);

-- 护理员默认仅可处理本人任务。主管由管理员单独授权，重放时不补回撤销的权限。
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id FROM sys_role r CROSS JOIN sys_menu m
WHERE @care_install AND @care_page IS NOT NULL AND r.role_key = 'iot_nurse' AND r.del_flag = '0'
  AND (m.menu_id IN (@care_root, @care_page) OR (m.parent_id = @care_page AND m.perms = 'nursing:care:execute'))
  AND NOT EXISTS (SELECT 1 FROM sys_role_menu t WHERE t.role_id = r.role_id AND t.menu_id = m.menu_id);

INSERT INTO sys_job (job_name, job_group, invoke_target, cron_expression, misfire_policy,
                     concurrent, status, create_by, create_time, remark)
SELECT '每日护理排期和超时提醒', 'DEFAULT', 'careTaskJob.run', '35 * * * * ?', '3', '1', '0', 'admin', NOW(),
       '每分钟第 35 秒按在住长者的护理计划补排当日任务，检查未完成任务的超时情况'
WHERE NOT EXISTS (SELECT 1 FROM sys_job WHERE REPLACE(TRIM(invoke_target), '()', '') = 'careTaskJob.run');
COMMIT;
