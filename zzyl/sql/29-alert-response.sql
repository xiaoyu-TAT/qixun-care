-- 在 28-alert-claim.sql 之后执行。历史报警没有约定的接单时限，升级时不补发。
SET NAMES utf8mb4;
CREATE TABLE IF NOT EXISTS alert_response (
    alert_id BIGINT NOT NULL,
    deadline_at DATETIME NOT NULL COMMENT '生成报警时确定的接单截止时间',
    escalated_at DATETIME DEFAULT NULL COMMENT '升级提醒入队时间',
    PRIMARY KEY (alert_id),
    KEY ix_response_due (escalated_at, deadline_at),
    CONSTRAINT fk_response_alert FOREIGN KEY (alert_id) REFERENCES alert_data(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='报警接单时限';
