CREATE TABLE IF NOT EXISTS shopping_cart_items (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `user_id` BIGINT NOT NULL,
    `shop_id` BIGINT NOT NULL,
    `dish_id` BIGINT NULL,
    `setmeal_id` BIGINT NULL,
    `item_type` TINYINT NOT NULL,
    `dish_flavor` VARCHAR(255) NULL,
    `quantity` INT NOT NULL DEFAULT 1,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS orders (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `order_no` VARCHAR(32) NOT NULL,
    `user_id` BIGINT NOT NULL,
    `shop_id` BIGINT NOT NULL,
    `address_book_id` BIGINT NULL,
    `status` TINYINT NOT NULL DEFAULT 1,
    `amount` DECIMAL(10, 2) NOT NULL,
    `coupon_code` VARCHAR(32) NULL,
    `discount_amount` DECIMAL(10, 2) NOT NULL DEFAULT 0,
    `delivery_fee` DECIMAL(10, 2) NOT NULL DEFAULT 0,
    `payable_amount` DECIMAL(10, 2) NOT NULL DEFAULT 0,
    `payment_method` TINYINT NULL,
    `paid_at` DATETIME NULL,
    `dispatched_at` DATETIME NULL,
    `completed_at` DATETIME NULL,
    `cancelled_at` DATETIME NULL,
    `cancel_reason` VARCHAR(255) NULL,
    `remark` VARCHAR(255) NULL,
    `consignee` VARCHAR(50) NOT NULL,
    `phone` VARCHAR(20) NOT NULL,
    `region` VARCHAR(100) NOT NULL,
    `address_detail` VARCHAR(255) NOT NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    CONSTRAINT `uk_orders_order_no` UNIQUE (`order_no`)
);

CREATE TABLE IF NOT EXISTS order_details (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `order_id` BIGINT NOT NULL,
    `dish_id` BIGINT NULL,
    `setmeal_id` BIGINT NULL,
    `item_type` TINYINT NOT NULL,
    `item_name` VARCHAR(100) NOT NULL,
    `item_image` VARCHAR(255) NULL,
    `dish_flavor` VARCHAR(255) NULL,
    `unit_price` DECIMAL(10, 2) NOT NULL,
    `quantity` INT NOT NULL,
    `amount` DECIMAL(10, 2) NOT NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    CONSTRAINT `fk_order_details_order_id_orders` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT
);
