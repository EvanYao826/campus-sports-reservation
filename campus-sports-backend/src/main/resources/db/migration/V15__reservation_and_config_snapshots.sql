-- 旧订单无法追溯原址，留空并由客户端提示联系场馆。
ALTER TABLE reservation ADD COLUMN location_snapshot VARCHAR(255) NULL;
ALTER TABLE venue
    ADD COLUMN schedule_revision INT NOT NULL DEFAULT 0,
    ADD COLUMN prices_revision INT NOT NULL DEFAULT 0,
    ADD COLUMN policy_revision INT NOT NULL DEFAULT 0;
