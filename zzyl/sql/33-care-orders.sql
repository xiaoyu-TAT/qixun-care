-- 在护理项目、会员、入住和家属绑定表之后执行。订单与账单均不记录支付凭据。
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS care_order (
    id BIGINT NOT NULL AUTO_INCREMENT,
    member_id BIGINT NOT NULL,
    elder_id BIGINT NOT NULL,
    check_in_id BIGINT NOT NULL,
    link_id BIGINT NOT NULL COMMENT '下单时的绑定编号，解绑不删除订单',
    project_id BIGINT NOT NULL,
    project_name VARCHAR(100) NOT NULL COMMENT '项目名称、单位和金额按下单时快照保留',
    unit VARCHAR(50) NOT NULL,
    amount DECIMAL(10,2) NOT NULL,
    service_time DATETIME NOT NULL COMMENT '期望服务时间，北京时间',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '0 待服务，1 已完成，2 已取消',
    request_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at DATETIME NULL,
    completed_by BIGINT NULL,
    service_note VARCHAR(200) NULL COMMENT '服务完成记录，可向当前有效家属展示',
    cancel_time DATETIME NULL,
    cancelled_by BIGINT NULL COMMENT '员工代为取消时记录员工编号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_care_order_request (member_id, request_id),
    KEY idx_care_order_member (member_id, id),
    KEY idx_care_order_service (service_time, status),
    KEY idx_care_order_stay_project (check_in_id, project_id, service_time, status),
    CONSTRAINT fk_care_order_member FOREIGN KEY (member_id) REFERENCES family_member(id),
    CONSTRAINT fk_care_order_stay FOREIGN KEY (check_in_id) REFERENCES check_in(id),
    CONSTRAINT fk_care_order_elder FOREIGN KEY (elder_id) REFERENCES elder(id),
    CHECK (amount >= 0 AND status IN (0, 1, 2))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='家属护理服务订单';

CREATE TABLE IF NOT EXISTS care_bill (
    id BIGINT NOT NULL AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    amount DECIMAL(10,2) NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    confirmed_at DATETIME NULL COMMENT '下单会员已核对账单的时间，不表示付款',
    PRIMARY KEY (id),
    UNIQUE KEY uk_care_bill_order (order_id),
    KEY idx_care_bill_month (create_time),
    CONSTRAINT fk_care_bill_order FOREIGN KEY (order_id) REFERENCES care_order(id),
    CHECK (amount >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='护理服务费用核对单';

START TRANSACTION;
SET @nursing = (SELECT menu_id FROM sys_menu WHERE parent_id = 0 AND path = 'nursing' AND menu_type = 'M');
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, menu_type, perms, icon, create_by, create_time)
SELECT 7410, '护理订单', @nursing, 13, 'order', 'nursing/order/index', 'C', 'nursing:order:list', 'list', 'admin', NOW()
WHERE @nursing IS NOT NULL AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE parent_id = @nursing AND path = 'order');

SET @care_orders = (SELECT menu_id FROM sys_menu WHERE parent_id = @nursing AND path = 'order'
                    AND component = 'nursing/order/index' AND menu_type = 'C');
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, menu_type, perms, create_by, create_time)
SELECT a.id, a.label, @care_orders, a.seq, '#', 'F', CONCAT('nursing:order:', a.action), 'admin', NOW()
FROM (
    SELECT 7411 AS id, '记录服务完成' AS label, 1 AS seq, 'complete' AS action
    UNION ALL SELECT 7412, '取消待服务订单', 2, 'cancel'
) a
WHERE @care_orders IS NOT NULL AND NOT EXISTS (
    SELECT 1 FROM sys_menu WHERE parent_id = @care_orders AND perms = CONCAT('nursing:order:', a.action)
);
COMMIT;
