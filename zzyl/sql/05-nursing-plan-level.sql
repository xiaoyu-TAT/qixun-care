-- 先执行 03-nursing-project.sql。先建主表，再创建两个引用计划的表。
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS nursing_plan (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '编号',
    sort_no INT COMMENT '排序号',
    plan_name VARCHAR(255) NOT NULL COMMENT '名称',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '状态（0：禁用，1：启用）',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    create_by BIGINT COMMENT '创建人编号',
    update_by BIGINT COMMENT '更新人编号',
    remark VARCHAR(255) COMMENT '备注',
    PRIMARY KEY (id),
    UNIQUE KEY uk_nursing_plan_name (plan_name)
) ENGINE=InnoDB AUTO_INCREMENT=129 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='护理计划表';

CREATE TABLE IF NOT EXISTS nursing_project_plan (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '编号',
    plan_id BIGINT NOT NULL COMMENT '计划编号',
    project_id BIGINT NOT NULL COMMENT '项目编号',
    execute_time VARCHAR(50) NOT NULL COMMENT '计划执行时间',
    execute_cycle INT NOT NULL COMMENT '执行周期（0：天，1：周，2：月）',
    execute_frequency INT NOT NULL COMMENT '执行频次',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    create_by BIGINT COMMENT '创建人编号',
    update_by BIGINT COMMENT '更新人编号',
    remark VARCHAR(255) COMMENT '备注',
    PRIMARY KEY (id),
    UNIQUE KEY uk_plan_project (plan_id, project_id),
    CONSTRAINT fk_schedule_plan FOREIGN KEY (plan_id) REFERENCES nursing_plan (id) ON DELETE CASCADE,
    CONSTRAINT fk_schedule_project FOREIGN KEY (project_id) REFERENCES nursing_project (id)
) ENGINE=InnoDB AUTO_INCREMENT=1727 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='护理计划和项目关联表';

CREATE TABLE IF NOT EXISTS nursing_level (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    name VARCHAR(50) NOT NULL COMMENT '等级名称',
    plan_id BIGINT NOT NULL COMMENT '护理计划ID',
    fee DECIMAL(10,2) NOT NULL COMMENT '护理费用',
    status TINYINT(1) NOT NULL DEFAULT 1 COMMENT '状态（0：禁用，1：启用）',
    description VARCHAR(255) COMMENT '等级说明',
    remark VARCHAR(255) COMMENT '备注',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    create_by BIGINT COMMENT '创建人编号',
    update_by BIGINT COMMENT '更新人编号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_nursing_level_name (name),
    UNIQUE KEY uk_nursing_level_plan (plan_id),
    CONSTRAINT fk_level_plan FOREIGN KEY (plan_id) REFERENCES nursing_plan (id)
) ENGINE=InnoDB AUTO_INCREMENT=76 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='护理等级表';
