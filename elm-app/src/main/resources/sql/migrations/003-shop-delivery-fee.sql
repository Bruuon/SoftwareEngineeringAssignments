-- 已有数据库执行一次：店铺加起送价与配送费，订单加配送费快照。新库跑 schema.sql 即已包含。
ALTER TABLE `shops`
  ADD COLUMN `min_order_amount` DECIMAL(10, 2) NOT NULL DEFAULT 0 COMMENT '起送价，商品总额低于此不可下单' AFTER `logo`,
  ADD COLUMN `delivery_fee` DECIMAL(10, 2) NOT NULL DEFAULT 0 COMMENT '配送费' AFTER `min_order_amount`;
ALTER TABLE `orders`
  ADD COLUMN `delivery_fee` DECIMAL(10, 2) NOT NULL DEFAULT 0 COMMENT '配送费快照' AFTER `discount_amount`;
