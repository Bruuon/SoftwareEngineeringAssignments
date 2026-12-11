-- 给店铺和待审记录新增坐标字段，并把原始示例店铺定位到北洋园校区附近。
SET NAMES utf8mb4 COLLATE utf8mb4_unicode_ci;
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

-- 与 init/02-shop.sql 保持一致。只处理未选点的示例地址或完整保留的广州示例位置。
UPDATE shops AS shop
JOIN (
    SELECT 900001 AS id, 900001 AS merchant_id, '演示轻食店' AS shop_name,
           '演示市演示区幸福路100号' AS old_address,
           '广州市天河区（示例位置）' AS previous_address,
           113.327000 AS previous_longitude, 23.129000 AS previous_latitude,
           '天津市津南区天津大学北洋园校区明德南道附近（示例位置）' AS demo_address,
           117.314100 AS longitude, 38.998000 AS latitude
    UNION ALL
    SELECT 900002, 900001, '演示烧烤夜宵', '演示市演示区幸福路102号',
           '广州市天河区（示例位置）', 113.342000, 23.131000,
           '天津市津南区天津大学北洋园校区东门附近（示例位置）', 117.324900, 38.996800
    UNION ALL
    SELECT 900003, 900001, '演示早餐铺', '演示市演示区幸福路88号',
           '广州市海珠区（示例位置）', 113.315000, 23.099000,
           '天津市津南区天津大学北洋园校区留园附近（示例位置）', 117.321100, 39.004100
    UNION ALL
    SELECT 900004, 900002, '川香小馆', '演示市新城区人民路8号',
           '广州市天河区（示例位置）', 113.331000, 23.135000,
           '天津市津南区天津大学北洋园校区地铁站附近（示例位置）', 117.308800, 38.992900
    UNION ALL
    SELECT 900005, 900002, '川香二店', '演示市新城区人民路66号',
           '广州市天河区（示例位置）', 113.335000, 23.125000,
           '天津市津南区天津大学北洋园校区地铁站A口附近（示例位置）', 117.307550, 38.993300
) AS demo
  ON shop.id = demo.id
 AND shop.merchant_id = demo.merchant_id
 AND CAST(shop.shop_name AS BINARY) = CAST(demo.shop_name AS BINARY)
SET shop.address = demo.demo_address,
    shop.longitude = demo.longitude,
    shop.latitude = demo.latitude
WHERE (
    (shop.longitude IS NULL AND shop.latitude IS NULL
     AND CAST(shop.address AS BINARY) IN (
         CAST(demo.old_address AS BINARY),
         CAST(demo.previous_address AS BINARY),
         CAST(demo.demo_address AS BINARY)
     ))
    OR (CAST(shop.address AS BINARY) = CAST(demo.previous_address AS BINARY)
        AND shop.longitude = demo.previous_longitude
        AND shop.latitude = demo.previous_latitude)
  )
  -- 旧版地址申请可能没有坐标，先由商家处理这类待审核申请。
  AND NOT EXISTS (
      SELECT 1
      FROM shop_audit AS audit
      WHERE audit.shop_id = shop.id AND audit.status = 0
        AND audit.new_address IS NOT NULL
        AND audit.new_longitude IS NULL AND audit.new_latitude IS NULL
  );
