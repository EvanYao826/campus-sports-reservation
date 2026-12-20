-- 只处理签到功能启用前已经结束且无到场凭据的旧单。保留收款和预约快照。
ALTER TABLE reservation
    MODIFY status ENUM('PENDING_PAYMENT','CONFIRMED','CANCELLED','EXPIRED','COMPLETED','NO_SHOW','ARCHIVED') NOT NULL,
    ADD COLUMN checkin_code CHAR(6) NULL UNIQUE;
UPDATE reservation r LEFT JOIN reservation_checkin c ON c.reservation_id=r.id
SET r.status='ARCHIVED'
WHERE r.status='CONFIRMED' AND c.id IS NULL
  AND r.end_time <= (SELECT installed_on FROM flyway_schema_history WHERE version='10' AND success=1);

ALTER TABLE reservation_event ADD COLUMN reason VARCHAR(255) NULL;
-- 历史评价无授权记录。新评价区分场馆反馈与自愿匿名公开。
ALTER TABLE reservation_review
    ADD COLUMN visibility ENUM('PRIVATE','VENUE','PUBLIC') NOT NULL DEFAULT 'PRIVATE',
    ADD COLUMN created_at DATETIME NULL;
ALTER TABLE user_notice
    MODIFY maintenance_id BIGINT NULL,
    ADD COLUMN kind VARCHAR(32) NOT NULL DEFAULT 'MAINTENANCE',
    ADD COLUMN message VARCHAR(255) NULL,
    ADD INDEX idx_notice_order_kind (reservation_id,kind);
