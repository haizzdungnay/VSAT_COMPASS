#!/usr/bin/env bash
# ============================================================================
# V-SAT Compass: Automated Database & Media Backup & Retention Script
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

BACKUP_DIR="${BACKUP_DIR:-/opt/vsat-compass/backups}"
CONTAINER_NAME="${PG_CONTAINER:-vsat-postgres}"
API_CONTAINER="${API_CONTAINER:-vsat-api}"
MEDIA_LOCAL_DIR="${MEDIA_LOCAL_DIR:-/var/lib/vsat-media}"
MEDIA_HOST_DIR="${MEDIA_HOST_DIR:-}"
DB_NAME="${POSTGRES_DB:-vsat_compass}"
DB_USER="${POSTGRES_USER:-vsat_prod_user}"
RETENTION_DAYS="${BACKUP_RETENTION_DAYS:-14}"
TIMESTAMP=$(date +"%Y%m%d_%H%M%S")

BACKUP_FILENAME="vsat_compass_${TIMESTAMP}.sql.gz"
BACKUP_FILEPATH="${BACKUP_DIR}/${BACKUP_FILENAME}"
BACKUP_TMPPATH="${BACKUP_FILEPATH}.tmp"

MEDIA_FILENAME="vsat_media_${TIMESTAMP}.tar.gz"
MEDIA_FILEPATH="${BACKUP_DIR}/${MEDIA_FILENAME}"
MEDIA_TMPPATH="${MEDIA_FILEPATH}.tmp"

TG_TOKEN="${TELEGRAM_BOT_TOKEN:-}"
TG_CHAT="${TELEGRAM_CHAT_ID:-}"
RCLONE_REMOTE_NAME="${RCLONE_REMOTE:-gdrive}"
ENCRYPTION_RECIPIENT="${BACKUP_ENCRYPTION_RECIPIENT:-}"

send_telegram() {
  local msg="$1"
  if [[ -n "$TG_TOKEN" && -n "$TG_CHAT" && "$TG_TOKEN" != "123456789:ABCDefGhIJKlmNoPQRsTUVwxyZ" ]]; then
    curl -sS --max-time 10 -X POST "https://api.telegram.org/bot${TG_TOKEN}/sendMessage" \
      --data-urlencode "chat_id=${TG_CHAT}" \
      --data-urlencode "parse_mode=Markdown" \
      --data-urlencode "text=${msg}" >/dev/null 2>&1 || true
  fi
}

# shellcheck disable=SC2329
cleanup_tmp() {
  rm -f "$BACKUP_TMPPATH" "$MEDIA_TMPPATH" "${BACKUP_FILEPATH}.age.tmp" "${BACKUP_FILEPATH}.gpg.tmp" \
    "${MEDIA_FILEPATH}.age.tmp" "${MEDIA_FILEPATH}.gpg.tmp" 2>/dev/null || true
}

# shellcheck disable=SC2329
handle_error() {
  local line_no=$1
  cleanup_tmp
  echo "[OPS ERROR] Backup failed at line ${line_no}!" >&2
  send_telegram "🚨 *[V-SAT BACKUP FAILED]* Lỗi sao lưu tại dòng ${line_no} lúc $(date '+%Y-%m-%d %H:%M:%S')!"
  exit 1
}

trap 'handle_error $LINENO' ERR
trap 'cleanup_tmp' EXIT

encrypt_artifact() {
  local src_file="$1"
  if [[ -z "$ENCRYPTION_RECIPIENT" ]]; then
    echo "$src_file"
    return 0
  fi

  if [[ "$ENCRYPTION_RECIPIENT" == age1* ]]; then
    if ! command -v age >/dev/null 2>&1; then
      echo "[OPS ERROR] BACKUP_ENCRYPTION_RECIPIENT requires 'age' CLI, which is not installed." >&2
      return 1
    fi
    local enc_file="${src_file}.age"
    age -r "$ENCRYPTION_RECIPIENT" -o "${enc_file}.tmp" "$src_file"
    mv "${enc_file}.tmp" "$enc_file"
    echo "$enc_file"
    return 0
  fi

  if command -v gpg >/dev/null 2>&1; then
    local enc_file="${src_file}.gpg"
    gpg --batch --yes --trust-model always --encrypt -r "$ENCRYPTION_RECIPIENT" \
      -o "${enc_file}.tmp" "$src_file"
    mv "${enc_file}.tmp" "$enc_file"
    echo "$enc_file"
    return 0
  fi

  echo "[OPS ERROR] BACKUP_ENCRYPTION_RECIPIENT is set, but neither matching 'age' nor 'gpg' CLI is installed." >&2
  return 1
}

archive_media_artifact() {
  if [[ -n "$MEDIA_HOST_DIR" && -d "$MEDIA_HOST_DIR" ]]; then
    echo "[OPS] 2/4 Archiving host media directory '${MEDIA_HOST_DIR}'..."
    tar -czf "$MEDIA_TMPPATH" -C "$MEDIA_HOST_DIR" . || return 1
  elif command -v docker >/dev/null 2>&1 \
    && docker inspect "$API_CONTAINER" >/dev/null 2>&1 \
    && docker exec "$API_CONTAINER" test -d "$MEDIA_LOCAL_DIR" 2>/dev/null; then
    echo "[OPS] 2/4 Archiving media directory '${MEDIA_LOCAL_DIR}' from '${API_CONTAINER}'..."
    docker exec "$API_CONTAINER" tar -czf - -C "$MEDIA_LOCAL_DIR" . > "$MEDIA_TMPPATH" || return 1
  else
    echo "[OPS] 2/4 No local media directory or running API container detected; skipping media archive."
    MEDIA_STATUS="Skipped (no media directory)"
    return 0
  fi

  if [[ -s "$MEDIA_TMPPATH" ]]; then
    gzip -t "$MEDIA_TMPPATH" || return 1
    mv "$MEDIA_TMPPATH" "$MEDIA_FILEPATH" || return 1
    local media_size
    media_size=$(du -h "$MEDIA_FILEPATH" | cut -f1)
    MEDIA_STATUS="${MEDIA_FILENAME} (${media_size})"
    MEDIA_UPLOAD_PATH="$MEDIA_FILEPATH"
    echo "[OPS] Media backup verified & saved: ${MEDIA_STATUS}."
  else
    rm -f "$MEDIA_TMPPATH"
    MEDIA_STATUS="Empty directory skipped"
  fi
}

