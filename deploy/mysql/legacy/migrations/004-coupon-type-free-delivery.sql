-- 已有数据库执行一次：红包类型放开到 5（免配送费）。新库跑 schema.sql 即已包含。
ALTER TABLE `coupon_templates` DROP CHECK `chk_coupon_templates_type`;
ALTER TABLE `coupon_templates` ADD CONSTRAINT `chk_coupon_templates_type` CHECK (`type` IN (1, 2, 3, 4, 5));
