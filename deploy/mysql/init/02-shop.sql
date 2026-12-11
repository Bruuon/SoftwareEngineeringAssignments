CREATE DATABASE IF NOT EXISTS elm_shop CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE elm_shop;

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `shops` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '店铺ID',
  `merchant_id` BIGINT NOT NULL COMMENT '所属商家ID',
  `shop_name` VARCHAR(100) NOT NULL COMMENT '店铺名称',
  `address` VARCHAR(255) NOT NULL COMMENT '店铺地址',
  `longitude` DECIMAL(10,6) NULL COMMENT '高德 GCJ-02 经度',
  `latitude` DECIMAL(10,6) NULL COMMENT '高德 GCJ-02 纬度',
  `phone` VARCHAR(20) NOT NULL COMMENT '店铺联系电话',
  `description` VARCHAR(500) NULL COMMENT '店铺描述',
  `logo` VARCHAR(255) NULL COMMENT '店铺Logo地址',
  `min_order_amount` DECIMAL(10, 2) NOT NULL DEFAULT 0 COMMENT '起送价，商品总额低于此不可下单',
  `delivery_fee` DECIMAL(10, 2) NOT NULL DEFAULT 0 COMMENT '配送费',
  `audit_status` TINYINT NOT NULL DEFAULT 0 COMMENT '审核状态：0待审核，1审核通过，2审核拒绝',
  `business_status` TINYINT NOT NULL DEFAULT 0 COMMENT '经营状态：0休息中，1营业中，2临时闭店，3已关店',
  `platform_status` TINYINT NOT NULL DEFAULT 1 COMMENT '平台状态：0平台停用，1平台启用',
  `reject_reason` VARCHAR(255) NULL COMMENT '审核拒绝原因',
  `reviewed_by` BIGINT NULL COMMENT '审核管理员ID',
  `reviewed_at` DATETIME NULL COMMENT '审核时间',
  `closed_at` DATETIME NULL COMMENT '关店时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_shops_merchant_id_shop_name` UNIQUE (`merchant_id`, `shop_name`),
  KEY `idx_shops_reviewed_by` (`reviewed_by`),
  KEY `idx_shops_audit_status_created_at` (`audit_status`, `created_at`),
  KEY `idx_shops_customer_filter` (`audit_status`, `business_status`, `platform_status`),
  CONSTRAINT `chk_shops_audit_status` CHECK (`audit_status` IN (0, 1, 2)),
  CONSTRAINT `chk_shops_business_status` CHECK (`business_status` IN (0, 1, 2, 3)),
  CONSTRAINT `chk_shops_location` CHECK (
    (longitude IS NULL AND latitude IS NULL) OR
    (longitude IS NOT NULL AND latitude IS NOT NULL AND longitude BETWEEN -180 AND 180 AND latitude BETWEEN -90 AND 90)
  ),
  CONSTRAINT `chk_shops_platform_status` CHECK (`platform_status` IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='店铺及经营状态表';

CREATE TABLE IF NOT EXISTS `categories` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '分类ID',
  `shop_id` BIGINT NOT NULL COMMENT '所属店铺ID',
  `type` TINYINT NOT NULL COMMENT '分类类型：1菜品分类，2套餐分类',
  `name` VARCHAR(50) NOT NULL COMMENT '分类名称',
  `sort` INT NOT NULL DEFAULT 0 COMMENT '排序值',
  `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删除，1已删除',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_categories_shop_id_name_type` UNIQUE (`shop_id`, `name`, `type`),
  KEY `idx_categories_shop_type_deleted_sort` (`shop_id`, `type`, `is_deleted`, `sort`),
  CONSTRAINT `fk_categories_shop_id_shops` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_categories_type` CHECK (`type` IN (1, 2)),
  CONSTRAINT `chk_categories_sort` CHECK (`sort` >= 0),
  CONSTRAINT `chk_categories_is_deleted` CHECK (`is_deleted` IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='店铺分类表';

CREATE TABLE IF NOT EXISTS `dishes` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '菜品ID',
  `shop_id` BIGINT NOT NULL COMMENT '所属店铺ID',
  `category_id` BIGINT NOT NULL COMMENT '所属分类ID',
  `name` VARCHAR(100) NOT NULL COMMENT '菜品名称',
  `price` DECIMAL(10, 2) NOT NULL COMMENT '菜品价格',
  `stock` INT NOT NULL DEFAULT 0 COMMENT '菜品库存',
  `image` VARCHAR(255) NULL COMMENT '菜品图片地址',
  `description` VARCHAR(500) NULL COMMENT '菜品描述',
  `status` TINYINT NOT NULL DEFAULT 0 COMMENT '售卖状态：0下架，1上架',
  `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删除，1已删除',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_dishes_shop_id_name` UNIQUE (`shop_id`, `name`),
  KEY `idx_dishes_shop_category_status_deleted` (`shop_id`, `category_id`, `status`, `is_deleted`),
  KEY `idx_dishes_category_id` (`category_id`),
  CONSTRAINT `fk_dishes_shop_id_shops` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_dishes_category_id_categories` FOREIGN KEY (`category_id`) REFERENCES `categories` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_dishes_price` CHECK (`price` > 0),
  CONSTRAINT `chk_dishes_stock` CHECK (`stock` >= 0),
  CONSTRAINT `chk_dishes_status` CHECK (`status` IN (0, 1)),
  CONSTRAINT `chk_dishes_is_deleted` CHECK (`is_deleted` IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='菜品表';

CREATE TABLE IF NOT EXISTS `dish_flavors` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '菜品口味ID',
  `dish_id` BIGINT NOT NULL COMMENT '所属菜品ID',
  `name` VARCHAR(50) NOT NULL COMMENT '口味名称',
  `value` VARCHAR(255) NOT NULL COMMENT '口味选项JSON字符串',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_dish_flavors_dish_id_name` UNIQUE (`dish_id`, `name`),
  CONSTRAINT `fk_dish_flavors_dish_id_dishes` FOREIGN KEY (`dish_id`) REFERENCES `dishes` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='菜品口味表';

CREATE TABLE IF NOT EXISTS `setmeals` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '套餐ID',
  `shop_id` BIGINT NOT NULL COMMENT '所属店铺ID',
  `category_id` BIGINT NOT NULL COMMENT '所属分类ID',
  `name` VARCHAR(100) NOT NULL COMMENT '套餐名称',
  `price` DECIMAL(10, 2) NOT NULL COMMENT '套餐价格',
  `image` VARCHAR(255) NULL COMMENT '套餐图片地址',
  `description` VARCHAR(500) NULL COMMENT '套餐描述',
  `status` TINYINT NOT NULL DEFAULT 0 COMMENT '售卖状态：0下架，1上架',
  `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删除，1已删除',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_setmeals_shop_id_name` UNIQUE (`shop_id`, `name`),
  KEY `idx_setmeals_shop_category_status_deleted` (`shop_id`, `category_id`, `status`, `is_deleted`),
  KEY `idx_setmeals_category_id` (`category_id`),
  CONSTRAINT `fk_setmeals_shop_id_shops` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_setmeals_category_id_categories` FOREIGN KEY (`category_id`) REFERENCES `categories` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_setmeals_price` CHECK (`price` > 0),
  CONSTRAINT `chk_setmeals_status` CHECK (`status` IN (0, 1)),
  CONSTRAINT `chk_setmeals_is_deleted` CHECK (`is_deleted` IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='套餐表';

CREATE TABLE IF NOT EXISTS `setmeal_dishes` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '套餐菜品关系ID',
  `setmeal_id` BIGINT NOT NULL COMMENT '套餐ID',
  `dish_id` BIGINT NOT NULL COMMENT '菜品ID',
  `copies` INT NOT NULL COMMENT '菜品份数',
  `sort` INT NOT NULL DEFAULT 0 COMMENT '排序值',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_setmeal_dishes_setmeal_id_dish_id` UNIQUE (`setmeal_id`, `dish_id`),
  KEY `idx_setmeal_dishes_dish_id` (`dish_id`),
  CONSTRAINT `fk_setmeal_dishes_setmeal_id_setmeals` FOREIGN KEY (`setmeal_id`) REFERENCES `setmeals` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_setmeal_dishes_dish_id_dishes` FOREIGN KEY (`dish_id`) REFERENCES `dishes` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_setmeal_dishes_copies` CHECK (`copies` > 0),
  CONSTRAINT `chk_setmeal_dishes_sort` CHECK (`sort` >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='套餐菜品关系表';

CREATE TABLE IF NOT EXISTS `shop_audit` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `shop_id` BIGINT NOT NULL,
  `merchant_id` BIGINT NOT NULL,
  `new_shop_name` VARCHAR(100) NULL,
  `new_address` VARCHAR(255) NULL,
  `new_longitude` DECIMAL(10,6) NULL COMMENT '待审核的高德 GCJ-02 经度',
  `new_latitude` DECIMAL(10,6) NULL COMMENT '待审核的高德 GCJ-02 纬度',
  `new_phone` VARCHAR(20) NULL,
  `status` TINYINT NOT NULL DEFAULT 0 COMMENT '0 待审核 1 通过 2 拒绝',
  `reason` VARCHAR(255) NULL COMMENT '拒绝原因',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_shop_audit_shop_status` (`shop_id`, `status`),
  CONSTRAINT `chk_shop_audit_location` CHECK (
    (new_longitude IS NULL AND new_latitude IS NULL) OR
    (new_longitude IS NOT NULL AND new_latitude IS NOT NULL AND new_longitude BETWEEN -180 AND 180 AND new_latitude BETWEEN -90 AND 90)
  ),
  CONSTRAINT `fk_shop_audit_shop` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='店铺信息变更审核表';

CREATE TABLE IF NOT EXISTS undo_log (
    branch_id BIGINT NOT NULL,
    xid VARCHAR(128) NOT NULL,
    context VARCHAR(128) NOT NULL,
    rollback_info LONGBLOB NOT NULL,
    log_status INT NOT NULL,
    log_created DATETIME(6) NOT NULL,
    log_modified DATETIME(6) NOT NULL,
    UNIQUE KEY ux_undo_log (xid, branch_id)
) ENGINE=InnoDB;

START TRANSACTION;

INSERT INTO shops (
    id, merchant_id, shop_name, address, longitude, latitude, phone, description, logo,
    min_order_amount, delivery_fee,
    audit_status, business_status, platform_status, reject_reason, reviewed_by, reviewed_at, closed_at
) VALUES
    (900001, 900001, '演示轻食店',   '天津市津南区天津大学北洋园校区明德南道附近（示例位置）', 117.314100, 38.998000, '13900000002', '用于交付演示的营业店铺',     '/images/shops/demo-shop.png', 20.00, 3.00, 1, 1, 1, NULL, 900001, CURRENT_TIMESTAMP, NULL),
    (900002, 900001, '演示烧烤夜宵', '天津市津南区天津大学北洋园校区东门附近（示例位置）', 117.324900, 38.996800, '13900000002', '晚间营业的烧烤店，起送价较高', NULL, 40.00, 5.00, 1, 1, 1, NULL, 900001, CURRENT_TIMESTAMP, NULL),
    (900003, 900001, '演示早餐铺',   '天津市津南区天津大学北洋园校区留园附近（示例位置）', 117.321100, 39.004100,  '13900000002', '临时闭店中，用于演示打烊不能下单', NULL, 0.00, 2.00, 1, 2, 1, NULL, 900001, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    (900004, 900002, '川香小馆',     '天津市津南区天津大学北洋园校区地铁站附近（示例位置）', 117.308800, 38.992900,   '13900000004', '免配送费的川菜馆',           NULL, 30.00, 0.00, 1, 1, 1, NULL, 900001, CURRENT_TIMESTAMP, NULL),
    (900005, 900002, '川香二店',     '天津市津南区天津大学北洋园校区地铁站A口附近（示例位置）', 117.307550, 38.993300,  '13900000004', '刚提交、等待管理员审核的新店', NULL, 0.00, 0.00, 0, 0, 1, NULL, NULL, NULL, NULL)
ON DUPLICATE KEY UPDATE
    merchant_id = VALUES(merchant_id),
    shop_name = VALUES(shop_name),
    address = VALUES(address),
    longitude = VALUES(longitude),
    latitude = VALUES(latitude),
    phone = VALUES(phone),
    description = VALUES(description),
    logo = VALUES(logo),
    min_order_amount = VALUES(min_order_amount),
    delivery_fee = VALUES(delivery_fee),
    audit_status = VALUES(audit_status),
    business_status = VALUES(business_status),
    platform_status = VALUES(platform_status),
    reject_reason = VALUES(reject_reason),
    reviewed_by = VALUES(reviewed_by),
    reviewed_at = VALUES(reviewed_at),
    closed_at = VALUES(closed_at),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO categories (
    id,
    shop_id,
    type,
    name,
    sort,
    is_deleted
) VALUES
    (900001, 900001, 1, '热销推荐', 1, 0),
    (900002, 900001, 1, '主食精选', 2, 0),
    (900003, 900001, 1, '饮品小食', 3, 0),
    (900004, 900001, 2, '超值套餐', 4, 0),
    (900005, 900002, 1, '烤串', 1, 0),
    (900006, 900002, 1, '酒水', 2, 0),
    (900007, 900002, 2, '夜宵套餐', 3, 0),
    (900008, 900003, 1, '包子粥品', 1, 0),
    (900009, 900004, 1, '招牌川菜', 1, 0),
    (900010, 900004, 1, '主食', 2, 0),
    (900011, 900004, 2, '双人套餐', 3, 0),
    (900012, 900003, 2, '早餐套餐', 2, 0),
    (900013, 900005, 1, '招牌川菜', 1, 0),
    (900014, 900005, 2, '双人套餐', 2, 0)
ON DUPLICATE KEY UPDATE
    shop_id = VALUES(shop_id),
    type = VALUES(type),
    name = VALUES(name),
    sort = VALUES(sort),
    is_deleted = VALUES(is_deleted),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO dishes (
    id,
    shop_id,
    category_id,
    name,
    price,
    stock,
    image,
    description,
    status,
    is_deleted
) VALUES
    (900001, 900001, 900001, '招牌牛肉饭', 18.00, 100, '/images/dishes/beef-rice.png', '米饭搭配牛肉和时蔬', 1, 0),
    (900002, 900001, 900001, '香煎鸡腿饭', 22.00, 80, '/images/dishes/chicken-rice.png', '鸡腿肉搭配米饭和青菜', 1, 0),
    (900003, 900001, 900002, '番茄鸡蛋面', 16.00, 90, '/images/dishes/tomato-noodles.png', '番茄汤底搭配鸡蛋面', 1, 0),
    (900004, 900001, 900002, '黑椒牛柳意面', 26.00, 60, '/images/dishes/beef-pasta.png', '黑椒牛柳搭配意面', 1, 0),
    (900005, 900001, 900003, '柠檬红茶', 8.00, 120, '/images/dishes/lemon-tea.png', '清爽柠檬风味红茶', 1, 0),
    (900006, 900001, 900003, '蒜香鸡翅', 12.00, 70, '/images/dishes/chicken-wings.png', '蒜香风味小食', 1, 0),
    (900007, 900001, 900002, '咖喱鸡排饭', 24.00, 0, NULL, '已售罄，用于演示库存不足', 1, 0),
    (900008, 900001, 900003, '芝士蛋糕', 15.00, 30, NULL, '已下架，用于演示停售', 0, 0),
    (900009, 900002, 900005, '羊肉串（10串）', 30.00, 200, NULL, '新疆羊肉现烤', 1, 0),
    (900010, 900002, 900005, '烤茄子', 12.00, 50, NULL, '蒜蓉烤茄子', 1, 0),
    (900011, 900002, 900005, '烤韭菜', 8.00, 60, NULL, '孜然烤韭菜', 1, 0),
    (900012, 900002, 900006, '冰镇啤酒', 6.00, 300, NULL, '500ml 罐装', 1, 0),
    (900013, 900002, 900006, '酸梅汤', 5.00, 100, NULL, '解腻酸梅汤', 1, 0),
    (900014, 900003, 900008, '鲜肉包', 3.00, 100, NULL, '手工鲜肉包', 1, 0),
    (900015, 900003, 900008, '小米粥', 4.00, 100, NULL, '暖胃小米粥', 1, 0),
    (900016, 900004, 900009, '麻婆豆腐', 18.00, 80, '/images/dishes/mapo-tofu.png', '麻辣鲜香', 1, 0),
    (900017, 900004, 900009, '回锅肉', 32.00, 60, NULL, '经典川味', 1, 0),
    (900018, 900004, 900009, '水煮牛肉', 45.00, 40, NULL, '麻辣过瘾', 1, 0),
    (900019, 900004, 900010, '米饭', 2.00, 500, NULL, '东北大米', 1, 0),
    (900020, 900004, 900010, '担担面', 16.00, 90, NULL, '芝麻酱香', 1, 0),
    (900021, 900005, 900013, '宫保鸡丁', 28.00, 50, NULL, '甜辣下饭', 1, 0),
    (900022, 900005, 900013, '鱼香肉丝', 26.00, 50, NULL, '经典鱼香', 1, 0)
ON DUPLICATE KEY UPDATE
    shop_id = VALUES(shop_id),
    category_id = VALUES(category_id),
    name = VALUES(name),
    price = VALUES(price),
    stock = VALUES(stock),
    image = VALUES(image),
    description = VALUES(description),
    status = VALUES(status),
    is_deleted = VALUES(is_deleted),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO dish_flavors (
    id,
    dish_id,
    name,
    value
) VALUES
    (900001, 900001, '辣度', '["不辣","微辣","中辣"]'),
    (900002, 900001, '米饭份量', '["正常","加饭"]'),
    (900003, 900003, '口味', '["清淡","正常","加酸"]'),
    (900004, 900005, '温度', '["常温","少冰","去冰"]'),
    (900005, 900009, '辣度', '["微辣","中辣","特辣"]'),
    (900006, 900016, '辣度', '["微辣","中辣","特辣"]'),
    (900007, 900018, '辣度', '["中辣","特辣"]')
ON DUPLICATE KEY UPDATE
    dish_id = VALUES(dish_id),
    name = VALUES(name),
    value = VALUES(value),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO setmeals (
    id, shop_id, category_id, name, price, image, description, status, is_deleted
) VALUES
    (900001, 900001, 900004, '牛肉饭双人餐', 39.90, NULL, '两份招牌牛肉饭配两杯柠檬红茶', 1, 0),
    (900002, 900001, 900004, '单人工作餐',   23.00, NULL, '番茄鸡蛋面配蒜香鸡翅',       1, 0),
    (900003, 900002, 900007, '深夜撸串套餐', 49.00, NULL, '羊肉串、烤韭菜、两罐啤酒',   1, 0),
    (900004, 900004, 900011, '川味双人餐',   68.00, NULL, '回锅肉、麻婆豆腐、两碗米饭', 1, 0),
    (900005, 900004, 900011, '停售的旧套餐', 50.00, NULL, '已停售，顾客端不可见',       0, 0),
    (900006, 900003, 900012, '早餐组合',     6.00,  NULL, '两个鲜肉包配一碗小米粥',     1, 0)
ON DUPLICATE KEY UPDATE
    shop_id = VALUES(shop_id),
    category_id = VALUES(category_id),
    name = VALUES(name),
    price = VALUES(price),
    image = VALUES(image),
    description = VALUES(description),
    status = VALUES(status),
    is_deleted = VALUES(is_deleted),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO setmeal_dishes (
    id, setmeal_id, dish_id, copies, sort
) VALUES
    (900001, 900001, 900001, 2, 1),
    (900002, 900001, 900005, 2, 2),
    (900003, 900002, 900003, 1, 1),
    (900004, 900002, 900006, 1, 2),
    (900005, 900003, 900009, 1, 1),
    (900006, 900003, 900011, 1, 2),
    (900007, 900003, 900012, 2, 3),
    (900008, 900004, 900017, 1, 1),
    (900009, 900004, 900016, 1, 2),
    (900010, 900004, 900019, 2, 3),
    (900011, 900005, 900020, 1, 1),
    (900012, 900006, 900014, 2, 1),
    (900013, 900006, 900015, 1, 2)
ON DUPLICATE KEY UPDATE
    setmeal_id = VALUES(setmeal_id),
    dish_id = VALUES(dish_id),
    copies = VALUES(copies),
    sort = VALUES(sort),
    updated_at = CURRENT_TIMESTAMP;

COMMIT;