mkdir -p "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"

echo "============================================================"
echo "[OPS] Starting PostgreSQL & Media Backup"
echo "  Target DB File : ${BACKUP_FILEPATH}"
echo "  Retention Days : ${RETENTION_DAYS}"
echo "============================================================"

# 1. Execute pg_dump to temporary file, verify gzip integrity, then atomically rename
echo "[OPS] 1/4 Dumping database '${DB_NAME}' from '${CONTAINER_NAME}'..."
docker exec "$CONTAINER_NAME" pg_dump \
  -U "$DB_USER" \
  -d "$DB_NAME" \
  --clean \
  --if-exists \
  --no-owner \
  | gzip -9 > "$BACKUP_TMPPATH"

if [[ ! -s "$BACKUP_TMPPATH" ]]; then
  echo "[OPS ERROR] Backup temp file is empty: ${BACKUP_TMPPATH}" >&2
  exit 1
fi
gzip -t "$BACKUP_TMPPATH"
mv "$BACKUP_TMPPATH" "$BACKUP_FILEPATH"

FILE_SIZE=$(du -h "$BACKUP_FILEPATH" | cut -f1)
echo "[OPS] DB backup verified & saved: ${BACKUP_FILENAME} (${FILE_SIZE})."

# 2. Archive media alongside DB dump (non-fatal so DB backup & cloud sync always proceed)
MEDIA_STATUS="Skipped (no media directory)"
MEDIA_UPLOAD_PATH=""
if ! archive_media_artifact; then
  rm -f "$MEDIA_TMPPATH" 2>/dev/null || true
  MEDIA_UPLOAD_PATH=""
  MEDIA_STATUS="Warning (media archive failed, DB backup preserved)"
  echo "[OPS WARN] Media archive failed; continuing with DB retention and cloud sync." >&2
fi

# 3. Rotate local backup retention (delete older than RETENTION_DAYS)
echo "[OPS] 3/4 Pruning local backups older than ${RETENTION_DAYS} days..."
find "$BACKUP_DIR" -maxdepth 1 -type f \( -name "vsat_compass_*.sql.gz" -o -name "vsat_compass_*.sql.gz.age" -o -name "vsat_compass_*.sql.gz.gpg" -o -name "vsat_media_*.tar.gz" -o -name "vsat_media_*.tar.gz.age" -o -name "vsat_media_*.tar.gz.gpg" \) -mtime +"${RETENTION_DAYS}" -delete || true

# 4. Optional encryption + Cloud Sync via Rclone (Google Drive / S3)
RCLONE_STATUS="Local only"
if command -v rclone >/dev/null 2>&1; then
  if rclone listremotes 2>/dev/null | grep -q "^${RCLONE_REMOTE_NAME}:"; then
    DB_UPLOAD_FILE=$(encrypt_artifact "$BACKUP_FILEPATH")
    echo "[OPS] 4/4 Syncing to Cloud via Rclone (${RCLONE_REMOTE_NAME}:vsat-backups/)..."
    rclone copy "$DB_UPLOAD_FILE" "${RCLONE_REMOTE_NAME}:vsat-backups/"
    if [[ -n "$MEDIA_UPLOAD_PATH" && -f "$MEDIA_UPLOAD_PATH" ]]; then
      if MEDIA_UPLOAD_FILE=$(encrypt_artifact "$MEDIA_UPLOAD_PATH"); then
        rclone copy "$MEDIA_UPLOAD_FILE" "${RCLONE_REMOTE_NAME}:vsat-backups/" || \
          echo "[OPS WARN] Media cloud sync failed; DB backup is safely synced." >&2
      else
        echo "[OPS WARN] Media encryption failed; DB backup is safely synced." >&2
      fi
    fi
    rclone delete "${RCLONE_REMOTE_NAME}:vsat-backups/" \
      --include "vsat_compass_*.sql.gz*" \
      --include "vsat_media_*.tar.gz*" \
      --min-age "${RETENTION_DAYS}d" || true
    if [[ -n "$ENCRYPTION_RECIPIENT" ]]; then
      RCLONE_STATUS="Encrypted & synced to ${RCLONE_REMOTE_NAME}"
    else
      RCLONE_STATUS="Synced to ${RCLONE_REMOTE_NAME}"
    fi
    echo "[OPS] Cloud sync complete."
  else
    echo "[OPS] Rclone remote '${RCLONE_REMOTE_NAME}' not configured. Skipping remote sync."
  fi
else
  echo "[OPS] Rclone CLI not installed. Skipping cloud sync."
fi

# 5. Notify success via Telegram
SUCCESS_MSG="✅ *[V-SAT BACKUP OK]*
- DB: \`${BACKUP_FILENAME}\` (${FILE_SIZE})
- Media: \`${MEDIA_STATUS}\`
- Trạng thái: \`${RCLONE_STATUS}\`
- Thời gian: \`$(date '+%Y-%m-%d %H:%M:%S')\`"

send_telegram "$SUCCESS_MSG"
echo "[OPS SUCCESS] Backup workflow finished cleanly."
exit 0
