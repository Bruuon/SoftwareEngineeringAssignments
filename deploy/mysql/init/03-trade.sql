CREATE DATABASE IF NOT EXISTS elm_trade CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE elm_trade;

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `shopping_cart_items` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '购物车条目ID',
  `user_id` BIGINT NOT NULL COMMENT '所属顾客ID',
  `shop_id` BIGINT NOT NULL COMMENT '所属店铺ID',
  `dish_id` BIGINT NULL COMMENT '菜品ID',
  `setmeal_id` BIGINT NULL COMMENT '套餐ID',
  `item_type` TINYINT NOT NULL COMMENT '条目类型：1菜品，2套餐',
  `dish_flavor` VARCHAR(255) NULL COMMENT '菜品口味',
  `quantity` INT NOT NULL DEFAULT 1 COMMENT '购买数量',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_shopping_cart_items_user_id_shop_id` (`user_id`, `shop_id`),
  KEY `idx_shopping_cart_items_shop_id` (`shop_id`),
  KEY `idx_shopping_cart_items_dish_id` (`dish_id`),
  KEY `idx_shopping_cart_items_setmeal_id` (`setmeal_id`),
  CONSTRAINT `chk_cart_items_item_type` CHECK (`item_type` IN (1, 2)),
  CONSTRAINT `chk_cart_items_quantity` CHECK (`quantity` > 0),
  CONSTRAINT `chk_cart_items_target` CHECK (
    (`item_type` = 1 AND `dish_id` IS NOT NULL AND `setmeal_id` IS NULL)
    OR (`item_type` = 2 AND `setmeal_id` IS NOT NULL AND `dish_id` IS NULL)
  )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='购物车条目表';

CREATE TABLE IF NOT EXISTS `orders` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '订单ID',
  `order_no` VARCHAR(32) NOT NULL COMMENT '订单号',
  `user_id` BIGINT NOT NULL COMMENT '下单顾客ID',
  `shop_id` BIGINT NOT NULL COMMENT '下单店铺ID',
  `address_book_id` BIGINT NULL COMMENT '下单地址来源ID',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '订单状态：1待付款，2待派送，3已派送，4已完成，5已取消',
  `amount` DECIMAL(10, 2) NOT NULL COMMENT '商品总额',
  `coupon_code` VARCHAR(32) NULL COMMENT '使用的红包券码',
  `discount_amount` DECIMAL(10, 2) NOT NULL DEFAULT 0 COMMENT '红包优惠额',
  `delivery_fee` DECIMAL(10, 2) NOT NULL DEFAULT 0 COMMENT '配送费快照',
  `payable_amount` DECIMAL(10, 2) NOT NULL DEFAULT 0 COMMENT '应付金额 = amount - discount_amount + delivery_fee',
  `payment_method` TINYINT NULL COMMENT '支付方式：1第三方支付，2钱包支付',
  `paid_at` DATETIME NULL COMMENT '支付时间',
  `dispatched_at` DATETIME NULL COMMENT '派送时间',
  `completed_at` DATETIME NULL COMMENT '完成时间',
  `cancelled_at` DATETIME NULL COMMENT '取消时间',
  `cancel_reason` VARCHAR(255) NULL COMMENT '取消原因',
  `remark` VARCHAR(255) NULL COMMENT '订单备注',
  `consignee` VARCHAR(50) NOT NULL COMMENT '收货人快照',
  `phone` VARCHAR(20) NOT NULL COMMENT '收货手机号快照',
  `region` VARCHAR(100) NOT NULL COMMENT '所在地区快照',
  `address_detail` VARCHAR(255) NOT NULL COMMENT '详细地址快照',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '下单时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_orders_order_no` UNIQUE (`order_no`),
  KEY `idx_orders_user_status_created_at` (`user_id`, `status`, `created_at`),
  KEY `idx_orders_shop_status_created_at` (`shop_id`, `status`, `created_at`),
  CONSTRAINT `chk_orders_status` CHECK (`status` IN (1, 2, 3, 4, 5)),
  CONSTRAINT `chk_orders_amount` CHECK (`amount` > 0),
  CONSTRAINT `chk_orders_payment_method` CHECK (`payment_method` IS NULL OR `payment_method` IN (1, 2))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='订单表';

