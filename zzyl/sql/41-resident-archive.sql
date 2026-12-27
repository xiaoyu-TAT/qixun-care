-- MySQL 8，在 08、12、14、27、28、31、33、34 及其前置增量之后执行。
-- 执行账号需能读取 information_schema.statistics，对以下业务表建索引并读写 sys_menu。
-- 仅新增索引和入口，不更新业务记录、不回填历史外键、不替换已有菜单、不自动给角色授权。
-- 入口需 nursing:archive:list + nursing:checkIn:list。历次入住、基本资料及合同需 nursing:checkIn:query。
-- 其余栏目分别沿用 nursing:care:list、nursing:insights:list（另需护理查看）、
-- nursing:alertData:list、nursing:healthAssessment:list、nursing:order:list 及各自人员范围。
-- 历次入住按 elder_id 查找；个人评估仅按完整证件匹配。普通报警不能按时间推断入住。
-- 现有合同、护理、交接、收件、订单、账单索引继续使用。大表新增索引请安排维护窗口。
SET NAMES utf8mb4;

SET @archive_ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.statistics WHERE table_schema = DATABASE()
        AND table_name = 'check_in' AND index_name = 'ix_archive_stays'
), 'DO 0', 'ALTER TABLE check_in ADD INDEX ix_archive_stays (elder_id, create_time, id)');
PREPARE archive_change FROM @archive_ddl;
EXECUTE archive_change;
DEALLOCATE PREPARE archive_change;

SET @archive_ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.statistics WHERE table_schema = DATABASE()
        AND table_name = 'health_assessment' AND index_name = 'ix_archive_assessments'
), 'DO 0', 'ALTER TABLE health_assessment ADD INDEX ix_archive_assessments (id_card, assessment_time, id)');
PREPARE archive_change FROM @archive_ddl;
EXECUTE archive_change;
DEALLOCATE PREPARE archive_change;

SET @archive_ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.statistics WHERE table_schema = DATABASE()
        AND table_name = 'alert_data' AND index_name = 'ix_archive_alerts'
), 'DO 0', 'ALTER TABLE alert_data ADD INDEX ix_archive_alerts (report_check_in_id, elder_id, id)');
PREPARE archive_change FROM @archive_ddl;
EXECUTE archive_change;
DEALLOCATE PREPARE archive_change;

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, is_cache, menu_type, perms, icon, create_by, create_time)
SELECT '长者档案', m.menu_id, 5, 'archive', 'nursing/archive/index', 1, 'C',
       'nursing:archive:list', 'documentation', 'admin', NOW()
FROM sys_menu m
WHERE m.parent_id = 0 AND m.menu_type = 'M' AND m.path = 'enterQuit'
    AND NOT EXISTS (SELECT 1 FROM sys_menu x WHERE (x.parent_id = m.menu_id AND x.path = 'archive')
                    OR x.perms = 'nursing:archive:list' OR x.component = 'nursing/archive/index')
ORDER BY m.menu_id LIMIT 1;
