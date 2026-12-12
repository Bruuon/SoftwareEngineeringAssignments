#!/usr/bin/env bash
set -eu

# 用十六进制把密码传给 MySQL，避免密码里的引号或反斜杠改变 SQL。
create_service_user() {
    local domain="$1"
    local password_hex
    password_hex=$(printf '%s' "$2" | od -An -v -tx1 | tr -d ' \n')
    MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot <<SQL
SET @credential = CONVERT(UNHEX('$password_hex') USING utf8mb4);
SET @statement = CONCAT("CREATE USER IF NOT EXISTS 'elm_${domain}'@'%' IDENTIFIED BY ", QUOTE(@credential));
PREPARE create_account FROM @statement;
EXECUTE create_account;
DEALLOCATE PREPARE create_account;
GRANT SELECT, INSERT, UPDATE, DELETE ON \`elm_${domain}\`.* TO 'elm_${domain}'@'%';
SQL
}

# 已有数据卷单独升级时，仅创建对应服务的账号并授予该库权限。
if [ "${1:-}" = "wallet" ]; then
    create_service_user wallet "$WALLET_DB_PASSWORD"
    exit 0
fi
if [ "${1:-}" = "alert" ]; then
    create_service_user alert "$ALERT_DB_PASSWORD"
    exit 0
fi

if [ "${1:-}" = "point" ]; then
    create_service_user point "$POINT_DB_PASSWORD"
    exit 0
fi

create_service_user point "$POINT_DB_PASSWORD"
create_service_user wallet "$WALLET_DB_PASSWORD"
create_service_user alert "$ALERT_DB_PASSWORD"
create_service_user account "$ACCOUNT_DB_PASSWORD"
create_service_user shop "$SHOP_DB_PASSWORD"
create_service_user coupon "$COUPON_DB_PASSWORD"
create_service_user trade "$TRADE_DB_PASSWORD"
