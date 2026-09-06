-- 轻量级多商家外卖服务平台第一批建表脚本
-- 需求基线：docs/database-design.md
-- 说明：仅创建 admins、users、merchants、shops 四张表，不插入初始化数据。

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
