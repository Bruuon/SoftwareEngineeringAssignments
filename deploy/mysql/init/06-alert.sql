SET NAMES utf8mb4;
CREATE DATABASE IF NOT EXISTS elm_alert CHARACTER SET utf8mb4;
USE elm_alert;

CREATE TABLE IF NOT EXISTS alert_rules (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(64) NOT NULL,
    metric VARCHAR(32) NOT NULL,
    endpoint_pattern VARCHAR(128) NOT NULL DEFAULT '/**',
    threshold DOUBLE NOT NULL DEFAULT 0,
    window_seconds INT NOT NULL DEFAULT 60,
    silence_seconds INT NOT NULL DEFAULT 300,
    severity VARCHAR(20) NOT NULL DEFAULT 'WARNING',
    channels VARCHAR(128) NOT NULL DEFAULT 'LOG',
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS alert_events (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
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
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_alert_event_created (created_at, id),
    KEY idx_alert_event_status (status, created_at)
) ENGINE=InnoDB;

INSERT IGNORE INTO alert_rules
    (id, name, metric, endpoint_pattern, threshold, window_seconds, silence_seconds, severity, channels)
VALUES
    (1, '下单接口错误率', 'ERROR_RATE', '/api/v1/orders/**', 5, 60, 300, 'CRITICAL', 'LOG,WEBHOOK'),
    (2, '店铺接口错误率', 'ERROR_RATE', '/api/v1/shops/**', 5, 60, 300, 'WARNING', 'LOG'),
    (3, '支付链路平均延迟', 'AVG_LATENCY', '/api/v1/**', 800, 60, 300, 'WARNING', 'LOG'),
    (4, '网关服务端错误数', 'ERROR_COUNT', '/**', 20, 60, 600, 'CRITICAL', 'LOG');
