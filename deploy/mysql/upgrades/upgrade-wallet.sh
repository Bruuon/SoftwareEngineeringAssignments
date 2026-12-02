#!/usr/bin/env bash
# 在仓库根目录执行；可用 COMPOSE_PROJECT_NAME 指定现有部署。
set -eu

docker compose exec -T mysql bash -ec '
    export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"
    mysql -uroot < /docker-entrypoint-initdb.d/05-wallet.sql
    bash /docker-entrypoint-initdb.d/05-service-users.sh wallet
    mysql -uroot
' < deploy/mysql/upgrades/01-wallet-payment.sql
