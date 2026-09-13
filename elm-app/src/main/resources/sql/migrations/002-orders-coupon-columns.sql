-- 已有数据库执行一次：orders 表补红包相关三列。新库跑 schema.sql 即已包含，无需执行。
ALTER TABLE `orders`
  ADD COLUMN `coupon_code` VARCHAR(32) NULL COMMENT '使用的红包券码' AFTER `amount`,
  ADD COLUMN `discount_amount` DECIMAL(10, 2) NOT NULL DEFAULT 0 COMMENT '红包优惠额' AFTER `coupon_code`,
  ADD COLUMN `payable_amount` DECIMAL(10, 2) NOT NULL DEFAULT 0 COMMENT '应付金额 = amount - discount_amount' AFTER `discount_amount`;
