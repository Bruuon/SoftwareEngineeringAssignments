DROP TABLE IF EXISTS point_redemptions;
DROP TABLE IF EXISTS point_goods;

CREATE TABLE point_goods (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(80) NOT NULL,
    description VARCHAR(255),
    points_price INT NOT NULL CHECK (points_price > 0),
    stock INT NOT NULL CHECK (stock >= 0),
    enabled BOOLEAN NOT NULL,
    pickup_location VARCHAR(120)
);

CREATE TABLE point_redemptions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    redemption_no VARCHAR(64) NOT NULL UNIQUE,
    user_id BIGINT NOT NULL,
    request_id VARCHAR(64),
    goods_id BIGINT NOT NULL,
    goods_name VARCHAR(80) NOT NULL,
    points INT NOT NULL,
    pickup_location VARCHAR(120),
    created_at DATETIME NOT NULL,
    UNIQUE (user_id, request_id)
);
