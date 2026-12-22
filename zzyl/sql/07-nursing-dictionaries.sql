-- 项目、计划和等级可以分别调整标签和样式，保留原有 nursing_status 供旧页面使用。
SET NAMES utf8mb4;
START TRANSACTION;

INSERT INTO sys_dict_type (dict_name, dict_type, create_by, create_time)
SELECT t.title, t.kind, 'admin', NOW()
FROM (
    SELECT '护理项目状态' AS title, 'nursing_project_status' AS kind
    UNION ALL SELECT '护理计划状态', 'nursing_plan_status'
    UNION ALL SELECT '护理等级状态', 'nursing_level_status'
) t
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = t.kind);

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, create_by, create_time)
SELECT v.seq, v.title, v.val, t.dict_type, v.tag, 'admin', NOW()
FROM sys_dict_type t
CROSS JOIN (
    SELECT 1 AS seq, '启用' AS title, '1' AS val, 'success' AS tag
    UNION ALL SELECT 2, '禁用', '0', 'danger'
) v
WHERE t.dict_type IN ('nursing_project_status', 'nursing_plan_status', 'nursing_level_status')
  AND NOT EXISTS (SELECT 1 FROM sys_dict_data d WHERE d.dict_type = t.dict_type AND d.dict_value = v.val);

COMMIT;
