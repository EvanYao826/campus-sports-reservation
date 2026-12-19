INSERT INTO sys_permission(id, permission_code, permission_name, type)
VALUES (13, 'VENUE_MAINTAIN', '管理场地维护及自动取消退款', 'VENUE');
INSERT INTO sys_role_permission(role_id, permission_id)
SELECT id, 13 FROM sys_role WHERE role_code='ADMIN';

-- 编辑计划时保留原记录，已发出的取消通知仍对应当时的原因和时间。
ALTER TABLE venue_maintenance
    ADD COLUMN created_at DATETIME NULL,
    ADD COLUMN revoked_at DATETIME NULL,
    ADD COLUMN revoked_by BIGINT NULL,
    ADD COLUMN replaces_id BIGINT NULL UNIQUE,
    ADD FOREIGN KEY (revoked_by) REFERENCES sys_user(id),
    ADD FOREIGN KEY (replaces_id) REFERENCES venue_maintenance(id);

-- 收件人由不可变的预约归属确定，避免清退持有场地锁后再锁学生，和学生下单的顺序相反。
CREATE TABLE user_notice (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    maintenance_id BIGINT NOT NULL,
    reservation_id BIGINT NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    read_at DATETIME NULL,
    UNIQUE (maintenance_id, reservation_id),
    FOREIGN KEY (maintenance_id) REFERENCES venue_maintenance(id),
    FOREIGN KEY (reservation_id) REFERENCES reservation(id)
);
