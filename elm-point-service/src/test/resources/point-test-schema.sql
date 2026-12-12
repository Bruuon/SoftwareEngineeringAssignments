DROP TABLE IF EXISTS point_rules;
DROP TABLE IF EXISTS point_transactions;
DROP TABLE IF EXISTS point_lots;
DROP TABLE IF EXISTS point_accounts;

CREATE TABLE point_accounts (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE,
    balance INT NOT NULL DEFAULT 0,
    total_earned INT NOT NULL DEFAULT 0
);

CREATE TABLE point_lots (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id BIGINT NOT NULL,
    source_type VARCHAR(32) NOT NULL,
    source_no VARCHAR(64) NOT NULL,
    points INT NOT NULL CHECK (points > 0),
    remaining INT NOT NULL,
    expires_at DATETIME NOT NULL,
    CHECK (remaining BETWEEN 0 AND points)
);

CREATE TABLE point_transactions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tx_no VARCHAR(64) NOT NULL UNIQUE,
    biz_no VARCHAR(80) NOT NULL,
    user_id BIGINT NOT NULL,
    tx_type VARCHAR(32) NOT NULL,
    source_type VARCHAR(32) NOT NULL,
    points INT NOT NULL,
    balance_after INT NOT NULL,
    remark VARCHAR(255),
    created_at DATETIME NOT NULL,
    UNIQUE (biz_no, tx_type)
);

CREATE TABLE point_rules (
    id BIGINT PRIMARY KEY,
    rule_type VARCHAR(16) NOT NULL,
    channel VARCHAR(16) NOT NULL,
    earn_type VARCHAR(16) NOT NULL,
    ratio DECIMAL(10,4),
    fixed_points INT,
    valid_days INT NOT NULL,
    min_order_amount DECIMAL(10,2) NOT NULL DEFAULT 0,
    effective_from DATE,
    effective_to DATE,
    enabled BOOLEAN NOT NULL
);
