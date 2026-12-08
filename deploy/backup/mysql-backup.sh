#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────────────────────
# MySQL 的每日備份（compose.prod.yaml 的 backup 服務；README〈部署〉的〈備份與還原〉）。
#
#   mysql-backup.sh          每天在 BACKUP_TIME（台灣時間）備份一次，一直執行
#   mysql-backup.sh now      立刻備份一次就結束（第一次部署後、要升級或搬移前手動執行）
#
# 環境變數：
#   MYSQL_HOST          資料庫主機（預設 mysql，即 compose 的服務名稱）
#   MYSQL_DATABASE      要備份的資料庫（預設 sslecture）
#   MYSQL_ROOT_PASSWORD 以 root 匯出（取得一致的快照需要的權限）
#   BACKUP_DIR          備份檔放的資料夾（預設 /backups，compose 對應到主機的 ./backups）
#   BACKUP_TIME         每天幾點備份，HH:MM，台灣時間（預設 03:00）
#   BACKUP_KEEP_DAYS    保留幾天，較舊的自動刪除（預設 14）
#
# 備份檔：sslecture-YYYYMMDD-HHMMSS.sql.gz。先寫成 .partial，完整寫完、檢查過才改名，
# 所以資料夾裡的 .sql.gz 都是完整的；成功後更新 last-success（健康檢查看它）。
# ─────────────────────────────────────────────────────────────────────────────
set -euo pipefail
# 備份檔含所有人的資料（密碼雜湊、學員心得）：只有擁有者能讀
umask 077

MYSQL_HOST=${MYSQL_HOST:-mysql}
MYSQL_DATABASE=${MYSQL_DATABASE:-sslecture}
BACKUP_DIR=${BACKUP_DIR:-/backups}
BACKUP_TIME=${BACKUP_TIME:-03:00}
BACKUP_KEEP_DAYS=${BACKUP_KEEP_DAYS:-14}
export TZ=Asia/Taipei
# 密碼不放在命令列（別人用 ps 看得到），由環境變數交給 mysqldump
export MYSQL_PWD=${MYSQL_ROOT_PASSWORD:?須設定 MYSQL_ROOT_PASSWORD}

log() { echo "$(date '+%Y-%m-%d %H:%M:%S') [backup] $*"; }

backup_once() {
  mkdir -p "$BACKUP_DIR"
  local name="sslecture-$(date +%Y%m%d-%H%M%S).sql.gz"
  local partial="$BACKUP_DIR/.$name.partial"
  log "開始備份 $MYSQL_DATABASE → $name"
  # --single-transaction：InnoDB 的一致快照，備份時網站照常使用、不鎖表
  if mysqldump --host="$MYSQL_HOST" --user=root \
      --single-transaction --quick --routines --triggers --events \
      --set-gtid-purged=OFF --no-tablespaces --add-drop-database \
      --databases "$MYSQL_DATABASE" | gzip -9 > "$partial" \
    && gzip -t "$partial"; then
    mv "$partial" "$BACKUP_DIR/$name"
    date +%s > "$BACKUP_DIR/last-success"
    log "完成：$name（$(du -h "$BACKUP_DIR/$name" | cut -f1)）"
  else
    rm -f "$partial"
    log "失敗：$name 沒有寫入，保留既有的備份"
    return 1
  fi
  # 只刪除超過保留天數、而且不是最新的那一份（避免長時間失敗後連最後一份都被刪掉）
  local newest
  newest=$(ls -1t "$BACKUP_DIR"/sslecture-*.sql.gz 2>/dev/null | head -n 1)
  find "$BACKUP_DIR" -maxdepth 1 -name 'sslecture-*.sql.gz' -mtime "+$((BACKUP_KEEP_DAYS - 1))" \
    ! -path "$newest" -print -delete | sed 's/^/  刪除過期的備份：/'
}

if [ "${1:-}" = now ]; then
  backup_once
  exit
fi

[[ "$BACKUP_TIME" =~ ^[0-2][0-9]:[0-5][0-9]$ ]] || { log "BACKUP_TIME 須為 HH:MM：$BACKUP_TIME"; exit 2; }
log "每天 $BACKUP_TIME（台灣時間）備份 $MYSQL_DATABASE 到 $BACKUP_DIR，保留 $BACKUP_KEEP_DAYS 天"
# 剛啟動、最近 24 小時內沒有成功的備份（第一次部署、主機停機過）：先備份一次
last=$(cat "$BACKUP_DIR/last-success" 2>/dev/null || echo 0)
if [ $(($(date +%s) - last)) -ge 86400 ]; then
  backup_once || true
fi
while true; do
  next=$(date -d "today $BACKUP_TIME" +%s)
  [ "$next" -le "$(date +%s)" ] && next=$(date -d "tomorrow $BACKUP_TIME" +%s)
  sleep $((next - $(date +%s)))
  # 失敗時記錄並等明天，不讓整個服務結束；健康檢查會因為 last-success 過舊而變成 unhealthy
  backup_once || true
done
