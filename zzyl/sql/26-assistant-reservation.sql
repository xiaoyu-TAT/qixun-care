-- 在 08-residence.sql、15-family-member.sql 之后执行。
-- 原记录只有家属和取消时间，新增字段保留空值，避免将历史记录误判为待探访。
SET NAMES utf8mb4;
SELECT CONCAT_WS(', ',
    IF(COUNT(IF(column_name = 'elder_id', 1, NULL)), NULL,
       'ADD COLUMN elder_id BIGINT NULL COMMENT ''被探访的老人'''),
    IF(COUNT(IF(column_name = 'visitor_name', 1, NULL)), NULL,
       'ADD COLUMN visitor_name VARCHAR(64) NULL COMMENT ''探访人姓名'''),
    IF(COUNT(IF(column_name = 'visit_time', 1, NULL)), NULL,
       'ADD COLUMN visit_time DATETIME NULL COMMENT ''预约探访时间'''),
    IF(COUNT(IF(column_name = 'status', 1, NULL)), NULL,
       'ADD COLUMN status TINYINT NULL COMMENT ''探访状态（0已预约 1已完成 2已取消）'''),
    IF(EXISTS (SELECT 1 FROM information_schema.statistics
               WHERE table_schema = DATABASE() AND table_name = 'reservation'
                 AND index_name = 'idx_reservation_visit'), NULL,
       'ADD INDEX idx_reservation_visit (status, visit_time)'),
    IF(EXISTS (SELECT 1 FROM information_schema.key_column_usage
               WHERE table_schema = DATABASE() AND table_name = 'reservation'
                 AND column_name = 'elder_id' AND referenced_table_name = 'elder'), NULL,
       'ADD CONSTRAINT fk_reservation_elder FOREIGN KEY (elder_id) REFERENCES elder (id)')
) INTO @reservation_changes
FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name = 'reservation';

SET @upgrade = IF(@reservation_changes = '', 'DO 0', CONCAT('ALTER TABLE reservation ', @reservation_changes));
PREPARE upgrade_reservation FROM @upgrade;
EXECUTE upgrade_reservation;
DEALLOCATE PREPARE upgrade_reservation;
