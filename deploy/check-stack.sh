#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────────────────────
# 以 compose.prod.yaml 啟動整套服務並檢查（CI 的 image 工作；本機也可執行）：
#   1. 後端健康、沒有示範帳號、可以註冊、以非 root 帳號執行
#   2. 放在代理後面時以 X-Forwarded-For 記錄使用者的 IP（嘗試次數限制依它計算）
#   3. 較大的回應以 gzip 壓縮（名冊一次帶回所有心得）
#   4. 每日備份服務：啟動時就備份一次；之後刪改資料再從備份還原，每個資料表都與備份時相同，
#      中文與表情符號沒有變成亂碼
#   5. 每個服務的日誌有大小上限（不會塞滿硬碟）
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

echo '── 3. 較大的回應有壓縮'
token=$(curl -fsS -X POST -H 'Content-Type: application/json' \
  -d '{"identifier":"stack.student","password":"Abcdef1!"}' "$api/auth/login" |
  sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p')
encoding=$(curl -fsS -o /dev/null -w '%header{content-encoding} %{size_download}' \
  -H 'Accept-Encoding: gzip' -H "Authorization: Bearer $token" "$api/courses")
plain=$(curl -fsS -o /dev/null -w '%{size_download}' -H "Authorization: Bearer $token" "$api/courses")
echo "GET /courses：$plain 位元組，壓縮後 ${encoding#* }"
[ "${encoding%% *}" = gzip ] || { echo "回應沒有壓縮（'$encoding'）" >&2; exit 1; }
echo 'ok'

echo '── 4. 備份與還原'
wait_healthy backup
# Text a careless dump would garble (a character-set mismatch): Chinese and a 4-byte emoji
curl -fsS -X PATCH -H 'Content-Type: application/json' -H "Authorization: Bearer $token" \
  -d '{"realName":"王小明 🙏"}' "$api/auth/me" | grep -q '"success":true'
# Every table's checksum, to compare after the restore (not just the one account below)
checksums() {
  local tables
  tables=$(sql "SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE()
                AND table_type = 'BASE TABLE' ORDER BY table_name;" | paste -sd, -)
  sql "CHECKSUM TABLE $tables;"
}
# Nothing writes between the snapshot and the backup
compose stop backend
before=$(checksums)
compose exec -T backup /scripts/mysql-backup.sh now
file=$(compose exec -T backup sh -c 'ls -1t /backups/sslecture-*.sql.gz | head -n 1')
echo "最新的備份：$file"
[ "$(stat -c %a "backups/$(basename "$file")")" = 600 ] || { echo '備份檔應只有擁有者能讀' >&2; exit 1; }
# 備份之後的變動：刪掉剛註冊的學員、改掉另一筆資料
sql "DELETE FROM auth_attempts; DELETE FROM users WHERE username = 'stack.student';
     UPDATE churches SET name = CONCAT(name, '?') ORDER BY name LIMIT 1;"
[ "$(sql "SELECT COUNT(*) FROM users WHERE username = 'stack.student';")" = 0 ]
[ "$(checksums)" != "$before" ] || { echo '刪改之後資料應該不同' >&2; exit 1; }
compose run --rm --entrypoint /scripts/mysql-restore.sh backup "$file"
# 還原後每一個資料表都與備份時完全相同
after=$(checksums)
if [ "$after" != "$before" ]; then
  echo '還原後與備份時不同的資料表：' >&2
  diff <(echo "$before") <(echo "$after") >&2 || true
  exit 1
fi
echo "$(echo "$after" | wc -l) 個資料表與備份時相同"
compose start backend
wait_healthy backend
# 還原後學員回來了，可以登入，中文與表情符號的姓名沒有變成亂碼
token=$(curl -fsS -X POST -H 'Content-Type: application/json' \
  -d '{"identifier":"stack.student","password":"Abcdef1!"}' "$api/auth/login" |
  sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p')
[ -n "$token" ] || { echo '還原後學員無法登入' >&2; exit 1; }
curl -fsS -H "Authorization: Bearer $token" "$api/auth/me" | grep -q '"realName":"王小明 🙏"' ||
  { echo '還原後的姓名不對（亂碼？）' >&2; exit 1; }
echo 'ok'

echo '── 5. 日誌的大小上限'
for svc in mysql backend backup; do
  config=$(docker inspect -f '{{.HostConfig.LogConfig.Type}} {{index .HostConfig.LogConfig.Config "max-size"}} {{index .HostConfig.LogConfig.Config "max-file"}}' "$(compose ps -q "$svc")")
  [ "$config" = 'json-file 10m 5' ] || { echo "$svc 的日誌設定是 '$config'" >&2; exit 1; }
done
echo 'ok'
