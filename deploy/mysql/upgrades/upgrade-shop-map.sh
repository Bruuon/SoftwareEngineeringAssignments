#!/usr/bin/env bash
# 在仓库根目录执行，沿用现有部署的 Compose 项目名。
set -eu

docker compose exec -T mysql bash -ec '
    export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"
    mysql -uroot
' < deploy/mysql/upgrades/02-shop-map.sql
