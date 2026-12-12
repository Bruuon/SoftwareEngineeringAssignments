CREATE DATABASE IF NOT EXISTS elm_point CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE elm_point;

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `point_accounts` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '积分账户ID',
  `user_id` BIGINT NOT NULL COMMENT '顾客ID',
  `balance` INT NOT NULL DEFAULT 0 COMMENT '当前可用积分',
  `total_earned` INT NOT NULL DEFAULT 0 COMMENT '累计获得积分',
  `total_spent` INT NOT NULL DEFAULT 0 COMMENT '累计消费积分',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_point_accounts_user_id` UNIQUE (`user_id`),
  CONSTRAINT `chk_point_accounts_balance` CHECK (`balance` >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='顾客积分账户表';

CREATE TABLE IF NOT EXISTS `point_lots` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '积分批次ID',
  `account_id` BIGINT NOT NULL COMMENT '积分账户ID',
  `source_type` VARCHAR(32) NOT NULL COMMENT '来源：ORDER/COMMENT/ACTIVITY/BIRTHDAY/SIGN_IN/REFUND/ADJUST',
  `source_no` VARCHAR(64) NOT NULL COMMENT '来源业务单号',
  `points` INT NOT NULL COMMENT '本批次获得积分',
  `remaining` INT NOT NULL COMMENT '本批次剩余积分',
  `expires_at` DATETIME NOT NULL COMMENT '过期时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_point_lots_account_expiry` (`account_id`, `expires_at`, `id`),
  KEY `idx_point_lots_source` (`source_type`, `source_no`),
  CONSTRAINT `chk_point_lots_points` CHECK (`points` > 0),
  CONSTRAINT `chk_point_lots_remaining` CHECK (`remaining` >= 0 AND `remaining` <= `points`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='按过期时间分批的积分明细表';

CREATE TABLE IF NOT EXISTS `point_transactions` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '积分流水ID',
  `tx_no` VARCHAR(64) NOT NULL COMMENT '流水号',
  `biz_no` VARCHAR(80) NOT NULL COMMENT '业务编号',
  `user_id` BIGINT NOT NULL COMMENT '顾客ID',
  `tx_type` VARCHAR(32) NOT NULL COMMENT '类型：EARN/SPEND/REFUND/EXPIRE/ADJUST',
  `source_type` VARCHAR(32) NOT NULL COMMENT '来源渠道',
  `points` INT NOT NULL COMMENT '本次变动积分，始终为正数',
  `balance_after` INT NOT NULL COMMENT '变动后余额',
  `remark` VARCHAR(255) NULL COMMENT '备注',
  `created_at` DATETIME NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_point_transactions_tx_no` UNIQUE (`tx_no`),
  CONSTRAINT `uk_point_transactions_business` UNIQUE (`biz_no`, `tx_type`),
  KEY `idx_point_transactions_user_created` (`user_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='积分收支流水表';

CREATE TABLE IF NOT EXISTS `point_spend_allocations` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '消费分摊ID',
  `tx_id` BIGINT NOT NULL COMMENT '消费流水ID',
  `lot_id` BIGINT NOT NULL COMMENT '被扣减的积分批次ID',
  `points` INT NOT NULL COMMENT '从该批次扣减的积分',
  `expires_at` DATETIME NOT NULL COMMENT '批次原过期时间，用于取消时按原有效期退回',
  PRIMARY KEY (`id`),
  KEY `idx_point_spend_allocations_tx` (`tx_id`),
  CONSTRAINT `chk_point_spend_allocations_points` CHECK (`points` > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='积分消费按批次分摊记录';

CREATE TABLE IF NOT EXISTS `point_rules` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '积分规则ID',
  `rule_type` VARCHAR(16) NOT NULL COMMENT '规则类型：EARN/DEDUCT',
  `channel` VARCHAR(16) NOT NULL COMMENT '渠道：ORDER/COMMENT/ACTIVITY/BIRTHDAY',
  `name` VARCHAR(50) NOT NULL COMMENT '规则名称',
  `earn_type` VARCHAR(16) NULL COMMENT '获取方式：RATIO 按金额比例，FIXED 固定积分',
  `ratio` DECIMAL(10,4) NULL COMMENT '每消费 1 元获得的积分',
  `fixed_points` INT NULL COMMENT '固定奖励积分',
  `valid_days` INT NOT NULL COMMENT '积分有效期天数',
  `min_order_amount` DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '最低订单金额',
  `points_per_yuan` INT NULL COMMENT '抵扣时多少积分抵 1 元',
  `max_deduct_ratio` DECIMAL(5,4) NULL COMMENT '单笔订单最多抵扣比例',
  `effective_from` DATE NULL COMMENT '生效日期',
  `effective_to` DATE NULL COMMENT '失效日期',
  `enabled` BOOLEAN NOT NULL DEFAULT TRUE COMMENT '是否启用',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='积分获取与抵扣规则表';

CREATE TABLE IF NOT EXISTS `point_goods` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '积分商品ID',
  `name` VARCHAR(80) NOT NULL COMMENT '商品名称',
  `description` VARCHAR(255) NULL COMMENT '商品说明',
  `points_price` INT NOT NULL COMMENT '所需积分',
  `stock` INT NOT NULL DEFAULT 0 COMMENT '库存',
  `enabled` BOOLEAN NOT NULL DEFAULT TRUE COMMENT '是否上架',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  CONSTRAINT `chk_point_goods_points_price` CHECK (`points_price` > 0),
  CONSTRAINT `chk_point_goods_stock` CHECK (`stock` >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='积分商城商品表';

CREATE TABLE IF NOT EXISTS `point_redemptions` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '兑换记录ID',
  `redemption_no` VARCHAR(64) NOT NULL COMMENT '兑换单号',
  `user_id` BIGINT NOT NULL COMMENT '顾客ID',
  `goods_id` BIGINT NOT NULL COMMENT '积分商品ID',
  `goods_name` VARCHAR(80) NOT NULL COMMENT '下单时的商品名称快照',
  `points` INT NOT NULL COMMENT '消耗积分',
  `created_at` DATETIME NOT NULL COMMENT '兑换时间',
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_point_redemptions_no` UNIQUE (`redemption_no`),
  KEY `idx_point_redemptions_user` (`user_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='积分商城兑换记录表';

INSERT IGNORE INTO `point_rules`
(`id`, `rule_type`, `channel`, `name`, `earn_type`, `ratio`, `fixed_points`, `valid_days`,
 `min_order_amount`, `points_per_yuan`, `max_deduct_ratio`, `effective_from`, `effective_to`, `enabled`)
VALUES
(1, 'EARN', 'ORDER', '下单积分', 'RATIO', 1.0000, NULL, 365, 0.00, NULL, NULL, NULL, NULL, TRUE),
(2, 'EARN', 'COMMENT', '评价订单积分', 'FIXED', NULL, 20, 180, 0.00, NULL, NULL, NULL, NULL, TRUE),
(3, 'EARN', 'ACTIVITY', '每日签到积分', 'FIXED', NULL, 10, 30, 0.00, NULL, NULL, NULL, NULL, TRUE),
(4, 'EARN', 'BIRTHDAY', '生日礼遇积分', 'FIXED', NULL, 100, 365, 0.00, NULL, NULL, NULL, NULL, TRUE),
(5, 'DEDUCT', 'ORDER', '订单积分抵扣', NULL, NULL, NULL, 365, 0.00, 100, 0.5000, NULL, NULL, TRUE);

INSERT IGNORE INTO `point_goods` (`id`, `name`, `description`, `points_price`, `stock`, `enabled`)
VALUES
(1, '5 元平台红包', '兑换后由平台发放 5 元红包一张', 500, 100, TRUE),
(2, '招牌甜品兑换券', '凭兑换记录到合作门店领取指定甜品一份', 300, 50, TRUE),
(3, '环保餐具套装', '积分商城限定周边，数量有限', 800, 20, TRUE);

INSERT IGNORE INTO `point_accounts` (`id`, `user_id`, `balance`, `total_earned`, `total_spent`)
VALUES (1, 900001, 1680, 2000, 320);

INSERT IGNORE INTO `point_lots`
(`id`, `account_id`, `source_type`, `source_no`, `points`, `remaining`, `expires_at`)
VALUES
(1, 1, 'ORDER', 'DEMO-ORDER-1', 1200, 1200, '2026-12-31 23:59:59'),
(2, 1, 'ACTIVITY', 'DEMO-ACTIVITY-1', 480, 480, '2027-06-30 23:59:59');

CREATE TABLE IF NOT EXISTS `undo_log` (
  `branch_id` BIGINT NOT NULL,
  `xid` VARCHAR(128) NOT NULL,
  `context` VARCHAR(128) NOT NULL,
  `rollback_info` LONGBLOB NOT NULL,
  `log_status` INT NOT NULL,
  `log_created` DATETIME(6) NOT NULL,
  `log_modified` DATETIME(6) NOT NULL,
  UNIQUE KEY `ux_undo_log` (`xid`, `branch_id`)
) ENGINE=InnoDB;
