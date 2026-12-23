-- MySQL 8.4。只追加设施和入住表，不导入其他环境的用户、老人或日志。
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS room_type (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '房型ID',
    name VARCHAR(50) NOT NULL COMMENT '房型名称',
    bed_count INT NOT NULL COMMENT '可设置的床位数',
    price DECIMAL(10,2) NOT NULL COMMENT '每月床位费',
    introduction VARCHAR(500) COMMENT '房型介绍',
    photo VARCHAR(255) COMMENT '房型图片引用',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态（1启用 0禁用）',
    remark VARCHAR(255) COMMENT '备注',
    create_by VARCHAR(64) COMMENT '创建人',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by VARCHAR(64) COMMENT '修改人',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_room_type_name (name),
    CHECK (bed_count > 0 AND price >= 0 AND status IN (0,1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='房型表';

CREATE TABLE IF NOT EXISTS floor (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '楼层ID',
    name VARCHAR(50) NOT NULL COMMENT '楼层名称',
    code INT NOT NULL DEFAULT 0 COMMENT '楼层排序号',
    remark VARCHAR(255) COMMENT '备注',
    create_by VARCHAR(64) COMMENT '创建人',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by VARCHAR(64) COMMENT '修改人',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_floor_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='楼层表';

CREATE TABLE IF NOT EXISTS room (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '房间ID',
    floor_id BIGINT NOT NULL COMMENT '楼层ID',
    room_type_id BIGINT NOT NULL COMMENT '房型ID',
    code VARCHAR(32) NOT NULL COMMENT '房间编号',
    sort INT NOT NULL DEFAULT 0 COMMENT '排序号',
    remark VARCHAR(255) COMMENT '备注',
    create_by VARCHAR(64) COMMENT '创建人',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by VARCHAR(64) COMMENT '修改人',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_room_code (code),
    CONSTRAINT fk_room_floor FOREIGN KEY (floor_id) REFERENCES floor (id),
    CONSTRAINT fk_room_type FOREIGN KEY (room_type_id) REFERENCES room_type (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='房间表';

CREATE TABLE IF NOT EXISTS bed (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '床位ID',
    room_id BIGINT NOT NULL COMMENT '房间ID',
    bed_number VARCHAR(50) NOT NULL COMMENT '床位编号',
    bed_status TINYINT NOT NULL DEFAULT 0 COMMENT '床位状态（0空闲 1入住）',
    sort INT NOT NULL DEFAULT 0 COMMENT '排序号',
    remark VARCHAR(255) COMMENT '备注',
    create_by VARCHAR(64) COMMENT '创建人',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by VARCHAR(64) COMMENT '修改人',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_bed_number (bed_number),
    INDEX ix_bed_room_status (room_id, bed_status),
    CONSTRAINT fk_bed_room FOREIGN KEY (room_id) REFERENCES room (id),
    CHECK (bed_status IN (0,1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='床位表';

CREATE TABLE IF NOT EXISTS elder (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '老人ID',
    name VARCHAR(50) NOT NULL COMMENT '老人姓名',
    id_card_no VARCHAR(18) NOT NULL COMMENT '身份证号',
    sex TINYINT NOT NULL COMMENT '性别',
    birthday DATE NOT NULL COMMENT '出生日期',
    phone VARCHAR(20) COMMENT '联系电话',
    address VARCHAR(255) COMMENT '家庭地址',
    image VARCHAR(255) COMMENT '头像引用',
    id_card_portrait_img VARCHAR(255) COMMENT '证件人像面引用',
    id_card_national_emblem_img VARCHAR(255) COMMENT '证件国徽面引用',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '老人状态（1在住 2退住 4退住中）',
    bed_id BIGINT COMMENT '当前床位ID',
    bed_number VARCHAR(50) COMMENT '当前床位号',
    remark VARCHAR(255) COMMENT '备注',
    create_by VARCHAR(64) COMMENT '创建人',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by VARCHAR(64) COMMENT '修改人',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_elder_card (id_card_no),
    CONSTRAINT fk_elder_bed FOREIGN KEY (bed_id) REFERENCES bed (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='老人表';

-- 列表展示的快照保存在主表，一次入住只有一份配置和一份合同。
CREATE TABLE IF NOT EXISTS check_in (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '入住ID',
    elder_name VARCHAR(50) NOT NULL COMMENT '老人姓名',
    elder_id BIGINT NOT NULL COMMENT '老人ID',
    id_card_no VARCHAR(18) NOT NULL COMMENT '身份证号',
    start_date DATETIME NOT NULL COMMENT '入住开始时间',
    end_date DATETIME NOT NULL COMMENT '入住结束时间',
    nursing_level_name VARCHAR(50) NOT NULL COMMENT '护理等级名称',
    bed_id BIGINT NOT NULL COMMENT '入住床位ID',
    bed_number VARCHAR(50) NOT NULL COMMENT '入住床位',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '状态（0已入住 1已退住）',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序编号',
    remark JSON COMMENT '本次入住的家属数组',
    create_by VARCHAR(64) COMMENT '创建人',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by VARCHAR(64) COMMENT '修改人',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    PRIMARY KEY (id),
    INDEX ix_check_in_list (status, create_time, id),
    INDEX ix_check_in_card (id_card_no, status),
    UNIQUE KEY uk_active_elder ((CASE WHEN status = 0 THEN elder_id END)),
    UNIQUE KEY uk_active_bed ((CASE WHEN status = 0 THEN bed_id END)),
    CONSTRAINT fk_check_in_elder FOREIGN KEY (elder_id) REFERENCES elder (id),
    CONSTRAINT fk_check_in_bed FOREIGN KEY (bed_id) REFERENCES bed (id),
    CHECK (status IN (0,1) AND end_date >= start_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='入住表';

CREATE TABLE IF NOT EXISTS check_in_config (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '入住配置ID',
    check_in_id BIGINT NOT NULL COMMENT '入住ID',
    nursing_level_id BIGINT NOT NULL COMMENT '护理等级ID',
    nursing_level_name VARCHAR(50) NOT NULL COMMENT '护理等级名称',
    fee_start_date DATETIME NOT NULL COMMENT '费用开始时间',
    fee_end_date DATETIME NOT NULL COMMENT '费用结束时间',
    deposit DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '押金',
    nursing_fee DECIMAL(10,2) NOT NULL COMMENT '每月护理费用',
    bed_fee DECIMAL(10,2) NOT NULL COMMENT '每月床位费',
    insurance_payment DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '每月医保支付',
    government_subsidy DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '每月政府补贴',
    other_fees DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '每月其他费用',
    invoice_image VARCHAR(255) COMMENT '入住费用发票图片引用',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序编号',
    remark VARCHAR(255) COMMENT '备注',
    create_by VARCHAR(64) COMMENT '创建人',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by VARCHAR(64) COMMENT '修改人',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_config_check_in (check_in_id),
    CONSTRAINT fk_config_check_in FOREIGN KEY (check_in_id) REFERENCES check_in (id),
    CONSTRAINT fk_config_level FOREIGN KEY (nursing_level_id) REFERENCES nursing_level (id),
    CHECK (fee_end_date >= fee_start_date AND deposit >= 0 AND nursing_fee >= 0 AND bed_fee >= 0
           AND insurance_payment >= 0 AND government_subsidy >= 0 AND other_fees >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='入住配置表';

CREATE TABLE IF NOT EXISTS contract (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '合同ID',
    check_in_id BIGINT NOT NULL COMMENT '入住ID',
    elder_id BIGINT NOT NULL COMMENT '老人ID',
    elder_name VARCHAR(50) NOT NULL COMMENT '老人姓名',
    contract_name VARCHAR(100) NOT NULL COMMENT '合同名称',
    contract_number VARCHAR(50) NOT NULL COMMENT '合同编号',
    agreement_path VARCHAR(255) NOT NULL COMMENT '协议文件引用',
    third_party_name VARCHAR(50) NOT NULL COMMENT '丙方姓名',
    third_party_phone VARCHAR(20) NOT NULL COMMENT '丙方手机号',
    sign_date DATETIME NOT NULL COMMENT '签约日期',
    start_date DATETIME NOT NULL COMMENT '合同开始时间',
    end_date DATETIME NOT NULL COMMENT '合同结束时间',
    status TINYINT NOT NULL COMMENT '状态（0未生效 1生效中 2已过期 3已失效）',
    termination_submitter VARCHAR(50) COMMENT '解除提交人',
    termination_date DATE COMMENT '解除日期',
    termination_agreement_path VARCHAR(255) COMMENT '解除协议文件引用',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序编号',
    remark VARCHAR(255) COMMENT '备注',
    create_by VARCHAR(64) COMMENT '创建人',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by VARCHAR(64) COMMENT '修改人',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_contract_check_in (check_in_id),
    UNIQUE KEY uk_contract_no (contract_number),
    CONSTRAINT fk_contract_check_in FOREIGN KEY (check_in_id) REFERENCES check_in (id),
    CONSTRAINT fk_contract_elder FOREIGN KEY (elder_id) REFERENCES elder (id),
    CHECK (status BETWEEN 0 AND 3 AND end_date >= start_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='合同表';
