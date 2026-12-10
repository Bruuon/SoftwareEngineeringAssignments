-- 集成测试用的精简表结构：与 deploy/mysql/init/06-alert.sql 保持字段一致，
-- 去掉 MySQL 专属的 ON UPDATE / ENGINE 语法，便于在 H2 的 MySQL 兼容模式下建表。
DROP TABLE IF EXISTS alert_events;
DROP TABLE IF EXISTS alert_rules;

CREATE TABLE alert_rules (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(64) NOT NULL,
    metric VARCHAR(32) NOT NULL,
    endpoint_pattern VARCHAR(128) NOT NULL DEFAULT '/**',
    threshold DOUBLE NOT NULL DEFAULT 0,
    window_seconds INT NOT NULL DEFAULT 60,
    silence_seconds INT NOT NULL DEFAULT 300,
    severity VARCHAR(20) NOT NULL DEFAULT 'WARNING',
    channels VARCHAR(128) NOT NULL DEFAULT 'LOG',
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE alert_events (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    rule_id BIGINT NOT NULL,
    rule_name VARCHAR(64) NOT NULL,
    metric VARCHAR(32) NOT NULL,
    endpoint VARCHAR(160) NOT NULL,
    severity VARCHAR(20) NOT NULL,
    observed_value DOUBLE NOT NULL,
    threshold DOUBLE NOT NULL,
    message VARCHAR(512) NOT NULL,
    channels VARCHAR(128) NOT NULL,
    notified BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO alert_rules
    (name, metric, endpoint_pattern, threshold, window_seconds, silence_seconds, severity, channels, enabled)
VALUES
    ('下单接口错误率', 'ERROR_RATE', '/api/v1/orders/**', 5, 60, 300, 'CRITICAL', 'LOG,WEBHOOK', TRUE),
    ('支付链路平均延迟', 'AVG_LATENCY', '/api/v1/**', 800, 60, 300, 'WARNING', 'LOG', TRUE);
