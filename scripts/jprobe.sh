#!/usr/bin/env bash
# JProbe 本地启停脚本：统一管理 server / agent，SIGTERM 优雅关闭。
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
PID_DIR="${JPROBE_PID_DIR:-$HOME/.jprobe/pids}"
LOG_DIR="${JPROBE_LOG_DIR:-$HOME/.jprobe/logs}"
SERVER_PORT="${JPROBE_SERVER_PORT:-9092}"
GRACEFUL_WAIT="${JPROBE_GRACEFUL_WAIT:-30}"
SERVER_JAR="$ROOT/jprobe-server/target/jprobe-server-1.0.0-SNAPSHOT.jar"
AGENT_JAR="$ROOT/jprobe-agent/target/jprobe-agent-1.0.0-SNAPSHOT.jar"

mkdir -p "$PID_DIR" "$LOG_DIR"

usage() {
  cat <<EOF
用法: $(basename "$0") <command>

  start       后台启动 server + agent（关终端不退出，需 jprobe.sh stop）
  start-fg    前台启动，Ctrl+C 或关闭终端时优雅停止全部服务
  stop        优雅停止 agent/server（SIGTERM，默认等待 ${GRACEFUL_WAIT}s）
  status      查看 JProbe 相关 Java 进程
  restart     stop 后 start

环境变量:
  JPROBE_SERVER_PORT     控制面端口（默认 9092）
  JPROBE_GRACEFUL_WAIT   优雅关闭等待秒数（默认 30）
  JPROBE_PID_DIR         PID 文件目录（默认 ~/.jprobe/pids）
  JPROBE_LOG_DIR         日志目录（默认 ~/.jprobe/logs）

说明:
  - start      后台运行，关闭终端后服务仍在，请用 stop 停止
  - start-fg   前台运行，关闭终端/Ctrl+C 会优雅停止 server 与 agent
  - DemoApp 不会自动启动，仅 test 目录下手动运行
EOF
}

require_jars() {
  if [[ ! -f "$SERVER_JAR" ]]; then
    echo "缺少 $SERVER_JAR，请先执行: mvn package -pl jprobe-server,jprobe-agent,jprobe-probe -am -DskipTests" >&2
    exit 1
  fi
  if [[ ! -f "$AGENT_JAR" ]]; then
    echo "缺少 $AGENT_JAR，请先执行: mvn package -pl jprobe-server,jprobe-agent,jprobe-probe -am -DskipTests" >&2
    exit 1
  fi
}

is_running() {
  local pid_file="$1"
  if [[ ! -f "$pid_file" ]]; then
    return 1
  fi
  local pid
  pid="$(cat "$pid_file")"
  if [[ -z "$pid" ]]; then
    return 1
  fi
  kill -0 "$pid" 2>/dev/null
}

graceful_stop_pid() {
  local name="$1"
  local pid="$2"
  echo "优雅停止 $name pid=$pid (最多等待 ${GRACEFUL_WAIT}s)"
  kill -TERM "$pid" 2>/dev/null || true
  local waited=0
  while kill -0 "$pid" 2>/dev/null && [[ "$waited" -lt "$GRACEFUL_WAIT" ]]; do
    sleep 1
    waited=$((waited + 1))
  done
  if kill -0 "$pid" 2>/dev/null; then
    echo "超时，强制结束 $name pid=$pid"
    kill -KILL "$pid" 2>/dev/null || true
  else
    echo "$name 已退出"
  fi
}

start_server() {
  local pid_file="$PID_DIR/server.pid"
  if is_running "$pid_file"; then
    echo "jprobe-server 已在运行 (pid=$(cat "$pid_file"))"
    return 0
  fi
  nohup java -jar "$SERVER_JAR" >>"$LOG_DIR/server.log" 2>&1 &
  echo $! >"$pid_file"
  echo "已启动 jprobe-server pid=$(cat "$pid_file")  日志: $LOG_DIR/server.log"
}

start_agent() {
  local pid_file="$PID_DIR/agent.pid"
  if is_running "$pid_file"; then
    echo "jprobe-agent 已在运行 (pid=$(cat "$pid_file"))"
    return 0
  fi
  nohup java -jar "$AGENT_JAR" --server "127.0.0.1:$SERVER_PORT" --replace \
    >>"$LOG_DIR/agent.log" 2>&1 &
  echo $! >"$pid_file"
  echo "已启动 jprobe-agent pid=$(cat "$pid_file")  日志: $LOG_DIR/agent.log"
}

stop_pid_file() {
  local name="$1"
  local pid_file="$PID_DIR/${name}.pid"
  if [[ ! -f "$pid_file" ]]; then
    return 0
  fi
  local pid
  pid="$(cat "$pid_file")"
  rm -f "$pid_file"
  if [[ -n "$pid" ]] && kill -0 "$pid" 2>/dev/null; then
    graceful_stop_pid "$name" "$pid"
  fi
}

