USE elm_trade;

CREATE TABLE IF NOT EXISTS order_completed_outbox (
    id BIGINT NOT NULL AUTO_INCREMENT,
    order_no VARCHAR(32) NOT NULL,
    user_id BIGINT NOT NULL,
    amount_cents BIGINT NOT NULL,
    completed_at DATETIME NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_order_completed_outbox_order_no UNIQUE (order_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
