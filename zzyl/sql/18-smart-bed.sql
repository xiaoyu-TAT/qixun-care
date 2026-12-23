-- 先执行 17-iot-data.sql。只让设备的实际接入类型参与相应的外键约束。
SET NAMES utf8mb4;
SET @device_refs = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'device' AND column_name = 'bound_floor'
), 'SELECT 1', 'ALTER TABLE device
    ADD bound_floor BIGINT GENERATED ALWAYS AS (IF(physical_location_type = 0, binding_location, NULL)) STORED,
    ADD bound_room BIGINT GENERATED ALWAYS AS (IF(physical_location_type = 1, binding_location, NULL)) STORED,
    ADD bound_bed BIGINT GENERATED ALWAYS AS (IF(physical_location_type = 2, binding_location, NULL)) STORED,
    ADD bound_elder BIGINT GENERATED ALWAYS AS (IF(physical_location_type = -1, binding_location, NULL)) STORED,
    ADD CONSTRAINT fk_sensor_floor FOREIGN KEY (bound_floor) REFERENCES floor(id),
    ADD CONSTRAINT fk_sensor_room FOREIGN KEY (bound_room) REFERENCES room(id),
    ADD CONSTRAINT fk_sensor_bed FOREIGN KEY (bound_bed) REFERENCES bed(id),
    ADD CONSTRAINT fk_sensor_elder FOREIGN KEY (bound_elder) REFERENCES elder(id)');
PREPARE add_refs FROM @device_refs;
EXECUTE add_refs;
DEALLOCATE PREPARE add_refs;

SET @floor_menu = (SELECT menu_id FROM sys_menu WHERE perms = 'elder:floor:list' AND menu_type = 'C');
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, perms, create_by, create_time)
SELECT '查看智能床位', @floor_menu, 15, '#', 'F', 'elder:floor:smart', 'admin', NOW()
WHERE @floor_menu IS NOT NULL AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'elder:floor:smart');
