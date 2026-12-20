-- 版本只追加。预约只引用场地中心的版本，不保存学生经纬度。
ALTER TABLE venue ADD COLUMN checkin_revision INT NOT NULL DEFAULT 0;
CREATE TABLE venue_checkin_history (
    venue_id BIGINT NOT NULL,
    revision INT NOT NULL,
    latitude DECIMAL(9,6),
    longitude DECIMAL(9,6),
    radius INT,
    operator_id BIGINT,
    changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (venue_id,revision),
    FOREIGN KEY (venue_id) REFERENCES venue(id),
    FOREIGN KEY (operator_id) REFERENCES sys_user(id)
);
UPDATE venue SET checkin_revision=1 WHERE checkin_radius IS NOT NULL;
INSERT INTO venue_checkin_history(venue_id,revision,latitude,longitude,radius)
SELECT id,checkin_revision,checkin_latitude,checkin_longitude,checkin_radius
FROM venue WHERE checkin_revision=1;

ALTER TABLE reservation
    ADD COLUMN checkin_revision INT NULL,
    ADD COLUMN legacy_checkin BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN checkin_deadline DATETIME GENERATED ALWAYS AS
        (IF(legacy_checkin,end_time,LEAST(end_time,DATE_ADD(start_time, INTERVAL 15 MINUTE)))) STORED,
    ADD CONSTRAINT fk_reservation_checkin_area FOREIGN KEY (venue_id,checkin_revision)
        REFERENCES venue_checkin_history(venue_id,revision);
-- 已下单的学生保留原自助签到截止时间，含待支付订单。
UPDATE reservation r JOIN venue v ON v.id=r.venue_id
SET r.legacy_checkin=TRUE, r.checkin_revision=NULLIF(v.checkin_revision,0)
WHERE r.status IN ('PENDING_PAYMENT','CONFIRMED') AND r.end_time>NOW();

INSERT INTO sys_permission(id,permission_code,permission_name,type)
VALUES (15,'VENUE_CHECKIN','配置场地签到范围','VENUE');
INSERT INTO sys_role_permission(role_id,permission_id)
SELECT id,15 FROM sys_role WHERE role_code='ADMIN';
