-- 仅为四个内置演示场地准备示例中心，保留已保存的坐标。版本 0 在首次校准时替换。
UPDATE venue SET checkin_latitude=31.200000, checkin_longitude=121.400000, checkin_radius=100
WHERE checkin_radius IS NULL AND status='OPEN' AND (id,venue_name) IN
 ((1,'综合馆羽毛球场'),(2,'南区篮球场'),(3,'湖畔网球场'),(4,'体育馆乒乓球室'));

-- 仅为仍使用初始两项只读权限的演示角色补充到场登记，不调整自定义授权。
INSERT INTO sys_role_permission(role_id,permission_id)
SELECT r.id,14 FROM sys_role r JOIN sys_role_permission rp ON rp.role_id=r.id
WHERE r.role_code='VENUE_MANAGER' GROUP BY r.id
HAVING COUNT(*)=2 AND MIN(rp.permission_id)=1 AND MAX(rp.permission_id)=2;
