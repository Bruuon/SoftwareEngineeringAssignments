USE elm_trade;

CREATE TABLE IF NOT EXISTS order_refunds (
    order_id BIGINT NOT NULL,
    status VARCHAR(24) NOT NULL,
    category VARCHAR(32) NOT NULL,
    customer_reason VARCHAR(300) NOT NULL,
    applied_at DATETIME NOT NULL,
    merchant_due_at DATETIME NOT NULL,
    merchant_reviewer_id BIGINT NULL,
    merchant_approved BOOLEAN NULL,
    merchant_reason VARCHAR(300) NULL,
    merchant_reviewed_at DATETIME NULL,
    appeal_reason VARCHAR(300) NULL,
    platform_received_at DATETIME NULL,
    platform_reviewer_id BIGINT NULL,
    platform_approved BOOLEAN NULL,
    platform_reason VARCHAR(300) NULL,
    platform_reviewed_at DATETIME NULL,
    refunded_at DATETIME NULL,
    coupon_returned BOOLEAN NULL,
    withdrawn_at DATETIME NULL,
    PRIMARY KEY (order_id),
    KEY idx_order_refunds_merchant_due (status, merchant_due_at),
    KEY idx_order_refunds_platform_queue (status, platform_received_at),
    CONSTRAINT fk_order_refunds_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT chk_order_refunds_status CHECK (
        status IN ('MERCHANT_PENDING', 'MERCHANT_REJECTED', 'PLATFORM_PENDING',
                   'PLATFORM_REJECTED', 'REFUNDED', 'WITHDRAWN')
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
