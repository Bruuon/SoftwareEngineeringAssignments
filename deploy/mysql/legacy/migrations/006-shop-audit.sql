-- 006 CR-7 店铺信息变更审核表（队友 96686c8 引入实体但未建表，此处补上）

-- CR-7 店铺信息变更审核：已通过的店铺改名称/地址时先落这里，管理员通过后再同步到 shops
CREATE TABLE IF NOT EXISTS `shop_audit` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `shop_id` BIGINT NOT NULL,
  `merchant_id` BIGINT NOT NULL,
  `new_shop_name` VARCHAR(100) NULL,
  `new_address` VARCHAR(255) NULL,
  `new_phone` VARCHAR(20) NULL,
  `status` TINYINT NOT NULL DEFAULT 0 COMMENT '0 待审核 1 通过 2 拒绝',
  `reason` VARCHAR(255) NULL COMMENT '拒绝原因',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_shop_audit_shop_status` (`shop_id`, `status`),
  CONSTRAINT `fk_shop_audit_shop` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='店铺信息变更审核表';
