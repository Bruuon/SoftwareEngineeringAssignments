DROP TABLE IF EXISTS wallet_transactions;
DROP TABLE IF EXISTS virtual_wallets;
DROP TABLE IF EXISTS wallet_rules;

CREATE TABLE IF NOT EXISTS virtual_wallets (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    owner_id BIGINT NOT NULL,
    owner_type VARCHAR(20) NOT NULL,
    ledger_version VARCHAR(36) NOT NULL DEFAULT '',
    principal_balance DECIMAL(12,2) NOT NULL DEFAULT 0,
    bonus_balance DECIMAL(12,2) NOT NULL DEFAULT 0,
    frozen_balance DECIMAL(12,2) NOT NULL DEFAULT 0,
    vip_flag BOOLEAN NOT NULL DEFAULT FALSE,
    overdraft_limit DECIMAL(12,2) NOT NULL DEFAULT 0,
    used_overdraft DECIMAL(12,2) NOT NULL DEFAULT 0,
    accrued_interest DECIMAL(12,2) NOT NULL DEFAULT 0,
    overdraft_since DATETIME,
    last_interest_date DATE,
    UNIQUE KEY uk_wallet_owner (owner_id, owner_type)
);

CREATE TABLE IF NOT EXISTS wallet_transactions (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tx_no VARCHAR(64) NOT NULL UNIQUE,
    biz_no VARCHAR(64) NOT NULL,
    tx_type VARCHAR(32) NOT NULL,
    from_wallet_id BIGINT,
    to_wallet_id BIGINT,
    amount DECIMAL(12,2) NOT NULL,
    bonus_delta DECIMAL(12,2) NOT NULL DEFAULT 0,
    principal_delta DECIMAL(12,2) NOT NULL DEFAULT 0,
    overdraft_delta DECIMAL(12,2) NOT NULL DEFAULT 0,
    fee_amount DECIMAL(12,2) NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL,
    remark VARCHAR(255),
    created_at DATETIME NOT NULL,
    UNIQUE KEY uk_tx_business (biz_no, tx_type),
    KEY idx_wallet_from (from_wallet_id, created_at),
    KEY idx_wallet_to (to_wallet_id, created_at)
);

CREATE TABLE IF NOT EXISTS wallet_rules (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    kind VARCHAR(32) NOT NULL,
    threshold_amount DECIMAL(12,2),
    reward_amount DECIMAL(12,2),
    fee_rate DECIMAL(10,6),
    minimum_fee DECIMAL(12,2),
    default_limit DECIMAL(12,2),
    daily_rate DECIMAL(10,6),
    grace_days INT,
    enabled BOOLEAN NOT NULL DEFAULT TRUE
);

INSERT INTO wallet_rules (id, kind, threshold_amount, reward_amount) VALUES
    (1, 'RECHARGE_REWARD', 100, 5),
    (2, 'RECHARGE_REWARD', 500, 40),
    (3, 'RECHARGE_REWARD', 1000, 100);
INSERT INTO wallet_rules (id, kind, fee_rate, minimum_fee)
    VALUES (4, 'WITHDRAW_FEE', 0.10, 0.01);
INSERT INTO wallet_rules (id, kind, default_limit, grace_days, daily_rate)
    VALUES (5, 'OVERDRAFT_POLICY', 500, 7, 0.0005);

INSERT INTO virtual_wallets (owner_id, owner_type) VALUES
    (0, 'PLATFORM'),
    (900001, 'CUSTOMER'), (900002, 'CUSTOMER'),
    (900001, 'MERCHANT'), (900002, 'MERCHANT'), (900003, 'MERCHANT');
