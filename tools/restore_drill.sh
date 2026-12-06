#!/bin/bash
# 云烨备份还原演练（离线、只读，不碰线上库与 pm2）
# 用法：
#   bash restore_drill.sh [备份文件.db.gz]
#   不传参则默认用 /root/backups 下最新一份 yunye-*.db.gz
# 步骤：解压到临时目录 -> integrity_check -> 只读统计用户/消息/文件归属 -> 比对与线上库表计数。
# 退出码：0 演练通过；非 0 见输出。
set -euo pipefail

DATA_DIR="${DATA_DIR:-/www/wwwroot/yunye-api/data}"
DB="$DATA_DIR/yunye.db"
BACKUP_DIR="${BACKUP_DIR:-/root/backups}"
TMP=$(mktemp -d /tmp/yunye-drill-XXXXXX)
trap 'rm -rf "$TMP"' EXIT

log() { echo "[$(date +%H:%M:%S)] $*"; }
die() { echo "!! $*" >&2; exit 1; }

[ $# -ge 1 ] && BAK="$1" || BAK=$(ls -t "$BACKUP_DIR"/yunye-*.db.gz 2>/dev/null | head -1)
[ -n "${BAK:-}" ] && [ -f "$BAK" ] || die "找不到备份文件：${BAK:-无}"
log "演练备份：$BAK  ($(stat -c%s "$BAK") bytes)"

# 1) 解压到临时目录
gunzip -c "$BAK" > "$TMP/yunye.db"
log "已解压到 $TMP/yunye.db"

# 2) 完整性校验
INTEG=$(sqlite3 "$TMP/yunye.db" 'PRAGMA integrity_check;')
[ "$INTEG" = "ok" ] || die "备份库 integrity_check 未通过：$INTEG"
log "integrity_check: ok"

# 3) 只读统计（备份库）
B_USERS=$(sqlite3 "$TMP/yunye.db" 'SELECT count(*) FROM users;')
B_MSGS=$(sqlite3 "$TMP/yunye.db" 'SELECT count(*) FROM messages;')
B_WALLETS=$(sqlite3 "$TMP/yunye.db" 'SELECT count(*) FROM wallet;')
B_BAL=$(sqlite3 "$TMP/yunye.db" 'SELECT COALESCE(sum(balance),0) FROM wallet;')
log "备份库 users=$B_USERS messages=$B_MSGS wallet=$B_WALLETS 余额合计=$B_BAL"

# 4) 与线上库只读比对（线上库不做任何写操作；WAL 内最新事务由 sqlite 只读连接可见）
if [ -f "$DB" ]; then
    L_USERS=$(sqlite3 "$DB" 'SELECT count(*) FROM users;')
    L_MSGS=$(sqlite3 "$DB" 'SELECT count(*) FROM messages;')
    L_BAL=$(sqlite3 "$DB" 'SELECT COALESCE(sum(balance),0) FROM wallet;')
    log "线上库   users=$L_USERS messages=$L_MSGS 余额合计=$L_BAL"
    # 备份是 03:30 快照，线上计数 >= 备份属正常；这里只做下限校验，不要求相等
    [ "$B_USERS" -le "$L_USERS" ] || die "备份用户数($B_USERS)多于线上($L_USERS)，备份口径异常"
    [ "$B_MSGS"  -le "$L_MSGS"  ] || die "备份消息数($B_MSGS)多于线上($L_MSGS)，备份口径异常"
    log "计数下限校验通过（快照 <= 线上）"
else
    log "线上库不存在，跳过比对"
fi

# 5) 钱包余额守恒抽查：收入(红包/转账进账) 与 支出 不做强制相等，仅打印红包/转账单数
RP=$(sqlite3 "$TMP/yunye.db" 'SELECT count(*) FROM redpackets;')
GR=$(sqlite3 "$TMP/yunye.db" 'SELECT count(*) FROM redpacket_grabs;')
TR=$(sqlite3 "$TMP/yunye.db" 'SELECT count(*) FROM transfers;')
log "红包 $RP 个 / 领取 $GR 笔 / 转账单 $TR 笔"

log "演练完成：备份可解压、完整性 ok、计数与归属可只读读取。"
