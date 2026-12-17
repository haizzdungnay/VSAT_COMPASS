#!/usr/bin/env bash
# ============================================================================
# V-SAT Compass: Production Health Monitor & Safe Auto-Recovery
# ============================================================================
set -euo pipefail
umask 077

load_env_file() {
  local file="$1"
  [[ -f "$file" ]] || return 0
  local line key val
  while IFS= read -r line || [[ -n "$line" ]]; do
    line="${line%$'\r'}"
    line="${line#"${line%%[![:space:]]*}"}"
    [[ -z "$line" || "$line" == \#* ]] && continue
    if [[ "$line" == export[[:space:]]* ]]; then
      line="${line#export}"
      line="${line#"${line%%[![:space:]]*}"}"
    fi
    [[ "$line" != *=* ]] && continue
    key="${line%%=*}"
    val="${line#*=}"
    key="${key%"${key##*[![:space:]]}"}"
    [[ "$key" =~ ^[A-Za-z_][A-Za-z0-9_]*$ ]] || continue
    if [[ "$val" == \'*\' && ${#val} -ge 2 ]]; then
      val="${val:1:${#val}-2}"
    elif [[ "$val" == \"*\" && ${#val} -ge 2 ]]; then
      val="${val:1:${#val}-2}"
    fi
    if [[ -z "${!key+x}" ]]; then
      printf -v "$key" '%s' "$val"
      export "${key?}"
    fi
  done < "$file"
}

ENV_FILE="${ENV_FILE:-.env}"
load_env_file "$ENV_FILE"

API_HEALTH_URL="${API_HEALTH_URL:-http://127.0.0.1:8080/api/v1/actuator/health}"
WEB_HEALTH_URL="${WEB_HEALTH_URL:-http://127.0.0.1:${WEB_PORT:-8088}/healthz}"
STATE_DIR="${STATE_DIR:-/var/tmp/vsat-monitor}"
PG_CONTAINER="${PG_CONTAINER:-vsat-postgres}"
REDIS_CONTAINER="${REDIS_CONTAINER:-vsat-redis}"
API_CONTAINER="${API_CONTAINER:-vsat-api}"
WEB_CONTAINER="${WEB_CONTAINER:-vsat-web}"

DISK_THRESHOLD_PCT="${DISK_THRESHOLD_PCT:-85}"
DISK_ALERT_COOLDOWN_SECONDS="${DISK_ALERT_COOLDOWN_SECONDS:-3600}"
CONSECUTIVE_FAIL_THRESHOLD="${CONSECUTIVE_FAIL_THRESHOLD:-2}"
MIN_CONTAINER_UPTIME_SECONDS="${MIN_CONTAINER_UPTIME_SECONDS:-90}"
RESTART_COOLDOWN_SECONDS="${RESTART_COOLDOWN_SECONDS:-900}"

TG_TOKEN="${TELEGRAM_BOT_TOKEN:-}"
TG_CHAT="${TELEGRAM_CHAT_ID:-}"

mkdir -p -m 700 "$STATE_DIR"
chmod 700 "$STATE_DIR"

# Prevent overlapping cron executions
if command -v flock >/dev/null 2>&1; then
  exec 9>"${STATE_DIR}/monitor.lock"
  if ! flock -n 9; then
    echo "[OPS] Health monitor already running; skipping overlapping run."
    exit 0
  fi
fi

STATE_FILE="${STATE_DIR}/api_health.state"
FAIL_COUNT_FILE="${STATE_DIR}/api_fail_count"
LAST_RESTART_FILE="${STATE_DIR}/last_restart_epoch"
LAST_DISK_ALERT_FILE="${STATE_DIR}/last_disk_alert_epoch"
DEP_STATE_FILE="${STATE_DIR}/dep_containers.state"

RESP_TMP=$(mktemp "${STATE_DIR}/health_resp.XXXXXX")
trap 'rm -f "$RESP_TMP"' EXIT

NOW_EPOCH=$(date +%s)

send_telegram() {
  local msg="$1"
  if [[ -n "$TG_TOKEN" && -n "$TG_CHAT" && "$TG_TOKEN" != "123456789:ABCDefGhIJKlmNoPQRsTUVwxyZ" ]]; then
    curl -sS --max-time 10 -X POST "https://api.telegram.org/bot${TG_TOKEN}/sendMessage" \
      --data-urlencode "chat_id=${TG_CHAT}" \
      --data-urlencode "parse_mode=Markdown" \
      --data-urlencode "text=${msg}" >/dev/null 2>&1 || true
  fi
}

read_int_file() {
  local file="$1"
  local fallback="${2:-0}"
  if [[ -f "$file" ]]; then
    local val
    val=$(tr -dc '0-9' < "$file" || true)
    if [[ -n "$val" ]]; then
      echo "$val"
      return 0
    fi
  fi
  echo "$fallback"
}

get_container_uptime_seconds() {
  local container="$1"
  if ! command -v docker >/dev/null 2>&1; then
    echo "0"
    return 0
  fi
  local started_at
  started_at=$(docker inspect --format '{{.State.StartedAt}}' "$container" 2>/dev/null || echo "")
  if [[ -z "$started_at" || "$started_at" == "0001-01-01T00:00:00Z" ]]; then
    echo "0"
    return 0
  fi
  local started_epoch
  started_epoch=$(date -d "$started_at" +%s 2>/dev/null || echo "0")
  if [[ "$started_epoch" -le 0 ]]; then
    echo "0"
    return 0
  fi
  local diff=$((NOW_EPOCH - started_epoch))
  if [[ "$diff" -lt 0 ]]; then
    diff=0
  fi
  echo "$diff"
}

check_container_status() {
  local container="$1"
  if ! command -v docker >/dev/null 2>&1; then
    echo "UNKNOWN"
    return 0
  fi
  local state
  state=$(docker inspect --format '{{.State.Status}}:{{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}}' "$container" 2>/dev/null || echo "missing:none")
  echo "$state"
}

# 1. Probe API Actuator Health (avoid curl 000000 concatenation on connection error)
HTTP_CODE=""
HTTP_CODE=$(curl -s -o "$RESP_TMP" -w "%{http_code}" --max-time 6 "$API_HEALTH_URL" 2>/dev/null) || true
HTTP_CODE="${HTTP_CODE:-000}"
HEALTH_STATUS="DOWN"

if [[ "$HTTP_CODE" == "200" ]]; then
  if grep -q '"status":"UP"' "$RESP_TMP" 2>/dev/null; then
    HEALTH_STATUS="UP"
  fi
fi

# 2. Probe System Resources (POSIX -P prevents wrapped device lines in df)
CPU_LOAD=$(uptime 2>/dev/null | awk -F'load average:' '{ print $2 }' | sed 's/^[ \t]*//' || echo "N/A")
FREE_RAM=$(free -h 2>/dev/null | awk '/^Mem:/ {print $4 "/" $2}' || echo "N/A")
DISK_USAGE_PCT=$(df -Ph / 2>/dev/null | awk 'NR==2 {print $5}' | tr -d '%' || echo "0")
DISK_FREE=$(df -Ph / 2>/dev/null | awk 'NR==2 {print $4}' || echo "N/A")

# 3. Check Disk Space Threshold with Alert Cooldown
if [[ "$DISK_USAGE_PCT" =~ ^[0-9]+$ ]] && [[ "$DISK_USAGE_PCT" -ge "$DISK_THRESHOLD_PCT" ]]; then
  LAST_DISK_ALERT=$(read_int_file "$LAST_DISK_ALERT_FILE" 0)
  if (( NOW_EPOCH - LAST_DISK_ALERT >= DISK_ALERT_COOLDOWN_SECONDS )); then
    send_telegram "⚠️ *[V-SAT CẢNH BÁO: ĐĨA GẦN ĐẦY]*
- Phân vùng: \`/\`
- Đã dùng: \`${DISK_USAGE_PCT}%\` (Ngưỡng: ${DISK_THRESHOLD_PCT}%)
- Dung lượng trống: \`${DISK_FREE}\`
- Vui lòng kiểm tra logs hoặc xoay vòng backup!"
    echo "$NOW_EPOCH" > "$LAST_DISK_ALERT_FILE"
  fi
fi

# 4. Check Supporting Containers (Postgres, Redis, Web)
UNHEALTHY_DEPS=""
if command -v docker >/dev/null 2>&1; then
  for svc in "$PG_CONTAINER" "$REDIS_CONTAINER" "$WEB_CONTAINER"; do
    st=$(check_container_status "$svc")
    if [[ "$st" != "running:healthy" && "$st" != "running:none" ]]; then
      UNHEALTHY_DEPS="${UNHEALTHY_DEPS:+${UNHEALTHY_DEPS}, }${svc}=${st}"
    fi
  done
fi

WEB_HTTP_CODE=""
WEB_HTTP_CODE=$(curl -s -o /dev/null -w "%{http_code}" --max-time 5 "$WEB_HEALTH_URL" 2>/dev/null) || true
WEB_HTTP_CODE="${WEB_HTTP_CODE:-000}"
if [[ "$WEB_HTTP_CODE" != "200" ]]; then
  UNHEALTHY_DEPS="${UNHEALTHY_DEPS:+${UNHEALTHY_DEPS}, }web_http=${WEB_HTTP_CODE}"
fi

PREV_DEP_STATE=$(cat "$DEP_STATE_FILE" 2>/dev/null || echo "OK")
if [[ -n "$UNHEALTHY_DEPS" ]]; then
  if [[ "$PREV_DEP_STATE" != "$UNHEALTHY_DEPS" ]]; then
    send_telegram "🟠 *[V-SAT SERVICE DEGRADED]*
- Container gặp sự cố: \`${UNHEALTHY_DEPS}\`
- Load: \`${CPU_LOAD}\` | RAM trống: \`${FREE_RAM}\`"
    echo "$UNHEALTHY_DEPS" > "$DEP_STATE_FILE"
  fi
else
  if [[ "$PREV_DEP_STATE" != "OK" ]]; then
    send_telegram "🟢 *[V-SAT SERVICES RECOVERED]* Postgres, Redis và Web container đã hoạt động bình thường trở lại."
    echo "OK" > "$DEP_STATE_FILE"
  fi
fi

# 5. Handle API State Transitions & Safe Loop-Protected Auto-Recovery
PREV_STATE=$(cat "$STATE_FILE" 2>/dev/null || echo "UP")

if [[ "$HEALTH_STATUS" == "UP" ]]; then
  echo "0" > "$FAIL_COUNT_FILE"
  if [[ "$PREV_STATE" == "DOWN" ]]; then
    send_telegram "🟢 *[V-SAT RECOVERED]* Hệ thống API đã phục hồi và hoạt động bình thường!
- Mã HTTP: \`200 OK\`
- Load: \`${CPU_LOAD}\`
- RAM trống: \`${FREE_RAM}\`
- Đĩa trống: \`${DISK_FREE}\`"
    echo "UP" > "$STATE_FILE"
  fi
else
  FAIL_COUNT=$(( $(read_int_file "$FAIL_COUNT_FILE" 0) + 1 ))
  echo "$FAIL_COUNT" > "$FAIL_COUNT_FILE"

  DOCKER_STATUS="N/A"
  if command -v docker >/dev/null 2>&1; then
    DOCKER_STATUS=$(docker ps -a --filter "name=vsat-" --format "{{.Names}}: {{.Status}}" 2>/dev/null | paste -sd ", " - || echo "Docker query failed")
  fi

  ACTION_NOTE="Đang theo dõi (lỗi liên tiếp ${FAIL_COUNT}/${CONSECUTIVE_FAIL_THRESHOLD})."
  SHOULD_RESTART=0

  if command -v docker >/dev/null 2>&1 && [[ "$FAIL_COUNT" -ge "$CONSECUTIVE_FAIL_THRESHOLD" ]]; then
    API_UPTIME=$(get_container_uptime_seconds "$API_CONTAINER")
    LAST_RESTART=$(read_int_file "$LAST_RESTART_FILE" 0)
    SINCE_LAST_RESTART=$((NOW_EPOCH - LAST_RESTART))

    if [[ "$API_UPTIME" -lt "$MIN_CONTAINER_UPTIME_SECONDS" ]]; then
      ACTION_NOTE="Bỏ qua restart vì container mới khởi động (${API_UPTIME}s < ${MIN_CONTAINER_UPTIME_SECONDS}s)."
    elif [[ "$SINCE_LAST_RESTART" -lt "$RESTART_COOLDOWN_SECONDS" ]]; then
      ACTION_NOTE="Đang trong thời gian cooldown restart (${SINCE_LAST_RESTART}s / ${RESTART_COOLDOWN_SECONDS}s)."
    else
      SHOULD_RESTART=1
      ACTION_NOTE="Đang khởi động lại an toàn container \`${API_CONTAINER}\`..."
    fi
  fi

  if [[ "$PREV_STATE" == "UP" || "$SHOULD_RESTART" -eq 1 ]]; then
    send_telegram "🔴 *[V-SAT ALERT: API DOWN]*
- Endpoint: \`${API_HEALTH_URL}\`
- Phản hồi: \`HTTP ${HTTP_CODE}\` (lỗi liên tiếp: \`${FAIL_COUNT}\`)
- CPU Load: \`${CPU_LOAD}\`
- RAM trống: \`${FREE_RAM}\`
- Ổ đĩa trống: \`${DISK_FREE}\`
- Trạng thái Docker: \`${DOCKER_STATUS}\`
- *Hành động*: ${ACTION_NOTE}"
    echo "DOWN" > "$STATE_FILE"
  fi

  if [[ "$SHOULD_RESTART" -eq 1 ]]; then
    echo "[OPS WARN] API DOWN (${FAIL_COUNT} consecutive failures, uptime >= ${MIN_CONTAINER_UPTIME_SECONDS}s). Restarting '${API_CONTAINER}'..."
    echo "$NOW_EPOCH" > "$LAST_RESTART_FILE"
    docker restart "$API_CONTAINER" >/dev/null 2>&1 || true
  fi
fi

exit 0