stop_by_jps() {
  local pattern="$1"
  local pids
  pids="$(jps -l 2>/dev/null | grep "$pattern" | awk '{print $1}' || true)"
  if [[ -z "$pids" ]]; then
    return 0
  fi
  for pid in $pids; do
    graceful_stop_pid "$pattern" "$pid"
  done
}

FG_SERVER_PID=""
FG_AGENT_PID=""
FG_CLEANUP_DONE=false

fg_cleanup() {
  if [[ "$FG_CLEANUP_DONE" == true ]]; then
    return 0
  fi
  FG_CLEANUP_DONE=true
  trap - EXIT INT TERM HUP
  echo ""
  echo "收到退出信号，优雅停止 JProbe..."
  if [[ -n "$FG_AGENT_PID" ]] && kill -0 "$FG_AGENT_PID" 2>/dev/null; then
    graceful_stop_pid "jprobe-agent" "$FG_AGENT_PID"
  fi
  if [[ -n "$FG_SERVER_PID" ]] && kill -0 "$FG_SERVER_PID" 2>/dev/null; then
    graceful_stop_pid "jprobe-server" "$FG_SERVER_PID"
  fi
  rm -f "$PID_DIR/server.pid" "$PID_DIR/agent.pid" \
    "$HOME/.jprobe/jprobe-host-agent.lock" 2>/dev/null || true
}

cmd_start_fg() {
  require_jars
  if is_running "$PID_DIR/server.pid" || is_running "$PID_DIR/agent.pid"; then
    echo "已有 JProbe 在运行，请先执行: $(basename "$0") stop" >&2
    exit 1
  fi

  trap fg_cleanup EXIT INT TERM HUP

  echo "前台启动 jprobe-server（日志: $LOG_DIR/server.log）..."
  java -jar "$SERVER_JAR" >>"$LOG_DIR/server.log" 2>&1 &
  FG_SERVER_PID=$!
  echo "$FG_SERVER_PID" >"$PID_DIR/server.pid"

  sleep 2
  if ! kill -0 "$FG_SERVER_PID" 2>/dev/null; then
    echo "jprobe-server 启动失败，请查看 $LOG_DIR/server.log" >&2
    fg_cleanup
    exit 1
  fi

  echo "前台启动 jprobe-agent（日志: $LOG_DIR/agent.log）..."
  java -jar "$AGENT_JAR" --server "127.0.0.1:$SERVER_PORT" --replace \
    >>"$LOG_DIR/agent.log" 2>&1 &
  FG_AGENT_PID=$!
  echo "$FG_AGENT_PID" >"$PID_DIR/agent.pid"

  sleep 1
  if ! kill -0 "$FG_AGENT_PID" 2>/dev/null; then
    echo "jprobe-agent 启动失败，请查看 $LOG_DIR/agent.log" >&2
    fg_cleanup
    exit 1
  fi

  echo "JProbe 前台运行中: server pid=$FG_SERVER_PID, agent pid=$FG_AGENT_PID"
  echo "按 Ctrl+C 或关闭本终端将优雅停止全部服务"
  wait "$FG_SERVER_PID" "$FG_AGENT_PID" 2>/dev/null || wait "$FG_AGENT_PID" 2>/dev/null || wait "$FG_SERVER_PID" 2>/dev/null || true
  fg_cleanup
}

cmd_start() {
  require_jars
  start_server
  sleep 2
  start_agent
  cmd_status
}

cmd_stop() {
  stop_pid_file agent
  stop_pid_file server
  stop_by_jps "jprobe-agent"
  stop_by_jps "jprobe-server"
  rm -f "$HOME/.jprobe/jprobe-host-agent.lock" 2>/dev/null || true
  echo "JProbe 已停止"
}

cmd_status() {
  echo "=== PID 文件 ==="
  for name in server agent; do
    local f="$PID_DIR/${name}.pid"
    if is_running "$f"; then
      echo "  $name: running pid=$(cat "$f")"
    elif [[ -f "$f" ]]; then
      echo "  $name: stale pid file $(cat "$f")"
    else
      echo "  $name: not started by script"
    fi
  done
  echo ""
  echo "=== jps (JProbe) ==="
  jps -l 2>/dev/null | grep jprobe || echo "  (无)"
}

cmd="${1:-}"
case "$cmd" in
  start) cmd_start ;;
  start-fg) cmd_start_fg ;;
  stop) cmd_stop ;;
  status) cmd_status ;;
  restart) cmd_stop; cmd_start ;;
  -h|--help|help|"") usage ;;
  *) echo "未知命令: $cmd" >&2; usage; exit 1 ;;
esac
