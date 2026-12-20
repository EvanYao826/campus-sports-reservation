-- 场地中心采用 WGS84。无配置时只允许现场人工补签。
ALTER TABLE venue
    ADD COLUMN checkin_latitude DECIMAL(9,6) NULL,
    ADD COLUMN checkin_longitude DECIMAL(9,6) NULL,
    ADD COLUMN checkin_radius INT NULL,
    ADD CONSTRAINT valid_checkin_area CHECK (
        (checkin_latitude IS NULL AND checkin_longitude IS NULL AND checkin_radius IS NULL)
        OR (checkin_latitude IS NOT NULL AND checkin_longitude IS NOT NULL AND checkin_radius IS NOT NULL
            AND checkin_latitude BETWEEN -90 AND 90 AND checkin_longitude BETWEEN -180 AND 180
            AND checkin_radius BETWEEN 20 AND 500)
    );

-- 保留历史人工登记，不保存学生经纬度。
ALTER TABLE reservation_checkin
    ADD COLUMN checkin_method ENUM('MANUAL','LOCATION') NOT NULL DEFAULT 'MANUAL',
    ADD COLUMN distance_meters INT NULL;

UPDATE reservation SET checkin_code=NULL WHERE checkin_code IS NOT NULL;
UPDATE user_notice SET message='到场后请在「我的预约」签到，遇到问题可联系场馆工作人员'
WHERE kind='UPCOMING' AND message='请携带预约凭证，按预约时间使用场地';
