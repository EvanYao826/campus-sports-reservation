ALTER TABLE sport_activity
    MODIFY status ENUM('PENDING','APPROVED','REJECTED','CANCELLED') NOT NULL DEFAULT 'PENDING',
    ADD COLUMN change_reason VARCHAR(300) NULL,
    ADD COLUMN revision INT NOT NULL DEFAULT 0;

-- 预约消息仍从订单取得收件人。活动通知在变更时保存收件人，退出报名后仍可查看。
ALTER TABLE user_notice
    MODIFY reservation_id BIGINT NULL,
    MODIFY message VARCHAR(300) NULL,
    ADD COLUMN activity_id BIGINT NULL,
    ADD COLUMN recipient_id BIGINT NULL,
    ADD FOREIGN KEY (activity_id) REFERENCES sport_activity(id),
    ADD INDEX idx_notice_recipient (recipient_id,read_at),
    ADD CONSTRAINT chk_notice_target CHECK (
        (reservation_id IS NOT NULL AND activity_id IS NULL AND recipient_id IS NULL)
        OR (reservation_id IS NULL AND maintenance_id IS NULL AND activity_id IS NOT NULL AND recipient_id IS NOT NULL)
    );
