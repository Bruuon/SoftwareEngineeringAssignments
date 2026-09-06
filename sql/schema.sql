-- 轻量级多商家外卖服务平台建表脚本
-- 需求基线：docs/database-design.md
-- 说明：创建 admins、users、merchants、shops、categories、dishes、dish_flavors、setmeals、setmeal_dishes，不插入初始化数据。

CREATE TABLE IF NOT EXISTS `admins` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '管理员ID',
  `account` VARCHAR(50) NOT NULL COMMENT '管理员登录账号',
  `password` VARCHAR(100) NOT NULL COMMENT '登录密码加密结果',
  `name` VARCHAR(50) NOT NULL COMMENT '管理员姓名',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '账号状态：0禁用，1启用',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_admins_account` UNIQUE (`account`),
  CONSTRAINT `chk_admins_status` CHECK (`status` IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='平台管理员账号表';

CREATE TABLE IF NOT EXISTS `users` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '顾客ID',
  `phone` VARCHAR(20) NOT NULL COMMENT '顾客手机号',
  `password` VARCHAR(100) NOT NULL COMMENT '登录密码加密结果',
  `nickname` VARCHAR(50) NOT NULL COMMENT '顾客昵称',
  `gender` TINYINT NULL COMMENT '性别：0未知，1男，2女',
  `avatar` VARCHAR(255) NULL COMMENT '头像地址',
  `payment_password` VARCHAR(100) NULL COMMENT '虚拟支付密码加密结果',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '账号状态：0禁用，1启用',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_users_phone` UNIQUE (`phone`),
  CONSTRAINT `chk_users_gender` CHECK (`gender` IS NULL OR `gender` IN (0, 1, 2)),
  CONSTRAINT `chk_users_status` CHECK (`status` IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='顾客账号表';

CREATE TABLE IF NOT EXISTS `merchants` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '商家ID',
  `phone` VARCHAR(20) NOT NULL COMMENT '商家手机号',
  `password` VARCHAR(100) NOT NULL COMMENT '登录密码加密结果',
  `merchant_name` VARCHAR(100) NOT NULL COMMENT '商家名称',
  `contact_name` VARCHAR(50) NOT NULL COMMENT '联系人姓名',
  `audit_status` TINYINT NOT NULL DEFAULT 0 COMMENT '审核状态：0待审核，1审核通过，2审核拒绝',
  `account_status` TINYINT NOT NULL DEFAULT 0 COMMENT '账号状态：0禁用，1启用',
  `reject_reason` VARCHAR(255) NULL COMMENT '审核拒绝原因',
  `reviewed_by` BIGINT NULL COMMENT '审核管理员ID',
  `reviewed_at` DATETIME NULL COMMENT '审核时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_merchants_phone` UNIQUE (`phone`),
  KEY `idx_merchants_audit_status_created_at` (`audit_status`, `created_at`),
  KEY `idx_merchants_reviewed_by` (`reviewed_by`),
  CONSTRAINT `fk_merchants_reviewed_by_admins` FOREIGN KEY (`reviewed_by`) REFERENCES `admins` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_merchants_audit_status` CHECK (`audit_status` IN (0, 1, 2)),
  CONSTRAINT `chk_merchants_account_status` CHECK (`account_status` IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='商家账号及审核信息表';

CREATE TABLE IF NOT EXISTS `shops` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '店铺ID',
  `merchant_id` BIGINT NOT NULL COMMENT '所属商家ID',
  `shop_name` VARCHAR(100) NOT NULL COMMENT '店铺名称',
  `address` VARCHAR(255) NOT NULL COMMENT '店铺地址',
  `phone` VARCHAR(20) NOT NULL COMMENT '店铺联系电话',
  `description` VARCHAR(500) NULL COMMENT '店铺描述',
  `logo` VARCHAR(255) NULL COMMENT '店铺Logo地址',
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
  CONSTRAINT `fk_shops_merchant_id_merchants` FOREIGN KEY (`merchant_id`) REFERENCES `merchants` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_shops_reviewed_by_admins` FOREIGN KEY (`reviewed_by`) REFERENCES `admins` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_shops_audit_status` CHECK (`audit_status` IN (0, 1, 2)),
  CONSTRAINT `chk_shops_business_status` CHECK (`business_status` IN (0, 1, 2, 3)),
  CONSTRAINT `chk_shops_platform_status` CHECK (`platform_status` IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='店铺及经营状态表';

CREATE TABLE IF NOT EXISTS `categories` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '分类ID',
  `shop_id` BIGINT NOT NULL COMMENT '所属店铺ID',
  `type` TINYINT NOT NULL COMMENT '分类类型：1菜品分类，2套餐分类',
  `name` VARCHAR(50) NOT NULL COMMENT '分类名称',
  `sort` INT NOT NULL DEFAULT 0 COMMENT '排序值',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_categories_shop_id_name_type` UNIQUE (`shop_id`, `name`, `type`),
  KEY `idx_categories_shop_id_type_sort` (`shop_id`, `type`, `sort`),
  CONSTRAINT `fk_categories_shop_id_shops` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_categories_type` CHECK (`type` IN (1, 2)),
  CONSTRAINT `chk_categories_sort` CHECK (`sort` >= 0)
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
