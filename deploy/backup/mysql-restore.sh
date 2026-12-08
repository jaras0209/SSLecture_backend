#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────────────────────
# 從 mysql-backup.sh 的備份檔還原整個資料庫（README〈部署〉的〈備份與還原〉）。
# 會**覆蓋**目前的資料：先停止後端，還原後再啟動。
#
#   docker compose -f compose.prod.yaml stop backend
#   docker compose -f compose.prod.yaml run --rm --entrypoint /scripts/mysql-restore.sh backup \
#     /backups/sslecture-20261208-030000.sql.gz
#   docker compose -f compose.prod.yaml start backend
# ─────────────────────────────────────────────────────────────────────────────
set -euo pipefail

file=${1:?用法：mysql-restore.sh <備份檔.sql.gz>}
MYSQL_HOST=${MYSQL_HOST:-mysql}
export MYSQL_PWD=${MYSQL_ROOT_PASSWORD:?須設定 MYSQL_ROOT_PASSWORD}

[ -f "$file" ] || { echo "找不到備份檔：$file" >&2; exit 1; }
gzip -t "$file" || { echo "備份檔不完整或已損壞：$file" >&2; exit 1; }

echo "以 $file 還原（覆蓋目前的資料）…"
# 備份檔以 --databases --add-drop-database 匯出：先刪除整個資料庫再重建，還原後與備份時完全相同
# （包括 Liquibase 的紀錄，之後啟動的後端會補上備份之後新增的資料表）
gunzip -c "$file" | mysql --host="$MYSQL_HOST" --user=root
echo "還原完成。"
