#!/usr/bin/env bash
set -eu

# 用十六进制把密码传给 MySQL，避免密码里的引号或反斜杠改变 SQL。
create_service_user() {
    local domain="$1"
    local password_hex
    password_hex=$(printf '%s' "$2" | od -An -v -tx1 | tr -d ' \n')
    MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot <<SQL
SET @credential = CONVERT(UNHEX('$password_hex') USING utf8mb4);
SET @statement = CONCAT("CREATE USER 'elm_${domain}'@'%' IDENTIFIED BY ", QUOTE(@credential));
PREPARE create_account FROM @statement;
EXECUTE create_account;
DEALLOCATE PREPARE create_account;
GRANT SELECT, INSERT, UPDATE, DELETE ON \`elm_${domain}\`.* TO 'elm_${domain}'@'%';
SQL
}

create_service_user account "$ACCOUNT_DB_PASSWORD"
create_service_user shop "$SHOP_DB_PASSWORD"
create_service_user coupon "$COUPON_DB_PASSWORD"
create_service_user trade "$TRADE_DB_PASSWORD"
