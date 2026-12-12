#!/usr/bin/env bash
set -eu

# 指标相关的三个数据库账号：
#   elm_metrics  基准测试脚本写入压测和评测结果
#   elm_grafana  Grafana 只读查询版本指标
#   elm_exporter mysqld-exporter 读取 MySQL 运行状态，不能读业务数据
# 已有数据卷不会再执行初始化脚本，可在 mysql 容器里手动运行本脚本补建账号。

run_as_root() {
    MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot
}

# 用十六进制把密码传给 MySQL，避免密码里的引号或反斜杠改变 SQL。
create_user() {
    local account="$1"
    local password_hex
    password_hex=$(printf '%s' "$2" | od -An -v -tx1 | tr -d ' \n')
    run_as_root <<SQL
SET @credential = CONVERT(UNHEX('$password_hex') USING utf8mb4);
SET @statement = CONCAT("CREATE USER IF NOT EXISTS '${account}'@'%' IDENTIFIED BY ", QUOTE(@credential));
PREPARE create_account FROM @statement;
EXECUTE create_account;
DEALLOCATE PREPARE create_account;
SQL
}

create_user elm_metrics "$METRICS_DB_PASSWORD"
create_user elm_grafana "$GRAFANA_DB_PASSWORD"
create_user elm_exporter "$EXPORTER_DB_PASSWORD"

run_as_root <<'SQL'
GRANT SELECT, INSERT, UPDATE, DELETE ON `elm_metrics`.* TO 'elm_metrics'@'%';
GRANT SELECT ON `elm_metrics`.* TO 'elm_grafana'@'%';
GRANT PROCESS, REPLICATION CLIENT ON *.* TO 'elm_exporter'@'%';
GRANT SELECT ON `performance_schema`.* TO 'elm_exporter'@'%';
ALTER USER 'elm_exporter'@'%' WITH MAX_USER_CONNECTIONS 3;
SQL
