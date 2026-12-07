#!/usr/bin/env bash
# Daily backup of the database and the progress photos, as one gpg-encrypted (AES-256) archive.
#
#   ops/backup.sh            run from cron (see ops/README.md), or by hand
#
# Reads DB_* and PHOTOS_DIR from the project's .env. The passphrase lives outside the repo in
# $BACKUP_PASSPHRASE_FILE (default ~/.config/fitness-backup/passphrase); keep a copy of it
# somewhere else too: without it no backup can be read.
# Archives go to $BACKUP_DIR (default ~/fitness-app-backups). Kept: every archive of the last
# 14 days, plus the newest archive of each of the last 6 months.
set -euo pipefail
umask 077

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
set -a
# shellcheck disable=SC1091
. "$PROJECT_DIR/.env"
set +a

BACKUP_DIR="${BACKUP_DIR:-$HOME/fitness-app-backups}"
PASSPHRASE_FILE="${BACKUP_PASSPHRASE_FILE:-$HOME/.config/fitness-backup/passphrase}"
PHOTOS="${PHOTOS_DIR:-$HOME/fitness-app-data/photos}"
CONTAINER="${DB_CONTAINER:-fitness-app-postgres-1}"
KEEP_DAYS=14
KEEP_MONTHS=6

log() { echo "$(date -u +%Y-%m-%dT%H:%M:%SZ) $*"; }

[ -s "$PASSPHRASE_FILE" ] || { log "missing passphrase file $PASSPHRASE_FILE"; exit 1; }
mkdir -p "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"

# One run at a time.
exec 9>"$BACKUP_DIR/.lock"
flock -n 9 || { log "another backup is running"; exit 1; }

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

stamp="$(date -u +%Y%m%dT%H%M%SZ)"
log "dumping database $DB_NAME"
docker exec -e PGPASSWORD="$DB_PASSWORD" "$CONTAINER" \
    pg_dump -U "$DB_USER" -d "$DB_NAME" --format=custom --no-owner > "$work/db.dump"
# A dump that pg_restore can't read is worse than none: fail loudly instead.
docker exec -i "$CONTAINER" pg_restore --list < "$work/db.dump" > /dev/null

mkdir -p "$work/content"
mv "$work/db.dump" "$work/content/db.dump"
if [ -d "$PHOTOS" ]; then
    tar -C "$(dirname "$PHOTOS")" -cf "$work/content/photos.tar" "$(basename "$PHOTOS")"
else
    tar -cf "$work/content/photos.tar" --files-from /dev/null
fi
echo "$stamp" > "$work/content/created-at"

archive="$BACKUP_DIR/fitness-$stamp.tar.gpg"
tar -C "$work/content" -cf - . \
    | gpg --batch --yes --quiet --pinentry-mode loopback --passphrase-file "$PASSPHRASE_FILE" \
          --symmetric --cipher-algo AES256 --compress-algo zlib --output "$archive.partial"
# Check it decrypts before calling it a backup.
gpg --batch --quiet --pinentry-mode loopback --passphrase-file "$PASSPHRASE_FILE" --decrypt "$archive.partial" \
    | tar -tf - > /dev/null
mv "$archive.partial" "$archive"
log "wrote $archive ($(du -h "$archive" | cut -f1))"

# Retention.
now=$(date -u +%s)
declare -A month_kept=()
for f in $(ls -1 "$BACKUP_DIR"/fitness-*.tar.gpg 2>/dev/null | sort -r); do
    name="$(basename "$f")"
    ts="${name#fitness-}"; ts="${ts%.tar.gpg}"
    day="${ts:0:8}"
    month="${ts:0:6}"
    age_days=$(( (now - $(date -u -d "${day:0:4}-${day:4:2}-${day:6:2}" +%s)) / 86400 ))
    if [ "$age_days" -lt "$KEEP_DAYS" ]; then
        month_kept[$month]=1
        continue
    fi
    if [ -z "${month_kept[$month]:-}" ] && [ "$age_days" -lt $(( KEEP_MONTHS * 31 )) ]; then
        month_kept[$month]=1
        continue
    fi
    rm -f "$f"
    log "removed $name"
done
