ALTER TABLE sys_notice
    ADD COLUMN category VARCHAR(24) NOT NULL DEFAULT '校园通知',
    ADD COLUMN cover VARCHAR(32) NULL,
    ADD COLUMN pinned BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN expires_at DATETIME NULL,
    ADD COLUMN revision INT NOT NULL DEFAULT 0,
    ADD INDEX idx_notice_public (status, pinned, publish_time);
CREATE INDEX idx_reservation_popular ON reservation (status, created_at, venue_id);
