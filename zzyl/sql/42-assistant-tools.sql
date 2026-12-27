-- 在 08、12、19、25、28、31、32 以及入住合同增量之后执行。迁移账号需 sys_menu 的 SELECT、INSERT。
-- 每项需 nursing:assistant:chat、下列独立按钮和原业务权限，按岗位手动授权，不自动扩大角色范围。
-- tasks：nursing:care:list 及 manage 或 execute（护理员）。alerts：nursing:alertData:list。
-- contracts：nursing:checkIn:query。只读入口与回调均按当前账号、有效角色和可见记录复核。
-- 复用 ix_care_day、ix_care_owner、ix_care_incoming、ix_recipient_inbox、ix_check_in_list 和合同入住关联索引。
-- 仅增加菜单，不修改索引、旧业务数据、历史会话、已有授权及禁用状态。重放不补回撤销的角色授权。
SET NAMES utf8mb4;
START TRANSACTION;
SET @assistant_page = (
    SELECT menu_id FROM sys_menu WHERE component = 'nursing/assistant/index'
      AND menu_type = 'C' AND perms = 'nursing:assistant:chat'
);
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, perms, create_by, create_time)
SELECT x.label, @assistant_page, x.seq, '#', 'F', x.perm, 'admin', NOW() FROM (
    SELECT '助手查询今日护理任务' AS label, 4 AS seq, 'nursing:assistant:tasks' AS perm
    UNION ALL SELECT '助手查询未完成报警', 5, 'nursing:assistant:alerts'
    UNION ALL SELECT '助手查询即将到期合同', 6, 'nursing:assistant:contracts'
) x WHERE @assistant_page IS NOT NULL AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = x.perm);
COMMIT;
