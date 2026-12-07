#!/usr/bin/env bash
# Opens a backup made by ops/backup.sh.
#
#   ops/restore.sh check   ARCHIVE   restores the database into a temporary database and
#                                    prints row counts, then drops it (touches nothing live)
#   ops/restore.sh extract ARCHIVE DIR   decrypts into DIR: db.dump, photos.tar, created-at
#
# To restore for real, stop the backend, then (with the values from .env):
#   docker exec -i fitness-app-postgres-1 pg_restore -U "$DB_USER" -d "$DB_NAME" --clean --if-exists --no-owner < DIR/db.dump
#   tar -C "$(dirname "$PHOTOS_DIR")" -xf DIR/photos.tar
set -euo pipefail
umask 077

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
set -a
# shellcheck disable=SC1091
. "$PROJECT_DIR/.env"
set +a
PASSPHRASE_FILE="${BACKUP_PASSPHRASE_FILE:-$HOME/.config/fitness-backup/passphrase}"
CONTAINER="${DB_CONTAINER:-fitness-app-postgres-1}"

usage() { sed -n '2,12p' "$0"; exit 2; }
[ $# -ge 2 ] || usage
command="$1"; archive="$2"
[ -f "$archive" ] || { echo "no such archive: $archive"; exit 1; }

decrypt_to() {
    mkdir -p "$1"
    gpg --batch --quiet --pinentry-mode loopback --passphrase-file "$PASSPHRASE_FILE" --decrypt "$archive" | tar -C "$1" -xf -
}

case "$command" in
    extract)
        [ $# -eq 3 ] || usage
        decrypt_to "$3"
        echo "extracted to $3 (backup from $(cat "$3/created-at"))"
        ;;
    check)
        work="$(mktemp -d)"
        scratch="restore_check_$$"
        cleanup() {
            docker exec -e PGPASSWORD="$DB_PASSWORD" "$CONTAINER" dropdb -U "$DB_USER" --if-exists "$scratch" || true
            rm -rf "$work"
        }
        trap cleanup EXIT
        decrypt_to "$work"
        echo "backup from $(cat "$work/created-at")"
        docker exec -e PGPASSWORD="$DB_PASSWORD" "$CONTAINER" createdb -U "$DB_USER" "$scratch"
        docker exec -i -e PGPASSWORD="$DB_PASSWORD" "$CONTAINER" \
            pg_restore -U "$DB_USER" -d "$scratch" --no-owner --exit-on-error < "$work/db.dump"
        docker exec -e PGPASSWORD="$DB_PASSWORD" "$CONTAINER" psql -U "$DB_USER" -d "$scratch" -tA -F ' ' -c "
            SELECT 'migration', max(version::int) FROM flyway_schema_history WHERE success
            UNION ALL SELECT 'users', count(*) FROM users
            UNION ALL SELECT 'workout_sessions', count(*) FROM workout_sessions
            UNION ALL SELECT 'food_log_entries', count(*) FROM food_log_entries
            UNION ALL SELECT 'progress_photos', count(*) FROM progress_photos"
        echo "photo files: $(tar -tf "$work/photos.tar" | grep -c '\.jpg$' || true)"
        ;;
    *) usage ;;
esac
