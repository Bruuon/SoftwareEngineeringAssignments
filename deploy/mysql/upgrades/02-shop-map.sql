-- 已有店铺与待审记录的坐标留空，商家可在编辑店铺时补录位置。
USE elm_shop;

SET @upgrade = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'shops' AND COLUMN_NAME = 'longitude'),
    'SELECT 1',
    'ALTER TABLE shops
        ADD COLUMN longitude DECIMAL(10,6) NULL COMMENT ''高德 GCJ-02 经度'' AFTER address,
        ADD COLUMN latitude DECIMAL(10,6) NULL COMMENT ''高德 GCJ-02 纬度'' AFTER longitude,
        ADD CONSTRAINT chk_shops_location CHECK (
            (longitude IS NULL AND latitude IS NULL) OR
            (longitude IS NOT NULL AND latitude IS NOT NULL AND longitude BETWEEN -180 AND 180 AND latitude BETWEEN -90 AND 90)
        )'
);
PREPARE shop_map_upgrade FROM @upgrade;
EXECUTE shop_map_upgrade;
DEALLOCATE PREPARE shop_map_upgrade;

SET @upgrade = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'shop_audit' AND COLUMN_NAME = 'new_longitude'),
    'SELECT 1',
    'ALTER TABLE shop_audit
        ADD COLUMN new_longitude DECIMAL(10,6) NULL COMMENT ''待审核的高德 GCJ-02 经度'' AFTER new_address,
        ADD COLUMN new_latitude DECIMAL(10,6) NULL COMMENT ''待审核的高德 GCJ-02 纬度'' AFTER new_longitude,
        ADD CONSTRAINT chk_shop_audit_location CHECK (
            (new_longitude IS NULL AND new_latitude IS NULL) OR
            (new_longitude IS NOT NULL AND new_latitude IS NOT NULL AND new_longitude BETWEEN -180 AND 180 AND new_latitude BETWEEN -90 AND 90)
        )'
);
PREPARE shop_map_upgrade FROM @upgrade;
EXECUTE shop_map_upgrade;
DEALLOCATE PREPARE shop_map_upgrade;
