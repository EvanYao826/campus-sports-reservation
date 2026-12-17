-- 账号停用或角色变更时递增版本，使已经签发的会话失效。
ALTER TABLE sys_user ADD COLUMN auth_version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE sys_user_role ADD UNIQUE KEY uk_user_role_user (user_id);

INSERT INTO sys_permission(id, permission_code, permission_name, type) VALUES
    (1, 'VENUE_VIEW', '查看场地', 'VENUE'),
    (2, 'ORDER_VIEW', '查看预约订单', 'VENUE'),
    (3, 'VENUE_OPEN', '暂停和恢复预约', 'VENUE'),
    (4, 'FINANCE_VIEW', '查看订单金额与支付退款信息', 'VENUE'),
    (5, 'USER_MANAGE', '管理学生和后台账号', 'SYSTEM'),
    (6, 'ROLE_MANAGE', '配置角色权限与场地范围', 'SYSTEM'),
    (7, 'ACTIVITY_REVIEW', '审核活动', 'SYSTEM'),
    (8, 'BOOKING', '预约场地及管理个人订单', 'STUDENT'),
    (9, 'ACTIVITY_JOIN', '申报及报名活动', 'STUDENT');

INSERT INTO sys_role_permission(role_id, permission_id)
SELECT r.id, p.id FROM sys_role r CROSS JOIN sys_permission p
WHERE (r.role_code = 'ADMIN' AND p.type IN ('SYSTEM', 'VENUE'))
   OR (r.role_code = 'VENUE_MANAGER' AND p.permission_code IN ('VENUE_VIEW', 'ORDER_VIEW'))
   OR (r.role_code = 'STUDENT' AND p.type = 'STUDENT');