CREATE TABLE IF NOT EXISTS `order_details` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '订单明细ID',
  `order_id` BIGINT NOT NULL COMMENT '订单ID',
  `dish_id` BIGINT NULL COMMENT '菜品ID',
  `setmeal_id` BIGINT NULL COMMENT '套餐ID',
  `item_type` TINYINT NOT NULL COMMENT '条目类型：1菜品，2套餐',
  `item_name` VARCHAR(100) NOT NULL COMMENT '商品名称快照',
  `item_image` VARCHAR(255) NULL COMMENT '商品图片快照',
  `dish_flavor` VARCHAR(255) NULL COMMENT '菜品口味快照',
  `unit_price` DECIMAL(10, 2) NOT NULL COMMENT '商品单价快照',
  `quantity` INT NOT NULL COMMENT '购买数量',
  `amount` DECIMAL(10, 2) NOT NULL COMMENT '明细金额',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_order_details_order_id` (`order_id`),
  KEY `idx_order_details_dish_id` (`dish_id`),
  KEY `idx_order_details_setmeal_id` (`setmeal_id`),
  CONSTRAINT `fk_order_details_order_id_orders` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_order_details_item_type` CHECK (`item_type` IN (1, 2)),
  CONSTRAINT `chk_order_details_target` CHECK (
    (`item_type` = 1 AND `dish_id` IS NOT NULL AND `setmeal_id` IS NULL)
    OR (`item_type` = 2 AND `setmeal_id` IS NOT NULL AND `dish_id` IS NULL)
  ),
  CONSTRAINT `chk_order_details_quantity` CHECK (`quantity` > 0),
  CONSTRAINT `chk_order_details_unit_price` CHECK (`unit_price` > 0),
  CONSTRAINT `chk_order_details_amount` CHECK (`amount` > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='订单明细表';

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

INSERT INTO shopping_cart_items (
    id, user_id, shop_id, dish_id, setmeal_id, item_type, dish_flavor, quantity
) VALUES
    (900001, 900001, 900001, 900001, NULL,   1, '微辣', 2),
    (900002, 900001, 900001, 900005, NULL,   1, '少冰', 1),
    (900003, 900001, 900001, NULL,   900002, 2, NULL,   1),
    (900004, 900001, 900004, 900016, NULL,   1, '中辣', 1),
    (900005, 900001, 900004, 900019, NULL,   1, NULL,   2)
ON DUPLICATE KEY UPDATE
    user_id = VALUES(user_id),
    shop_id = VALUES(shop_id),
    dish_id = VALUES(dish_id),
    setmeal_id = VALUES(setmeal_id),
    item_type = VALUES(item_type),
    dish_flavor = VALUES(dish_flavor),
    quantity = VALUES(quantity),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO orders (
    id, order_no, user_id, shop_id, address_book_id, status,
    amount, coupon_code, discount_amount, delivery_fee, payable_amount,
    payment_method, paid_at, dispatched_at, completed_at, cancelled_at, cancel_reason, remark,
    consignee, phone, region, address_detail, created_at
) VALUES
    (900001, 'SEED202609100001', 900001, 900001, 900001, 4,
     36.00, NULL, 0.00, 3.00, 39.00,
     NULL, NULL, DATE_SUB(NOW(), INTERVAL 5 DAY), DATE_SUB(NOW(), INTERVAL 5 DAY), NULL, NULL, '少放辣',
     '演示顾客', '13900000001', '演示市演示区', '幸福路100号1单元101室', DATE_SUB(NOW(), INTERVAL 5 DAY)),
    (900002, 'SEED202609120001', 900001, 900004, 900002, 4,
     68.00, 'SEEDCPN0001', 12.00, 0.00, 56.00,
     NULL, NULL, DATE_SUB(NOW(), INTERVAL 3 DAY), DATE_SUB(NOW(), INTERVAL 3 DAY), NULL, NULL, NULL,
     '演示顾客', '13900000001', '演示市新城区', '人民路20号3栋502', DATE_SUB(NOW(), INTERVAL 3 DAY)),
    (900003, 'SEED202609140001', 900001, 900002, 900001, 3,
     49.00, NULL, 0.00, 5.00, 54.00,
     NULL, NULL, DATE_SUB(NOW(), INTERVAL 1 DAY), NULL, NULL, NULL, '多加孜然',
     '演示顾客', '13900000001', '演示市演示区', '幸福路100号1单元101室', DATE_SUB(NOW(), INTERVAL 1 DAY)),
    (900004, 'SEED202609150001', 900001, 900001, 900001, 2,
     22.00, NULL, 0.00, 3.00, 25.00,
     NULL, NULL, NULL, NULL, NULL, NULL, NULL,
     '演示顾客', '13900000001', '演示市演示区', '幸福路100号1单元101室', DATE_SUB(NOW(), INTERVAL 1 HOUR)),
    (900005, 'SEED202609110001', 900001, 900001, 900001, 5,
     18.00, NULL, 0.00, 3.00, 21.00,
     NULL, NULL, NULL, NULL, DATE_SUB(NOW(), INTERVAL 4 DAY), '顾客取消', NULL,
     '演示顾客', '13900000001', '演示市演示区', '幸福路100号1单元101室', DATE_SUB(NOW(), INTERVAL 4 DAY)),
    (900006, 'SEED202609090001', 900001, 900003, 900001, 4,
     10.00, NULL, 0.00, 2.00, 12.00,
     NULL, NULL, DATE_SUB(NOW(), INTERVAL 6 DAY), DATE_SUB(NOW(), INTERVAL 6 DAY), NULL, NULL, '早点送',
     '演示顾客', '13900000001', '演示市演示区', '幸福路100号1单元101室', DATE_SUB(NOW(), INTERVAL 6 DAY)),
    (900007, 'SEED202609130001', 900002, 900002, 900003, 4,
     42.00, NULL, 0.00, 5.00, 47.00,
     NULL, NULL, DATE_SUB(NOW(), INTERVAL 2 DAY), DATE_SUB(NOW(), INTERVAL 2 DAY), NULL, NULL, NULL,
     '新顾客', '13900000003', '演示市演示区', '幸福路200号', DATE_SUB(NOW(), INTERVAL 2 DAY)),
    (900008, 'SEED202609150002', 900002, 900004, 900003, 2,
     34.00, NULL, 0.00, 0.00, 34.00,
     NULL, NULL, NULL, NULL, NULL, NULL, '不要香菜',
     '新顾客', '13900000003', '演示市演示区', '幸福路200号', DATE_SUB(NOW(), INTERVAL 30 MINUTE))
ON DUPLICATE KEY UPDATE
    user_id = VALUES(user_id),
    shop_id = VALUES(shop_id),
    address_book_id = VALUES(address_book_id),
    status = VALUES(status),
    amount = VALUES(amount),
    coupon_code = VALUES(coupon_code),
    discount_amount = VALUES(discount_amount),
    delivery_fee = VALUES(delivery_fee),
    payable_amount = VALUES(payable_amount),
    dispatched_at = VALUES(dispatched_at),
    completed_at = VALUES(completed_at),
    cancelled_at = VALUES(cancelled_at),
    cancel_reason = VALUES(cancel_reason),
    remark = VALUES(remark),
    consignee = VALUES(consignee),
    phone = VALUES(phone),
    region = VALUES(region),
    address_detail = VALUES(address_detail),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO order_details (
    id, order_id, dish_id, setmeal_id, item_type, item_name, item_image, dish_flavor, unit_price, quantity, amount
) VALUES
    (900001, 900001, 900001, NULL,   1, '招牌牛肉饭',   NULL, '微辣', 18.00, 2, 36.00),
    (900002, 900002, NULL,   900004, 2, '川味双人餐',   NULL, NULL,   68.00, 1, 68.00),
    (900003, 900003, NULL,   900003, 2, '深夜撸串套餐', NULL, NULL,   49.00, 1, 49.00),
    (900004, 900004, 900002, NULL,   1, '香煎鸡腿饭',   NULL, NULL,   22.00, 1, 22.00),
    (900005, 900005, 900001, NULL,   1, '招牌牛肉饭',   NULL, '不辣', 18.00, 1, 18.00),
    (900006, 900006, 900014, NULL,   1, '鲜肉包',       NULL, NULL,   3.00,  2, 6.00),
    (900007, 900006, 900015, NULL,   1, '小米粥',       NULL, NULL,   4.00,  1, 4.00),
    (900008, 900007, 900009, NULL,   1, '羊肉串（10串）', NULL, '中辣', 30.00, 1, 30.00),
    (900009, 900007, 900012, NULL,   1, '冰镇啤酒',     NULL, NULL,   6.00,  2, 12.00),
    (900010, 900008, 900016, NULL,   1, '麻婆豆腐',     NULL, '微辣', 18.00, 1, 18.00),
    (900011, 900008, 900020, NULL,   1, '担担面',       NULL, NULL,   16.00, 1, 16.00)
ON DUPLICATE KEY UPDATE
    order_id = VALUES(order_id),
    dish_id = VALUES(dish_id),
    setmeal_id = VALUES(setmeal_id),
    item_type = VALUES(item_type),
    item_name = VALUES(item_name),
    dish_flavor = VALUES(dish_flavor),
    unit_price = VALUES(unit_price),
    quantity = VALUES(quantity),
    amount = VALUES(amount);

COMMIT;
