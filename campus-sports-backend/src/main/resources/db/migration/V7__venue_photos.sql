-- 列表只传 venue.image 中的配图标识，按需单独读取裁剪后的图片。
CREATE TABLE venue_photo (
    venue_id BIGINT PRIMARY KEY,
    image_key VARCHAR(64) NOT NULL UNIQUE,
    content MEDIUMBLOB NOT NULL,
    FOREIGN KEY (venue_id) REFERENCES venue(id) ON DELETE CASCADE,
    CHECK (OCTET_LENGTH(content) BETWEEN 1 AND 1048576)
);
