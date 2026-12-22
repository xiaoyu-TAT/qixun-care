-- 在已初始化若依的项目库执行。保留已有表、菜单和字典配置。
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS nursing_project (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '编号',
    name VARCHAR(100) COMMENT '名称',
    order_no INT COMMENT '排序号',
    unit VARCHAR(50) COMMENT '单位',
    price DECIMAL(10,2) COMMENT '价格',
    image VARCHAR(255) COMMENT '图片',
    nursing_requirement VARCHAR(255) COMMENT '护理要求',
    status INT NOT NULL DEFAULT 1 COMMENT '状态（0：禁用，1：启用）',
    create_by VARCHAR(50) COMMENT '创建人',
    update_by VARCHAR(50) COMMENT '更新人',
    remark VARCHAR(255) COMMENT '备注',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_nursing_project_name (name)
) ENGINE=InnoDB AUTO_INCREMENT=84 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='护理项目表';

START TRANSACTION;

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, icon, create_by, create_time)
SELECT '服务管理', 0, 0, 'nursing', 'M', 'cascader', 'admin', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE parent_id = 0 AND path = 'nursing');

-- 护理业务使用 1 表示启用，与系统的正常停用字典取值相反。
INSERT INTO sys_dict_type (dict_name, dict_type, create_by, create_time)
SELECT '护理状态', 'nursing_status', 'admin', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'nursing_status');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, create_by, create_time)
SELECT d.sort_no, d.label, d.val, 'nursing_status', d.tag, 'admin', NOW()
FROM (
    SELECT 1 AS sort_no, '启用' AS label, '1' AS val, 'success' AS tag
    UNION ALL SELECT 2, '禁用', '0', 'info'
) d
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_data WHERE dict_type = 'nursing_status' AND dict_value = d.val
);

COMMIT;
