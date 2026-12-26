-- 依赖 08 的入住表。所有人员和操作均按编号记录，不复制证件、联系方式或合同正文。
CREATE TABLE IF NOT EXISTS care_task (
    id BIGINT NOT NULL AUTO_INCREMENT,
    check_in_id BIGINT NOT NULL COMMENT '任务所属入住',
    elder_id BIGINT NOT NULL,
    plan_id BIGINT NOT NULL,
    plan_name VARCHAR(255) NOT NULL COMMENT '生成时的计划名称',
    project_id BIGINT NOT NULL,
    project_name VARCHAR(100) NOT NULL COMMENT '生成时的项目名称',
    scheduled_at DATETIME NOT NULL COMMENT '计划执行时间',
    due_at DATETIME NOT NULL COMMENT '超时提醒起点',
    shift_no TINYINT NOT NULL COMMENT '0 零点班，1 八点班，2 十六点班',
    assignee_id BIGINT COMMENT '当前负责人',
    pending_to_id BIGINT COMMENT '交班待确认人，确认前不改变负责人',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '0 待执行，1 已完成，2 异常，3 已作废',
    executed_at DATETIME COMMENT '实际记录时间',
    executor_id BIGINT COMMENT '实际记录人',
    note VARCHAR(500) COMMENT '内部执行备注，家属不可见',
    version INT NOT NULL DEFAULT 0 COMMENT '任务修订号',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_care_slot (check_in_id, project_id, scheduled_at),
    KEY ix_care_day (scheduled_at, id),
    KEY ix_care_owner (assignee_id, status, scheduled_at),
    KEY ix_care_incoming (pending_to_id, status),
    KEY ix_care_due (status, due_at),
    KEY ix_care_stay (check_in_id, status, executed_at),
    CONSTRAINT fk_care_stay FOREIGN KEY (check_in_id) REFERENCES check_in(id),
    CHECK (status BETWEEN 0 AND 3 AND shift_no BETWEEN 0 AND 2 AND due_at >= scheduled_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='按入住和时点保存的护理执行记录';

CREATE TABLE IF NOT EXISTS care_duty (
    check_in_id BIGINT NOT NULL,
    shift_no TINYINT NOT NULL,
    user_id BIGINT NOT NULL,
    operator_id BIGINT NOT NULL,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (check_in_id, shift_no),
    CONSTRAINT fk_care_duty_stay FOREIGN KEY (check_in_id) REFERENCES check_in(id),
    CHECK (shift_no BETWEEN 0 AND 2)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='本次入住的分班负责人';

CREATE TABLE IF NOT EXISTS care_transfer (
    id BIGINT NOT NULL AUTO_INCREMENT,
    task_id BIGINT NOT NULL,
    kind TINYINT NOT NULL COMMENT '0 管理员分配或转派，1 护理员交班，2 按班次自动分配',
    from_user_id BIGINT,
    to_user_id BIGINT NOT NULL,
    operator_id BIGINT NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    confirmed_at DATETIME,
    cancelled_at DATETIME,
    PRIMARY KEY (id),
    KEY ix_care_task_transfer (task_id, id),
    CONSTRAINT fk_care_transfer_task FOREIGN KEY (task_id) REFERENCES care_task(id),
    CHECK (kind BETWEEN 0 AND 2 AND (confirmed_at IS NULL OR cancelled_at IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='任务分配和交班历史';

CREATE TABLE IF NOT EXISTS care_reminder (
    task_id BIGINT NOT NULL,
    kind TINYINT NOT NULL COMMENT '1 执行异常，2 已超时',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (task_id, kind),
    CONSTRAINT fk_care_reminder_task FOREIGN KEY (task_id) REFERENCES care_task(id),
    CHECK (kind IN (1, 2))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='护理工作台站内提醒';
