-- 在 15-family-member.sql 和 19-iot-alert.sql 之后执行。
-- 只记录会员与本次入住之间的关系。证件号、联系电话不复制到关联表。
SET NAMES utf8mb4;
CREATE TABLE IF NOT EXISTS family_watch_link (
    id BIGINT NOT NULL AUTO_INCREMENT,
    member_id BIGINT NOT NULL,
    check_in_id BIGINT NOT NULL,
    remark VARCHAR(32) NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_family_stay (member_id, check_in_id),
    CONSTRAINT fk_watch_member FOREIGN KEY (member_id) REFERENCES family_member(id),
    CONSTRAINT fk_watch_stay FOREIGN KEY (check_in_id) REFERENCES check_in(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='本次入住期间的会员家属绑定';
