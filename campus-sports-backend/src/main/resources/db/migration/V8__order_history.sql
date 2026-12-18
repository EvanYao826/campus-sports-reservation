-- 旧流水没有登记时间，保留空值，不把升级时间当作交易时间。
ALTER TABLE payment_order ADD COLUMN created_at DATETIME NULL, ADD COLUMN updated_at DATETIME NULL;
ALTER TABLE refund_order ADD COLUMN created_at DATETIME NULL, ADD COLUMN updated_at DATETIME NULL;
ALTER TABLE reservation ADD INDEX idx_reservation_start (start_time, id);

CREATE TABLE reservation_event (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    reservation_id BIGINT NOT NULL,
    actor_id BIGINT NULL,
    action VARCHAR(32) NOT NULL,
    finance_only BOOLEAN NOT NULL,
    occurred_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (reservation_id) REFERENCES reservation(id),
    FOREIGN KEY (actor_id) REFERENCES sys_user(id),
    INDEX (reservation_id, id)
);
