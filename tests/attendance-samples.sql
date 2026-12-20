-- 只用于 sports-attendance 隔离库。五个时段按数据库当前时间生成，场地快照带有验收批次。
SET NAMES utf8mb4;
SET @batch = CONCAT('验收', DATE_FORMAT(NOW(), '%H%i%s'));
INSERT INTO reservation(reservation_no, user_id, venue_id, venue_name_snapshot,
                        start_time, end_time, amount, price_snapshot, status, checkin_revision)
SELECT REPLACE(UUID(), '-', ''), u.id, v.id, CONCAT(v.venue_name, ' · ', @batch),
       NOW() + INTERVAL slots.start_min MINUTE, NOW() + INTERVAL slots.end_min MINUTE,
       0, JSON_ARRAY(), 'CONFIRMED', NULLIF(v.checkin_revision,0)
FROM sys_user u
CROSS JOIN (
    SELECT 1 AS venue_id, 12 AS start_min, 72 AS end_min
    UNION ALL SELECT 2, -20, 100
    UNION ALL SELECT 3, 44, 104
    UNION ALL SELECT 2, -80, -20
    UNION ALL SELECT 2, -150, -90
) slots
JOIN venue v ON v.id=slots.venue_id
WHERE u.username='student';
SELECT @batch AS search_keyword;
