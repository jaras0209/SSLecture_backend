#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────────────────────
# 以 compose.prod.yaml 啟動整套服務並檢查（CI 的 image 工作；本機也可執行）：
#   1. 後端健康、沒有示範帳號、可以註冊、以非 root 帳號執行
#   2. 放在代理後面時以 X-Forwarded-For 記錄使用者的 IP（嘗試次數限制依它計算）
#   3. 每日備份服務：啟動時就備份一次；之後刪掉資料再從備份還原，資料完整回來
#   4. 每個服務的日誌有大小上限（不會塞滿硬碟）
#
# 需要先有 .env（見 .env.example）與 sslecture-backend 映像。結束時不關閉服務：
#   docker compose -f compose.prod.yaml down -v
# ─────────────────────────────────────────────────────────────────────────────
set -euo pipefail
cd "$(dirname "$0")/.."
compose() { docker compose -f compose.prod.yaml "$@"; }
api=http://127.0.0.1:8080
sql() {
  compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -N sslecture' <<<"$1"
}
wait_healthy() {
  local id status
  id=$(compose ps -q "$1")
  for _ in $(seq 1 60); do
    status=$(docker inspect -f '{{.State.Health.Status}}' "$id")
    [ "$status" = healthy ] && { echo "$1: healthy"; return 0; }
    [ "$status" = unhealthy ] && break
    sleep 5
  done
  echo "$1: $status" >&2
  compose logs "$1" >&2
  return 1
}

compose up -d --no-build
wait_healthy backend

echo '── 1. 後端'
curl -fsS "$api/actuator/health" | grep -q '"status":"UP"'
# 正式環境沒有示範帳號
curl -sS -X POST -H 'Content-Type: application/json' \
  -d '{"identifier":"admin","password":"123456"}' "$api/auth/login" | grep -q INVALID_CREDENTIALS
# 教會等正式資料已建立：可以註冊一位學員
curl -fsS -X POST -H 'Content-Type: application/json' \
  -d '{"username":"stack.student","password":"Abcdef1!","church":"愛與話語"}' \
  "$api/auth/register" | grep -q '"success":true'
[ "$(compose exec -T backend id -u)" != 0 ]
echo 'ok'

echo '── 2. 代理送來的使用者 IP'
curl -sS -o /dev/null -X POST -H 'Content-Type: application/json' -H 'X-Forwarded-For: 203.0.113.7' \
  -d '{"identifier":"stack.student","password":"wrong-one"}' "$api/auth/login"
ip=$(sql "SELECT ip FROM auth_attempts WHERE subject = 'stack.student' ORDER BY attempted_at DESC LIMIT 1;")
[ "$ip" = 203.0.113.7 ] || { echo "記錄的 IP 是 '$ip'，不是代理送來的 203.0.113.7" >&2; exit 1; }
echo 'ok'

echo '── 3. 備份與還原'
wait_healthy backup
compose exec -T backup /scripts/mysql-backup.sh now
file=$(compose exec -T backup sh -c 'ls -1t /backups/sslecture-*.sql.gz | head -n 1')
echo "最新的備份：$file"
[ "$(stat -c %a "backups/$(basename "$file")")" = 600 ] || { echo '備份檔應只有擁有者能讀' >&2; exit 1; }
# 備份之後的變動：刪掉剛註冊的學員
sql "DELETE FROM auth_attempts; DELETE FROM users WHERE username = 'stack.student';"
[ "$(sql "SELECT COUNT(*) FROM users WHERE username = 'stack.student';")" = 0 ]
compose stop backend
compose run --rm --entrypoint /scripts/mysql-restore.sh backup "$file"
compose start backend
wait_healthy backend
# 還原後學員回來了，可以登入
curl -fsS -X POST -H 'Content-Type: application/json' \
  -d '{"identifier":"stack.student","password":"Abcdef1!"}' "$api/auth/login" | grep -q accessToken
echo 'ok'

echo '── 4. 日誌的大小上限'
for svc in mysql backend backup; do
  config=$(docker inspect -f '{{.HostConfig.LogConfig.Type}} {{index .HostConfig.LogConfig.Config "max-size"}} {{index .HostConfig.LogConfig.Config "max-file"}}' "$(compose ps -q "$svc")")
  [ "$config" = 'json-file 10m 5' ] || { echo "$svc 的日誌設定是 '$config'" >&2; exit 1; }
done
echo 'ok'
