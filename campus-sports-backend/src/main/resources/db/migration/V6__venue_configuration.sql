ALTER TABLE venue
    ADD COLUMN image VARCHAR(64) NULL,
    ADD COLUMN advance_days INT NOT NULL DEFAULT 7,
    ADD COLUMN min_minutes INT NOT NULL DEFAULT 60,
    ADD COLUMN max_minutes INT NOT NULL DEFAULT 120,
    ADD COLUMN payment_minutes INT NOT NULL DEFAULT 10,
    ADD COLUMN cancel_minutes INT NOT NULL DEFAULT 120,
    ADD CONSTRAINT chk_venue_policy CHECK (
        advance_days BETWEEN 0 AND 30 AND min_minutes >= 30 AND min_minutes <= max_minutes
        AND max_minutes <= 720 AND MOD(min_minutes,30)=0 AND MOD(max_minutes,30)=0
        AND payment_minutes BETWEEN 1 AND 120 AND cancel_minutes BETWEEN 0 AND 10080
    );
-- 历史订单沿用原先的两小时限制。新订单在下单事务内复制当时的规则。
ALTER TABLE reservation ADD COLUMN cancel_minutes INT NOT NULL DEFAULT 120;
ALTER TABLE venue_price_rule ADD COLUMN day_type ENUM('ALL','WEEKDAY','WEEKEND') NOT NULL DEFAULT 'ALL';

-- 指定日期覆盖当日全部周历。时间均为空表示全天不开放。
CREATE TABLE venue_calendar (
    venue_id BIGINT NOT NULL, special_date DATE NOT NULL, start_time TIME, end_time TIME,
    PRIMARY KEY (venue_id, special_date), FOREIGN KEY (venue_id) REFERENCES venue(id),
    CHECK ((start_time IS NULL AND end_time IS NULL) OR
           (start_time IS NOT NULL AND end_time IS NOT NULL AND start_time < end_time))
);

INSERT INTO sys_permission(id, permission_code, permission_name, type) VALUES
    (10, 'VENUE_SCHEDULE', '调整开放日历', 'VENUE'),
    (11, 'VENUE_PRICE', '调整收费方式和价格', 'VENUE'),
    (12, 'VENUE_MANAGE', '管理分类、场地资料和预约规则', 'SYSTEM');
INSERT INTO sys_role_permission(role_id, permission_id)
SELECT r.id, p.id FROM sys_role r CROSS JOIN sys_permission p
WHERE r.role_code = 'ADMIN' AND p.id IN (10,11,12);
