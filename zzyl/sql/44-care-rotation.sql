-- 在 43 之后执行。固定分工沿用 31 的 care_duty，初始空表不改变已有分工和任务。
CREATE TABLE IF NOT EXISTS care_rotation (
    shift_no TINYINT NOT NULL COMMENT '0 零点班，1 八点班，2 十六点班',
    base_user_id BIGINT NOT NULL COMMENT '固定分工的护理员编号，对应 care_duty.user_id',
    day_no TINYINT NOT NULL COMMENT '按上海时间，1 周一至 7 周日',
    user_id BIGINT NOT NULL COMMENT '当日实际值班的护理员编号',
    operator_id BIGINT NOT NULL COMMENT '保存周轮班的操作人编号',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '保存时间',
    PRIMARY KEY (shift_no, base_user_id, day_no),
    UNIQUE KEY uk_rotation_day (day_no, user_id),
    CONSTRAINT ck_rotation_day CHECK (day_no BETWEEN 1 AND 7),
    CONSTRAINT ck_rotation_shift CHECK (shift_no IN (0, 1, 2))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='护理班次每周轮班表';
