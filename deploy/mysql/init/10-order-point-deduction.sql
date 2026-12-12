USE elm_trade;

SET @upgrade = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'orders' AND COLUMN_NAME = 'point_count'),
    'SELECT 1',
    'ALTER TABLE orders ADD COLUMN point_count INT NOT NULL DEFAULT 0'
);
PREPARE point_deduction_upgrade FROM @upgrade;
EXECUTE point_deduction_upgrade;
DEALLOCATE PREPARE point_deduction_upgrade;

SET @upgrade = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'orders' AND COLUMN_NAME = 'point_discount_amount'),
    'SELECT 1',
    'ALTER TABLE orders ADD COLUMN point_discount_amount DECIMAL(10,2) NOT NULL DEFAULT 0'
);
PREPARE point_deduction_upgrade FROM @upgrade;
EXECUTE point_deduction_upgrade;
DEALLOCATE PREPARE point_deduction_upgrade;

USE elm_point;

SET @upgrade = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'point_transactions' AND COLUMN_NAME = 'discount_cents'),
    'SELECT 1',
    'ALTER TABLE point_transactions ADD COLUMN discount_cents BIGINT NOT NULL DEFAULT 0'
);
PREPARE point_deduction_upgrade FROM @upgrade;
EXECUTE point_deduction_upgrade;
DEALLOCATE PREPARE point_deduction_upgrade;
