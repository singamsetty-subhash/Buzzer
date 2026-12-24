#!/usr/bin/env bash
# Daily automated MySQL / AWS RDS backup script for BuzzerX
set -euo pipefail

TIMESTAMP=$(date -u +"%Y%m%d_%H%M%S")
BACKUP_DIR="${BACKUP_DIR:-/var/backups/buzzerx}"
mkdir -p "${BACKUP_DIR}"

: "${DB_HOST:?Set DB_HOST}"
: "${DB_NAME:=buzzerx}"
: "${DB_USER:?Set DB_USER}"
: "${DB_PASSWORD:?Set DB_PASSWORD}"

OUT_FILE="${BACKUP_DIR}/buzzerx_${TIMESTAMP}.sql.gz"

mysqldump -h "${DB_HOST}" -u "${DB_USER}" -p"${DB_PASSWORD}" \
  --single-transaction --routines --triggers --quick "${DB_NAME}" | gzip > "${OUT_FILE}"

echo "Backup written to ${OUT_FILE}"

# Optional S3 archival
if [ -n "${S3_BACKUP_BUCKET:-}" ]; then
  aws s3 cp "${OUT_FILE}" "s3://${S3_BACKUP_BUCKET}/buzzerx/${TIMESTAMP}.sql.gz" --sse AES256
fi

# Retain last 14 days locally
find "${BACKUP_DIR}" -name "buzzerx_*.sql.gz" -mtime +14 -delete
