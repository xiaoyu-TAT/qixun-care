-- 在 12-check-in-menu.sql 之后执行。已有库只新增评估记录和权限，不导入报告。
SET NAMES utf8mb4;
CREATE TABLE IF NOT EXISTS health_assessment (
    id BIGINT NOT NULL AUTO_INCREMENT,
    elder_name VARCHAR(50) NOT NULL,
    id_card CHAR(18) NOT NULL,
    birth_date DATE NOT NULL,
    age SMALLINT UNSIGNED NOT NULL,
    gender TINYINT NOT NULL COMMENT '0男 1女',
    health_score DECIMAL(5,2) NOT NULL,
    risk_level VARCHAR(16) NOT NULL,
    suggestion_for_admission TINYINT NOT NULL COMMENT '0建议 1不建议',
    nursing_level_name VARCHAR(32) NOT NULL,
    admission_status TINYINT NOT NULL DEFAULT 1 COMMENT '0已入住 1未入住',
    total_check_date DATE NOT NULL,
    physical_exam_institution VARCHAR(100) NOT NULL,
    physical_report_url VARCHAR(255) NOT NULL,
    assessment_time DATETIME NOT NULL,
    report_summary TEXT NOT NULL,
    disease_risk JSON NOT NULL,
    abnormal_analysis JSON NOT NULL,
    system_score JSON NOT NULL,
    create_by VARCHAR(64) NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_by VARCHAR(64),
    update_time DATETIME,
    remark VARCHAR(500),
    PRIMARY KEY (id),
    UNIQUE KEY uk_health_report (physical_report_url),
    KEY idx_health_time (assessment_time, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='健康评估';

START TRANSACTION;
SET @root_id = (SELECT menu_id FROM sys_menu WHERE parent_id = 0 AND path = 'enterQuit' AND menu_type = 'M');
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, perms, icon, create_by, create_time)
SELECT '健康评估', @root_id, 2, 'healthAssessment', 'nursing/healthAssessment/index', 'C',
       'nursing:healthAssessment:list', 'chart', 'admin', NOW()
WHERE @root_id IS NOT NULL AND NOT EXISTS (
    SELECT 1 FROM sys_menu WHERE parent_id = @root_id AND path = 'healthAssessment'
);

SET @entry = (SELECT menu_id FROM sys_menu WHERE parent_id = @root_id AND path = 'healthAssessment' AND menu_type = 'C');
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, perms, create_by, create_time)
SELECT b.label, @entry, b.seq, '#', 'F', b.perm, 'admin', NOW()
FROM (
    SELECT '查看评估详情' AS label, 1 AS seq, 'nursing:healthAssessment:query' AS perm
    UNION ALL SELECT '发起健康评估', 2, 'nursing:healthAssessment:add'
) b
WHERE @entry IS NOT NULL AND NOT EXISTS (
    SELECT 1 FROM sys_menu WHERE parent_id = @entry AND perms = b.perm
);
COMMIT;
