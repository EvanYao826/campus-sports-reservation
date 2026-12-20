INSERT INTO sys_permission(id, permission_code, permission_name, type)
VALUES (14, 'ORDER_CHECKIN', '签到与履约核实', 'VENUE');
INSERT INTO sys_role_permission(role_id, permission_id)
SELECT id, 14 FROM sys_role WHERE role_code='ADMIN';

ALTER TABLE reservation ADD INDEX idx_reservation_finish (status, end_time, id);
