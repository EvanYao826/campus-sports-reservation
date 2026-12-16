CREATE TABLE sys_user (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 username VARCHAR(64) NOT NULL UNIQUE, password VARCHAR(255) NOT NULL,
 student_no VARCHAR(32) UNIQUE, real_name VARCHAR(64) NOT NULL,
 status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE', created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE sys_role (
 id BIGINT PRIMARY KEY, role_code VARCHAR(32) NOT NULL UNIQUE, role_name VARCHAR(64) NOT NULL
);
CREATE TABLE sys_user_role (
 user_id BIGINT NOT NULL, role_id BIGINT NOT NULL, PRIMARY KEY(user_id,role_id),
 FOREIGN KEY(user_id) REFERENCES sys_user(id), FOREIGN KEY(role_id) REFERENCES sys_role(id)
);
CREATE TABLE sys_permission (
 id BIGINT PRIMARY KEY, permission_code VARCHAR(80) NOT NULL UNIQUE, permission_name VARCHAR(64) NOT NULL, type VARCHAR(32) NOT NULL
);
CREATE TABLE sys_role_permission (
 role_id BIGINT NOT NULL, permission_id BIGINT NOT NULL, PRIMARY KEY(role_id,permission_id),
 FOREIGN KEY(role_id) REFERENCES sys_role(id), FOREIGN KEY(permission_id) REFERENCES sys_permission(id)
);
CREATE TABLE venue_category (
 id BIGINT PRIMARY KEY, category_name VARCHAR(64) NOT NULL UNIQUE, image VARCHAR(64) NOT NULL
);
CREATE TABLE venue (
 id BIGINT PRIMARY KEY, category_id BIGINT NOT NULL, venue_name VARCHAR(128) NOT NULL,
 location VARCHAR(255) NOT NULL, indoor BOOLEAN NOT NULL, description TEXT NOT NULL,
 status VARCHAR(16) NOT NULL DEFAULT 'OPEN', pricing_type ENUM('FREE','PAID') NOT NULL,
 FOREIGN KEY(category_id) REFERENCES venue_category(id), INDEX(category_id,status)
);
CREATE TABLE venue_manager (
 user_id BIGINT NOT NULL, venue_id BIGINT NOT NULL, PRIMARY KEY(user_id,venue_id),
 FOREIGN KEY(user_id) REFERENCES sys_user(id), FOREIGN KEY(venue_id) REFERENCES venue(id)
);
CREATE TABLE venue_schedule (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, venue_id BIGINT NOT NULL, week_day TINYINT NOT NULL,
 start_time TIME NOT NULL, end_time TIME NOT NULL, CHECK (start_time<end_time),
 FOREIGN KEY(venue_id) REFERENCES venue(id), UNIQUE(venue_id,week_day,start_time)
);
CREATE TABLE venue_price_rule (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, venue_id BIGINT NOT NULL,
 start_time TIME NOT NULL, end_time TIME NOT NULL, effective_date DATE NOT NULL, end_date DATE,
 unit_price DECIMAL(10,2) NOT NULL, unit_minutes INT NOT NULL DEFAULT 60,
 CHECK(unit_price>0 AND unit_minutes=60 AND start_time<end_time),
 FOREIGN KEY(venue_id) REFERENCES venue(id), INDEX(venue_id,effective_date)
);
CREATE TABLE venue_maintenance (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, venue_id BIGINT NOT NULL, operator_id BIGINT NOT NULL,
 start_time DATETIME NOT NULL, end_time DATETIME NOT NULL, reason VARCHAR(255) NOT NULL, status VARCHAR(32) NOT NULL,
 FOREIGN KEY(venue_id) REFERENCES venue(id), FOREIGN KEY(operator_id) REFERENCES sys_user(id),
 INDEX(venue_id,start_time,end_time), CHECK(start_time<end_time)
);
CREATE TABLE reservation (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, reservation_no VARCHAR(32) NOT NULL UNIQUE,
 user_id BIGINT NOT NULL, venue_id BIGINT NOT NULL, venue_name_snapshot VARCHAR(128) NOT NULL,
 start_time DATETIME NOT NULL, end_time DATETIME NOT NULL, amount DECIMAL(10,2) NOT NULL,
 price_snapshot JSON NOT NULL, expire_time DATETIME, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 status ENUM('PENDING_PAYMENT','CONFIRMED','CANCELLED','EXPIRED','COMPLETED','NO_SHOW') NOT NULL,
 cancel_reason VARCHAR(255), cancelled_by BIGINT,
 FOREIGN KEY(user_id) REFERENCES sys_user(id), FOREIGN KEY(venue_id) REFERENCES venue(id),
 CHECK(start_time<end_time AND amount>=0), INDEX(user_id,created_at), INDEX(user_id,start_time,end_time),
 INDEX(venue_id,start_time,end_time), INDEX(status,expire_time)
);
CREATE TABLE payment_order (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, payment_no VARCHAR(32) NOT NULL UNIQUE,
 reservation_id BIGINT NOT NULL, amount DECIMAL(10,2) NOT NULL CHECK(amount>0),
 status ENUM('PENDING','SUCCESS','FAILED','CLOSED','REFUNDING','REFUNDED') NOT NULL,
 payment_method VARCHAR(32) NOT NULL DEFAULT 'MOCK', paid_at DATETIME,
 paid_reservation BIGINT GENERATED ALWAYS AS (IF(paid_at IS NULL,NULL,reservation_id)) STORED UNIQUE,
 pending_reservation BIGINT GENERATED ALWAYS AS (IF(status='PENDING',reservation_id,NULL)) STORED UNIQUE,
 FOREIGN KEY(reservation_id) REFERENCES reservation(id), INDEX(reservation_id,status)
);
CREATE TABLE refund_order (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, refund_no VARCHAR(32) NOT NULL UNIQUE,
 payment_id BIGINT NOT NULL UNIQUE, amount DECIMAL(10,2) NOT NULL CHECK(amount>0),
 reason VARCHAR(255) NOT NULL, status VARCHAR(16) NOT NULL, refunded_at DATETIME,
 FOREIGN KEY(payment_id) REFERENCES payment_order(id)
);
CREATE TABLE reservation_checkin (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, reservation_id BIGINT NOT NULL UNIQUE,
 checkin_time DATETIME NOT NULL, operator_id BIGINT NOT NULL,
 FOREIGN KEY(reservation_id) REFERENCES reservation(id), FOREIGN KEY(operator_id) REFERENCES sys_user(id)
);
CREATE TABLE reservation_review (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, reservation_id BIGINT NOT NULL UNIQUE, user_id BIGINT NOT NULL,
 rating TINYINT NOT NULL CHECK(rating BETWEEN 1 AND 5), content TEXT NOT NULL,
 FOREIGN KEY(reservation_id) REFERENCES reservation(id), FOREIGN KEY(user_id) REFERENCES sys_user(id)
);
CREATE TABLE sys_notice (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, title VARCHAR(128) NOT NULL, content TEXT NOT NULL,
 status VARCHAR(32) NOT NULL, publish_time DATETIME, operator_id BIGINT NOT NULL,
 FOREIGN KEY(operator_id) REFERENCES sys_user(id)
);
INSERT INTO sys_role VALUES (1,'STUDENT','学生'),(2,'ADMIN','系统管理员'),(3,'VENUE_MANAGER','场馆管理人员');
