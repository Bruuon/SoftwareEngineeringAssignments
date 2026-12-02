-- 已有数据库执行一次：膨胀模式（随机/任务）与任务增幅配置，流水记任务类型。新库跑 schema.sql 即已包含。
ALTER TABLE `coupon_templates`
  ADD COLUMN `inflate_mode` TINYINT NOT NULL DEFAULT 1 COMMENT '膨胀模式：1随机，2任务' AFTER `inflate_valid_hours`,
  ADD COLUMN `inflate_task_rules` VARCHAR(255) NULL COMMENT '任务模式各任务的固定增幅（分），JSON' AFTER `inflate_mode`;
ALTER TABLE `coupon_logs`
  ADD COLUMN `task_type` VARCHAR(32) NULL COMMENT '任务膨胀时完成的任务类型' AFTER `source`;
