CREATE DATABASE IF NOT EXISTS elm_account CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE elm_account;

SET NAMES utf8mb4;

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

CREATE TABLE IF NOT EXISTS `address_books` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '地址ID',
  `user_id` BIGINT NOT NULL COMMENT '所属顾客ID',
  `consignee` VARCHAR(50) NOT NULL COMMENT '收货人',
  `phone` VARCHAR(20) NOT NULL COMMENT '收货手机号',
  `region` VARCHAR(100) NOT NULL COMMENT '所在地区',
  `address_detail` VARCHAR(255) NOT NULL COMMENT '详细地址',
  `label` VARCHAR(20) NULL COMMENT '地址标签',
  `is_default` TINYINT NOT NULL DEFAULT 0 COMMENT '是否默认地址：0否，1是',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_address_books_user_id_is_default` (`user_id`, `is_default`),
  CONSTRAINT `fk_address_books_user_id_users` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_address_books_is_default` CHECK (`is_default` IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='顾客收货地址表';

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

CREATE TABLE IF NOT EXISTS registration_outbox (
    user_id BIGINT NOT NULL PRIMARY KEY
) ENGINE=InnoDB;

START TRANSACTION;

INSERT INTO admins (
    id,
    account,
    password,
    name,
    status
) VALUES (
    900001,
    'demo_admin',
    '$2a$10$zMKF7/kZD1ouq/fvbxfpHuQheKpDv44WEDUtrVW7yjStLIqpLhtI.',
    '演示管理员',
    1
) ON DUPLICATE KEY UPDATE
    account = VALUES(account),
    password = VALUES(password),
    name = VALUES(name),
    status = VALUES(status),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO users (
    id,
    phone,
    password,
    nickname,
    gender,
    avatar,
    payment_password,
    status
) VALUES
    (900001, '13900000001', '$2a$10$zMKF7/kZD1ouq/fvbxfpHuQheKpDv44WEDUtrVW7yjStLIqpLhtI.', '演示顾客', 0, NULL, NULL, 1),
    (900002, '13900000003', '$2a$10$zMKF7/kZD1ouq/fvbxfpHuQheKpDv44WEDUtrVW7yjStLIqpLhtI.', '新顾客', 1, NULL, NULL, 1)
ON DUPLICATE KEY UPDATE
    phone = VALUES(phone),
    password = VALUES(password),
    nickname = VALUES(nickname),
    gender = VALUES(gender),
    avatar = VALUES(avatar),
    payment_password = VALUES(payment_password),
    status = VALUES(status),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO merchants (
    id,
    phone,
    password,
    merchant_name,
    contact_name,
    audit_status,
    account_status,
    reject_reason,
    reviewed_by,
    reviewed_at
) VALUES
    (900001, '13900000002', '$2a$10$zMKF7/kZD1ouq/fvbxfpHuQheKpDv44WEDUtrVW7yjStLIqpLhtI.', '演示商家', '演示联系人', 1, 1, NULL, 900001, CURRENT_TIMESTAMP),
    (900002, '13900000004', '$2a$10$zMKF7/kZD1ouq/fvbxfpHuQheKpDv44WEDUtrVW7yjStLIqpLhtI.', '川味餐饮公司', '李老板', 1, 1, NULL, 900001, CURRENT_TIMESTAMP),
    (900003, '13900000005', '$2a$10$zMKF7/kZD1ouq/fvbxfpHuQheKpDv44WEDUtrVW7yjStLIqpLhtI.', '待审核商家', '王申请', 0, 1, NULL, NULL, NULL)
ON DUPLICATE KEY UPDATE
    phone = VALUES(phone),
    password = VALUES(password),
    merchant_name = VALUES(merchant_name),
    contact_name = VALUES(contact_name),
    audit_status = VALUES(audit_status),
    account_status = VALUES(account_status),
    reject_reason = VALUES(reject_reason),
    reviewed_by = VALUES(reviewed_by),
    reviewed_at = VALUES(reviewed_at),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO address_books (
    id,
    user_id,
    consignee,
    phone,
    region,
    address_detail,
    label,
    is_default
) VALUES
    (900001, 900001, '演示顾客', '13900000001', '演示市演示区', '幸福路100号1单元101室', '公司', 1),
    (900002, 900001, '演示顾客', '13900000001', '演示市新城区', '人民路20号3栋502', '家', 0),
    (900003, 900002, '新顾客',   '13900000003', '演示市演示区', '幸福路200号', '学校', 1)
ON DUPLICATE KEY UPDATE
    user_id = VALUES(user_id),
    consignee = VALUES(consignee),
    phone = VALUES(phone),
    region = VALUES(region),
    address_detail = VALUES(address_detail),
    label = VALUES(label),
    is_default = VALUES(is_default),
    updated_at = CURRENT_TIMESTAMP;

COMMIT;
