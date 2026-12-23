-- 仅用于已执行旧版 15-family-member.sql 的库，在上线 OpenID 登录前执行。
-- SHOW COLUMNS FROM family_member LIKE 'phone'; 若 Null 已为 YES 则跳过，升级后用同一命令复核。
-- 未绑定手机号用 NULL 表示，保留原有手机号和会员关系。
ALTER TABLE family_member MODIFY COLUMN phone VARCHAR(20) DEFAULT NULL;
