#!/usr/bin/env bash
# 线上启停脚本：和 app.jar、application-local.yml、application-secret.yml 放在同一个目录
# 用法：./app.sh {start|stop|restart|status|logs}
set -u

APP_DIR="$(cd "$(dirname "$0")" && pwd)"
JAR_FILE="$APP_DIR/app.jar"
PID_FILE="$APP_DIR/app.pid"
LOG_FILE="$APP_DIR/app.log"
JAVA_BIN="${JAVA_BIN:-java}"
JAVA_OPTS="${JAVA_OPTS:--Xms256m -Xmx512m}"

is_running() {
  [ -f "$PID_FILE" ] || return 1
  local pid
  pid="$(cat "$PID_FILE" 2>/dev/null)"
  [ -n "$pid" ] && kill -0 "$pid" 2>/dev/null
}

start() {
  if is_running; then
    echo "app 已在运行，PID $(cat "$PID_FILE")"
    return 0
  fi
  if [ ! -f "$JAR_FILE" ]; then
    echo "找不到 $JAR_FILE，请先把 app.jar 上传到 $APP_DIR"
    return 1
  fi
  cd "$APP_DIR" || return 1
  # shellcheck disable=SC2086
  nohup "$JAVA_BIN" $JAVA_OPTS -jar "$JAR_FILE" >> "$LOG_FILE" 2>&1 &
  echo $! > "$PID_FILE"
  sleep 3
  if is_running; then
    echo "app 启动成功，PID $(cat "$PID_FILE")，日志：$LOG_FILE"
  else
    echo "app 启动失败，最近日志："
    tail -n 30 "$LOG_FILE"
    rm -f "$PID_FILE"
    return 1
  fi
}

stop() {
  if ! is_running; then
    echo "app 未运行"
    rm -f "$PID_FILE"
    return 0
  fi
  local pid
  pid="$(cat "$PID_FILE")"
  kill "$pid"
  for _ in $(seq 1 15); do
    kill -0 "$pid" 2>/dev/null || break
    sleep 1
  done
  if kill -0 "$pid" 2>/dev/null; then
    echo "优雅停止超时，强制结束"
    kill -9 "$pid"
  fi
  rm -f "$PID_FILE"
  echo "app 已停止"
}

status() {
  if is_running; then
    echo "app 运行中，PID $(cat "$PID_FILE")"
  else
    echo "app 未运行"
    return 1
  fi
}

logs() {
  [ -f "$LOG_FILE" ] || { echo "还没有日志文件 $LOG_FILE"; return 1; }
  tail -n 100 -f "$LOG_FILE"
}

case "${1:-}" in
  start)   start ;;
  stop)    stop ;;
  restart) stop; start ;;
  status)  status ;;
  logs)    logs ;;
  *)       echo "用法：$0 {start|stop|restart|status|logs}"; exit 1 ;;
esac