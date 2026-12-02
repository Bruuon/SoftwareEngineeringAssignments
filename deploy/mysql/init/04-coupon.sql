CREATE DATABASE IF NOT EXISTS elm_coupon CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE elm_coupon;

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `coupon_templates` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '模板ID',
  `name` VARCHAR(100) NOT NULL COMMENT '模板名称',
  `type` TINYINT NOT NULL COMMENT '类型：1无门槛，2满减，3折扣，4品类，5免配送费',
  `face_value` BIGINT NOT NULL DEFAULT 0 COMMENT '面额（分），折扣券为0',
  `threshold` BIGINT NOT NULL DEFAULT 0 COMMENT '门槛（分），0为无门槛',
  `discount_rate` INT NULL COMMENT '折扣率百分制，80=8折，仅折扣券',
  `max_discount` BIGINT NULL COMMENT '折扣封顶（分），折扣券必填',
  `category_id` BIGINT NULL COMMENT '适用分类，仅品类券',
  `shop_id` BIGINT NULL COMMENT '适用店铺，NULL为全平台',
  `valid_mode` TINYINT NOT NULL COMMENT '有效期模式：1固定起止，2领取后N小时',
  `valid_from` DATETIME NULL COMMENT '固定模式起',
  `valid_to` DATETIME NULL COMMENT '固定模式止',
  `valid_hours` INT NULL COMMENT '相对模式：领取后有效小时数',
  `total_stock` INT NOT NULL COMMENT '发放总量',
  `remaining_stock` INT NOT NULL COMMENT '剩余库存',
  `per_user_limit` INT NOT NULL DEFAULT 1 COMMENT '每人限领',
  `status` TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0草稿，1生效中，2已暂停，3已结束',
  `inflatable` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否可膨胀',
  `inflate_max` BIGINT NULL COMMENT '膨胀上限（分）',
  `inflate_min_step` BIGINT NULL COMMENT '单次膨胀随机下限/保底增幅（分）',
  `inflate_max_step` BIGINT NULL COMMENT '单次膨胀随机上限（分）',
  `inflate_times` INT NULL COMMENT '单券可膨胀次数',
  `inflate_valid_hours` INT NULL COMMENT '膨胀后剩余有效小时数',
  `inflate_mode` TINYINT NOT NULL DEFAULT 1 COMMENT '膨胀模式：1随机，2任务',
  `inflate_task_rules` VARCHAR(255) NULL COMMENT '任务模式各任务的固定增幅（分），JSON：{"BROWSE_SHOPS":200,"SHARE":300}',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_coupon_templates_status` (`status`),
  CONSTRAINT `chk_coupon_templates_type` CHECK (`type` IN (1, 2, 3, 4, 5)),
  CONSTRAINT `chk_coupon_templates_status` CHECK (`status` IN (0, 1, 2, 3)),
  CONSTRAINT `chk_coupon_templates_stock` CHECK (`remaining_stock` >= 0 AND `remaining_stock` <= `total_stock`),
  CONSTRAINT `chk_coupon_templates_valid_mode` CHECK (`valid_mode` IN (1, 2))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='红包模板表';

CREATE TABLE IF NOT EXISTS `coupons` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '券实例ID',
  `code` VARCHAR(32) NOT NULL COMMENT '对外券码，随机不可猜',
  `template_id` BIGINT NOT NULL COMMENT '模板ID',
  `user_id` BIGINT NOT NULL COMMENT '归属用户',
  `request_id` VARCHAR(64) NULL COMMENT '领取幂等键',
  `face_value` BIGINT NOT NULL COMMENT '当前面额（分）',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1待使用，2已锁定，3已使用，4已过期',
  `valid_from` DATETIME NOT NULL,
  `valid_to` DATETIME NOT NULL,
  `inflate_count` INT NOT NULL DEFAULT 0 COMMENT '已膨胀次数',
  `order_id` BIGINT NULL COMMENT '核销订单',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_coupons_code` UNIQUE (`code`),
  CONSTRAINT `uk_coupons_request_id` UNIQUE (`request_id`),
  KEY `idx_coupons_user_status_valid_to` (`user_id`, `status`, `valid_to`),
  KEY `idx_coupons_template_user` (`template_id`, `user_id`),
  CONSTRAINT `fk_coupons_template` FOREIGN KEY (`template_id`) REFERENCES `coupon_templates` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `chk_coupons_status` CHECK (`status` IN (1, 2, 3, 4)),
  CONSTRAINT `chk_coupons_face_value` CHECK (`face_value` >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='红包实例表';

CREATE TABLE IF NOT EXISTS `coupon_logs` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '流水ID',
  `coupon_id` BIGINT NOT NULL,
  `coupon_code` VARCHAR(32) NOT NULL,
  `user_id` BIGINT NOT NULL,
  `action` VARCHAR(16) NOT NULL COMMENT 'GRANT/INFLATE/USE/EXPIRE',
  `amount_before` BIGINT NOT NULL COMMENT '变更前面额（分）',
  `amount_after` BIGINT NOT NULL COMMENT '变更后面额（分）',
  `platform_share` BIGINT NOT NULL DEFAULT 0 COMMENT '平台承担（分），仅USE',
  `merchant_share` BIGINT NOT NULL DEFAULT 0 COMMENT '商家承担（分），仅USE',
  `source` VARCHAR(64) NULL COMMENT '触发来源',
  `task_type` VARCHAR(32) NULL COMMENT '任务膨胀时完成的任务类型',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_coupon_logs_coupon` (`coupon_id`, `created_at`),
  KEY `idx_coupon_logs_user` (`user_id`, `created_at`),
  CONSTRAINT `fk_coupon_logs_coupon` FOREIGN KEY (`coupon_id`) REFERENCES `coupons` (`id`) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='红包流水表';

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

INSERT INTO coupon_templates (
    id, name, type, face_value, threshold, discount_rate, max_discount, category_id, shop_id,
    valid_mode, valid_from, valid_to, valid_hours, total_stock, remaining_stock, per_user_limit, status,
    inflatable, inflate_max, inflate_min_step, inflate_max_step, inflate_times, inflate_valid_hours, inflate_mode, inflate_task_rules
) VALUES
    (900001, '平台满 30 减 12',     2, 1200, 3000, NULL, NULL, NULL, NULL,
     2, NULL, NULL, 72, 1000, 998, 1, 1,
     0, NULL, NULL, NULL, NULL, NULL, 1, NULL),
    (900002, '新人无门槛 5 元',      1, 500, 0, NULL, NULL, NULL, NULL,
     2, NULL, NULL, 168, 10000, 9999, 1, 1,
     0, NULL, NULL, NULL, NULL, NULL, 1, NULL),
    (900003, '免配送费券',           5, 0, 2000, NULL, NULL, NULL, NULL,
     2, NULL, NULL, 48, 500, 500, 2, 1,
     0, NULL, NULL, NULL, NULL, NULL, 1, NULL),
    (900004, '川香小馆专属满 50 减 8', 2, 800, 5000, NULL, NULL, NULL, 900004,
     2, NULL, NULL, 72, 200, 200, 1, 1,
     0, NULL, NULL, NULL, NULL, NULL, 1, NULL),
    (900005, '可膨胀红包 3 元起',     1, 300, 0, NULL, NULL, NULL, NULL,
     2, NULL, NULL, 72, 300, 300, 1, 1,
     1, 1500, 100, 300, 3, 24, 1, NULL),
    (900006, '草稿：八折券封顶 10 元', 3, 0, 2000, 80, 1000, NULL, NULL,
     2, NULL, NULL, 72, 100, 100, 1, 0,
     0, NULL, NULL, NULL, NULL, NULL, 1, NULL),
    (900007, '轻食店专属满 20 减 3',   2, 300, 2000, NULL, NULL, NULL, 900001,
     2, NULL, NULL, 72, 300, 300, 1, 1,
     0, NULL, NULL, NULL, NULL, NULL, 1, NULL),
    (900008, '烧烤夜宵专属满 60 减 10', 2, 1000, 6000, NULL, NULL, NULL, 900002,
     2, NULL, NULL, 48, 200, 200, 1, 1,
     0, NULL, NULL, NULL, NULL, NULL, 1, NULL),
    (900009, '早餐铺无门槛 1 元',       1, 100, 0, NULL, NULL, NULL, 900003,
     2, NULL, NULL, 24, 500, 500, 2, 1,
     0, NULL, NULL, NULL, NULL, NULL, 1, NULL),
    (900010, '川香二店开业满 30 减 5（草稿）', 2, 500, 3000, NULL, NULL, NULL, 900005,
     2, NULL, NULL, 72, 100, 100, 1, 0,
     0, NULL, NULL, NULL, NULL, NULL, 1, NULL)
ON DUPLICATE KEY UPDATE
    name = VALUES(name),
    type = VALUES(type),
    face_value = VALUES(face_value),
    threshold = VALUES(threshold),
    discount_rate = VALUES(discount_rate),
    max_discount = VALUES(max_discount),
    category_id = VALUES(category_id),
    shop_id = VALUES(shop_id),
    valid_mode = VALUES(valid_mode),
    valid_hours = VALUES(valid_hours),
    total_stock = VALUES(total_stock),
    remaining_stock = VALUES(remaining_stock),
    per_user_limit = VALUES(per_user_limit),
    status = VALUES(status),
    inflatable = VALUES(inflatable),
    inflate_max = VALUES(inflate_max),
    inflate_min_step = VALUES(inflate_min_step),
    inflate_max_step = VALUES(inflate_max_step),
    inflate_times = VALUES(inflate_times),
    inflate_valid_hours = VALUES(inflate_valid_hours),
    inflate_mode = VALUES(inflate_mode),
    inflate_task_rules = VALUES(inflate_task_rules),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO coupons (
    id, code, template_id, user_id, request_id, face_value, status, valid_from, valid_to, inflate_count, order_id, version
) VALUES
    (900001, 'SEEDCPN0001', 900001, 900001, 'SEED:900001:900001', 1200, 2, DATE_SUB(NOW(), INTERVAL 4 DAY), DATE_ADD(NOW(), INTERVAL 30 DAY), 0, 900002, 1),
    (900002, 'SEEDCPN0002', 900001, 900001, 'SEED:900001:900001:2', 1200, 1, DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_ADD(NOW(), INTERVAL 30 DAY), 0, NULL, 0),
    (900003, 'SEEDCPN0003', 900002, 900001, 'REGISTER:900001:900002', 500, 1, DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_ADD(NOW(), INTERVAL 30 DAY), 0, NULL, 0)
ON DUPLICATE KEY UPDATE
    template_id = VALUES(template_id),
    user_id = VALUES(user_id),
    face_value = VALUES(face_value),
    status = VALUES(status),
    valid_from = VALUES(valid_from),
    valid_to = VALUES(valid_to),
    inflate_count = VALUES(inflate_count),
    order_id = VALUES(order_id),
    version = VALUES(version),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO coupon_logs (
    id, coupon_id, coupon_code, user_id, action, amount_before, amount_after, platform_share, merchant_share, source, task_type
) VALUES
    (900001, 900001, 'SEEDCPN0001', 900001, 'GRANT', 0, 1200, 0, 0, 'SEED', NULL),
    (900002, 900001, 'SEEDCPN0001', 900001, 'USE', 1200, 0, 700, 500, 'ORDER:900002', NULL),
    (900003, 900002, 'SEEDCPN0002', 900001, 'GRANT', 0, 1200, 0, 0, 'SEED', NULL),
    (900004, 900003, 'SEEDCPN0003', 900001, 'GRANT', 0, 500, 0, 0, 'REGISTER:900001:900002', NULL)
ON DUPLICATE KEY UPDATE
    coupon_id = VALUES(coupon_id),
    action = VALUES(action),
    amount_before = VALUES(amount_before),
    amount_after = VALUES(amount_after),
    platform_share = VALUES(platform_share),
    merchant_share = VALUES(merchant_share),
    source = VALUES(source);

COMMIT;
