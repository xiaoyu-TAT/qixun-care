-- 22 号可选目录将 TIME 写入 VARCHAR(50)，历史值为 HH:MM:SS。
-- 仅补齐原样保留的多次明细。示例时点不作为其他计划的推算规则。
SET NAMES utf8mb4;

UPDATE nursing_project_plan d
JOIN (
    SELECT p.id AS plan_id, j.id AS project_id, s.cycle, s.frequency, s.old_time, s.new_time
    FROM (
        SELECT '自主生活支持' AS plan_name, '衣物清洗' AS project_name, 1 AS cycle, 2 AS frequency,
               '09:30:00' AS old_time, '1/4@09:30' AS new_time
        UNION ALL SELECT '生活协助计划', '洗发护理', 1, 2, '10:00:00', '1/4@10:00'
        UNION ALL SELECT '生活协助计划', '协助沐浴', 1, 2, '15:30:00', '2/5@15:30'
        UNION ALL SELECT '生活协助计划', '修剪指甲', 2, 2, '10:30:00', '1/15@10:30'
        UNION ALL SELECT '生活协助计划', '衣物清洗', 1, 3, '09:00:00', '1/3/5@09:00'
        UNION ALL SELECT '日常起居与活动陪护', '协助进餐', 0, 3, '07:40:00', '07:40,11:40,17:40'
        UNION ALL SELECT '日常起居与活动陪护', '协助沐浴', 1, 2, '14:30:00', '2/5@14:30'
        UNION ALL SELECT '日常起居与活动陪护', '衣物清洗', 1, 3, '09:15:00', '1/3/5@09:15'
        UNION ALL SELECT '日常起居与活动陪护', '陪伴谈心', 1, 2, '16:10:00', '3/6@16:10'
        UNION ALL SELECT '日常起居与活动陪护', '康复活动陪护', 1, 3, '10:00:00', '1/3/5@10:00'
        UNION ALL SELECT '全日生活照料', '协助进餐', 0, 3, '07:30:00', '07:30,11:30,17:30'
        UNION ALL SELECT '全日生活照料', '洗发护理', 1, 2, '09:40:00', '1/4@09:40'
        UNION ALL SELECT '全日生活照料', '协助沐浴', 1, 2, '14:00:00', '2/5@14:00'
        UNION ALL SELECT '全日生活照料', '修剪指甲', 2, 2, '10:20:00', '1/15@10:20'
        UNION ALL SELECT '全日生活照料', '陪伴谈心', 1, 3, '15:40:00', '1/3/5@15:40'
        UNION ALL SELECT '全日生活照料', '翻身拍背', 0, 3, '08:30:00', '08:30,14:30,20:30'
        UNION ALL SELECT '床旁专护计划', '协助进餐', 0, 3, '07:20:00', '07:20,11:20,17:20'
        UNION ALL SELECT '床旁专护计划', '整理床铺', 0, 2, '08:00:00', '08:00,16:00'
        UNION ALL SELECT '床旁专护计划', '洗发护理', 1, 2, '10:00:00', '1/4@10:00'
        UNION ALL SELECT '床旁专护计划', '修剪指甲', 2, 2, '10:30:00', '1/15@10:30'
        UNION ALL SELECT '床旁专护计划', '翻身拍背', 0, 6, '06:00:00', '06:00,09:30,12:30,15:50,19:30,22:00'
    ) s
    JOIN nursing_plan p ON CAST(p.plan_name AS BINARY) = CAST(s.plan_name AS BINARY) AND p.create_by = 1
    -- 同名的院内草稿可能使用同样的首时点，须同时匹配 22 号目录的原始分级。
    JOIN (
        SELECT 2 AS seq, '自主生活支持' AS name, '四级护理等级' AS level_name, '以自主生活为主，提供床铺整理、衣物洗护和定期陪伴。' AS detail
        UNION ALL SELECT 3, '生活协助计划', '三级护理等级', '协助日常洗漱、更衣和沐浴，安排定期洗发、修甲和衣物收送。'
        UNION ALL SELECT 4, '日常起居与活动陪护', '二级护理等级', '日常协助用餐、清洁和沐浴，按周安排活动陪护及谈心。'
        UNION ALL SELECT 5, '全日生活照料', '一级护理等级', '早晚协助个人清洁，三餐提供进餐支持，按照护安排协助更换卧位。'
        UNION ALL SELECT 6, '床旁专护计划', '特级护理等级', '以床旁照护为主，分时段安排进餐、清洁、体位照护及床品整理。'
    ) catalog ON p.sort_no = catalog.seq AND CAST(p.plan_name AS BINARY) = CAST(catalog.name AS BINARY)
        AND p.remark IS NULL
    JOIN nursing_level l ON l.plan_id = p.id AND l.create_by = 1
        AND CAST(l.name AS BINARY) = CAST(catalog.level_name AS BINARY)
        AND CAST(l.description AS BINARY) = CAST(catalog.detail AS BINARY)
    -- 导入时限定本批新增计划
    JOIN nursing_project j ON CAST(j.name AS BINARY) = CAST(s.project_name AS BINARY)
) seed ON d.plan_id = seed.plan_id AND d.project_id = seed.project_id
    AND d.execute_cycle = seed.cycle AND d.execute_frequency = seed.frequency
    AND CAST(d.execute_time AS BINARY) = CAST(seed.old_time AS BINARY)
    AND d.create_by = 1 AND d.update_by IS NULL AND d.remark IS NULL
SET d.execute_time = seed.new_time;
