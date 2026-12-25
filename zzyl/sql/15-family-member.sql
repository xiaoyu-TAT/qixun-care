-- 微信身份区分大小写，首次登录无需手机号。早期已建表的库按 21-member-phone-optional.sql 升级。
SET NAMES utf8mb4;
CREATE TABLE IF NOT EXISTS family_member (
    id BIGINT NOT NULL AUTO_INCREMENT,
    open_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    name VARCHAR(64) NOT NULL,
    phone VARCHAR(20) DEFAULT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_member_open_id (open_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='小程序家属';

-- 家属端按取消时间统计当日取消次数。未取消的预约不填写取消时间。
CREATE TABLE IF NOT EXISTS reservation (
    id BIGINT NOT NULL AUTO_INCREMENT,
    member_id BIGINT NOT NULL,
    cancel_time DATETIME DEFAULT NULL,
    PRIMARY KEY (id),
    KEY idx_member_cancel (member_id, cancel_time),
    CONSTRAINT fk_reservation_member FOREIGN KEY (member_id) REFERENCES family_member (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='家属参观预约';
