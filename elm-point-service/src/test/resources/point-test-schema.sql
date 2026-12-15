DROP TABLE IF EXISTS point_spend_allocations;
DROP TABLE IF EXISTS point_rules;
DROP TABLE IF EXISTS point_transactions;
DROP TABLE IF EXISTS point_lots;
DROP TABLE IF EXISTS point_accounts;

CREATE TABLE point_accounts (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE,
    balance INT NOT NULL DEFAULT 0,
    total_earned INT NOT NULL DEFAULT 0,
    total_spent INT NOT NULL DEFAULT 0,
    cache_version VARCHAR(36) NOT NULL DEFAULT ''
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
    discount_cents BIGINT NOT NULL DEFAULT 0,
    remark VARCHAR(255),
    created_at DATETIME NOT NULL,
    UNIQUE (biz_no, tx_type)
);

CREATE TABLE point_rules (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    rule_type VARCHAR(16) NOT NULL,
    channel VARCHAR(16) NOT NULL,
    name VARCHAR(50) NOT NULL DEFAULT 'Rule',
    earn_type VARCHAR(16),
    ratio DECIMAL(10,4),
    fixed_points INT,
    valid_days INT NOT NULL,
    min_order_amount DECIMAL(10,2) NOT NULL DEFAULT 0,
    points_per_yuan INT,
    max_deduct_ratio DECIMAL(5,4),
    effective_from DATE,
    effective_to DATE,
    enabled BOOLEAN NOT NULL
);

CREATE TABLE point_spend_allocations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tx_id BIGINT NOT NULL,
    lot_id BIGINT NOT NULL,
    points INT NOT NULL CHECK (points > 0),
    expires_at DATETIME NOT NULL
);
