#!/usr/bin/env bash
# practice-web 一键初始化数据库（Linux / macOS，MySQL 8）
# 用法：
#   bash deploy/init-db.sh
#   DB_HOST=127.0.0.1 DB_NAME=practice_web DB_USERNAME=root DB_PASSWORD=xxx bash deploy/init-db.sh
# 说明：未通过环境变量指定时，会自动读取上级目录的 application-secret.yml / application-local.yml；
#       仍缺少密码时会交互询问。脚本幂等，可重复执行。

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SQL_FILE="${SQL_FILE:-$SCRIPT_DIR/init-db.sql}"

[ -f "$SQL_FILE" ] || { echo "[init-db] 找不到 SQL 脚本：$SQL_FILE" >&2; exit 1; }
command -v mysql >/dev/null 2>&1 || { echo "[init-db] 未找到 mysql 客户端，请先安装 MySQL 客户端" >&2; exit 1; }

CONFIG_FILE="${CONFIG_FILE:-}"
if [ -z "$CONFIG_FILE" ]; then
  for f in "$SCRIPT_DIR/../application-secret.yml" "$SCRIPT_DIR/../application-local.yml" \
           "$SCRIPT_DIR/application-secret.yml" "$SCRIPT_DIR/application-local.yml"; do
    if [ -f "$f" ]; then CONFIG_FILE="$f"; break; fi
  done
fi

read_cfg() {
  local key="$1"
  [ -n "$CONFIG_FILE" ] && [ -f "$CONFIG_FILE" ] || return 0
  sed -n "s/^[[:space:]]*${key}:[[:space:]]*//p" "$CONFIG_FILE" \
    | head -n 1 \
    | sed -e 's/[[:space:]]*$//' -e 's/^"//' -e 's/"$//' -e "s/^'//" -e "s/'$//"
}

if [ -n "$CONFIG_FILE" ]; then
  echo "[init-db] 读取配置文件：$CONFIG_FILE"
fi

DB_HOST="${DB_HOST:-$(read_cfg DB_HOST)}"
DB_HOST="${DB_HOST:-127.0.0.1}"
PORT="${MYSQL_PORT:-3306}"
DB_USER="${DB_USERNAME:-$(read_cfg DB_USERNAME)}"
DB_USER="${DB_USER:-root}"
DATABASE="${DB_NAME:-$(read_cfg DB_NAME)}"
DATABASE="${DATABASE:-practice_web}"

if [ -z "${DB_PASSWORD+x}" ]; then
  if [ -n "$CONFIG_FILE" ] && grep -qE '^[[:space:]]*DB_PASSWORD:' "$CONFIG_FILE"; then
    DB_PASSWORD="$(read_cfg DB_PASSWORD)"
  else
    read -r -s -p "MySQL 密码（留空表示无密码）: " DB_PASSWORD
    echo
  fi
fi

echo "[init-db] 连接 ${DB_USER}@${DB_HOST}:${PORT} ，初始化数据库：${DATABASE}"

DB_ESC=$(printf '%s' "$DATABASE" | sed 's/[&/\]/\\&/g')
run_mysql() {
  MYSQL_PWD="$DB_PASSWORD" mysql --default-character-set=utf8mb4 \
    -h "$DB_HOST" -P "$PORT" -u "$DB_USER" --protocol=TCP "$@"
}

# 把 SQL 里的默认库名 practice_web 替换为实际库名后执行
sed "s/\`practice_web\`/\`${DB_ESC}\`/g" "$SQL_FILE" | run_mysql

# 校验：表数量 + 管理员账号数量
DB_FOR_SQL=$(printf '%s' "$DATABASE" | sed "s/'/''/g")
run_mysql -N -B -e "SELECT (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '${DB_FOR_SQL}'), (SELECT COUNT(*) FROM \`${DB_ESC}\`.sys_user);"

echo "[init-db] 初始化完成，默认管理员账号：admin / 320332369（首次登录后请尽快修改密码）"
