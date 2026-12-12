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
