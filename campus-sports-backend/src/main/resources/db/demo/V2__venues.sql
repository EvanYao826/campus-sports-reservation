INSERT INTO venue_category VALUES
 (1,'羽毛球','badminton'), (2,'篮球','basketball'), (3,'网球','tennis'), (4,'乒乓球','pingpong');
INSERT INTO venue(id, category_id, venue_name, location, indoor, description, pricing_type) VALUES
 (1,1,'综合馆羽毛球场','东校区 · 综合体育馆一楼',1,'专业塑胶地面，场内提供球网。请自备球拍和羽毛球，穿浅色底室内运动鞋。','PAID'),
 (2,2,'南区篮球场','南校区 · 田径场南侧',0,'标准室外全场，配备夜间照明。请自备篮球，雨天注意地面湿滑。','FREE'),
 (3,3,'湖畔网球场','西校区 · 明湖西岸',0,'室外硬地球场，设有休息座椅和饮水点。请自备网球与球拍。','PAID'),
 (4,4,'体育馆乒乓球室','北校区 · 体育馆二楼',1,'室内专业球台，提供挡板与球网。请自备球拍并穿防滑运动鞋。','FREE');
INSERT INTO venue_schedule (venue_id,week_day,start_time,end_time)
SELECT v.id, d.n, IF(v.indoor,'08:00','07:00'), IF(v.id=3,'21:00','22:00')
FROM venue v CROSS JOIN (SELECT 1 n UNION SELECT 2 UNION SELECT 3 UNION SELECT 4 UNION SELECT 5 UNION SELECT 6 UNION SELECT 7) d;
INSERT INTO venue_price_rule(venue_id,start_time,end_time,effective_date,unit_price)
VALUES (1,'08:00','22:00','2025-01-01',15.00),(3,'07:00','21:00','2025-01-01',20.00);
