SET NAMES utf8mb4;
USE elm_point;

SET @upgrade = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'point_goods' AND COLUMN_NAME = 'pickup_location'),
    'SELECT 1',
    'ALTER TABLE point_goods ADD COLUMN pickup_location VARCHAR(120) NULL'
);
PREPARE point_mall_upgrade FROM @upgrade;
EXECUTE point_mall_upgrade;
DEALLOCATE PREPARE point_mall_upgrade;

SET @upgrade = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'point_redemptions' AND COLUMN_NAME = 'request_id'),
    'SELECT 1',
    'ALTER TABLE point_redemptions
        ADD COLUMN request_id VARCHAR(64) NULL,
        ADD CONSTRAINT uk_point_redemptions_request UNIQUE (user_id, request_id)'
);
PREPARE point_mall_upgrade FROM @upgrade;
EXECUTE point_mall_upgrade;
DEALLOCATE PREPARE point_mall_upgrade;

SET @upgrade = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'point_redemptions' AND COLUMN_NAME = 'pickup_location'),
    'SELECT 1',
    'ALTER TABLE point_redemptions ADD COLUMN pickup_location VARCHAR(120) NULL'
);
PREPARE point_mall_upgrade FROM @upgrade;
EXECUTE point_mall_upgrade;
DEALLOCATE PREPARE point_mall_upgrade;

-- 首批开放到店兑换券，其他商品等履约方式接入后再配置。
UPDATE point_goods
SET pickup_location = '演示轻食店'
WHERE id = 2 AND name = '招牌甜品兑换券' AND pickup_location IS NULL;
