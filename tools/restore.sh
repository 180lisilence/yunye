#!/bin/bash
# 云烨服务端恢复脚本（L1 迁移 / 单机库损坏通用）
# 用法：
#   1) 从本地备份恢复到本机（默认）：
#        bash restore.sh /path/to/yunye-YYYY-MM-DD.db.gz [files-YYYY-MM-DD.tgz]
#   2) 只做体检不写盘：
#        bash restore.sh --check
#
# 前置：新机已装好 node20 / pm2 / sqlite3 / nginx；环境变量或下方常量按实际填写。
# 本脚本只动 /www/wwwroot/yunye-api 与 /www/wwwroot/yunye/files，不改 nginx 与域名。
set -euo pipefail

API_DIR="${API_DIR:-/www/wwwroot/yunye-api}"
DB_DIR="${DB_DIR:-$API_DIR/data}"
FILE_DIR="${FILE_DIR:-/www/wwwroot/yunye/files}"
DB="${DB:-$DB_DIR/yunye.db}"
SVC="${SVC:-yunye-api}"
HEALTH_URL="${HEALTH_URL:-http://127.0.0.1:3210/api/health}"

log() { echo "[$(date +%H:%M:%S)] $*"; }
die() { echo "!! $*" >&2; exit 1; }

[ $# -ge 1 ] || { echo "用法: bash restore.sh <db.gz> [files.tgz]   或   bash restore.sh --check"; exit 1; }

# ---------- 纯体检：不写盘 ----------
if [ "$1" = "--check" ]; then
    log "体检 $DB"
    [ -f "$DB" ] || die "数据库不存在：$DB"
    sqlite3 "$DB" 'PRAGMA integrity_check;' | grep -qx ok || die "integrity_check 未通过"
    log "用户数：$(sqlite3 "$DB" 'select count(*) from users;')"
    log "消息数：$(sqlite3 "$DB" 'select count(*) from messages;')"
    log "文件数：$(ls "$FILE_DIR" 2>/dev/null | wc -l)"
    log "health：$(curl -sk -o /dev/null -w '%{http_code}' "$HEALTH_URL")"
    log "体检完成"
    exit 0
fi

DB_GZ="$1"
FILES_TGZ="${2:-}"
[ -f "$DB_GZ" ] || die "备份文件不存在：$DB_GZ"

# ---------- 1. 停服务，清掉残留 WAL/SHM ----------
log "停止 $SVC"
pm2 stop "$SVC" 2>/dev/null || true
rm -f "$DB"-shm "$DB"-wal "$DB" 2>/dev/null || true

# ---------- 2. 解压恢复数据库 ----------
log "解压 $DB_GZ"
mkdir -p "$DB_DIR"
gunzip -c "$DB_GZ" > "$DB"

# 校验完整性
sqlite3 "$DB" 'PRAGMA integrity_check;' | grep -qx ok || die "恢复后的库 integrity_check 未通过，已中止，旧库未被覆盖写坏前请检查"
USERS=$(sqlite3 "$DB" 'select count(*) from users;')
MSGS=$(sqlite3 "$DB" 'select count(*) from messages;')
log "恢复完成：users=$USERS messages=$MSGS"

# ---------- 3. 恢复用户文件（可选） ----------
if [ -n "$FILES_TGZ" ] && [ -f "$FILES_TGZ" ]; then
    log "恢复文件目录 $FILES_TGZ"
    mkdir -p "$FILE_DIR"
    tar xzf "$FILES_TGZ" -C "$(dirname "$FILE_DIR")"
    log "文件数：$(ls "$FILE_DIR" | wc -l)"
else
    log "未提供 files.tgz，跳过文件目录恢复"
fi

# ---------- 4. 依赖与起服务 ----------
if [ ! -d "$API_DIR/node_modules" ]; then
    log "安装依赖"
    (cd "$API_DIR" && npm ci --omit=dev)
fi
pm2 start "$API_DIR/server.js" --name "$SVC" || pm2 restart "$SVC"
pm2 save

# ---------- 5. 验收 ----------
sleep 2
CODE=$(curl -sk -o /dev/null -w '%{http_code}' "$HEALTH_URL")
log "health=$CODE"
[ "$CODE" = "200" ] || die "健康检查非 200，查看 pm2 logs $SVC"
log "恢复完成。DNS / nginx 反代按《服务器下线预案》第四章 Step 4-5 配置。"
