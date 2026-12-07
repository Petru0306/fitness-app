# Operations

## Backup (database + progress photos)

`ops/backup.sh` runs daily at 03:30 UTC from the `vm` user's crontab:

```
30 3 * * * /home/vm/fitness-app/ops/backup.sh >> /home/vm/fitness-app-backups/backup.log 2>&1
```

- One archive per run in `~/fitness-app-backups/` (dir `700`, files `600`): `pg_dump` (custom format) + the
  photos directory, encrypted with gpg (AES-256). Each dump is checked with `pg_restore --list` and
  each archive is decrypted once before it counts.
- Kept: all archives of the last 14 days + the newest of each of the last 6 months.
- Passphrase: `~/.config/fitness-backup/passphrase` (`600`, not in the repo). **Keep a copy outside
  this server** (password manager): without it no archive can be opened.
- The archives are on the same VM as the data: they protect against deletion, a bad migration or
  corruption, not against losing the VM. To also copy them elsewhere later, sync
  `~/fitness-app-backups/` to another machine; they're already encrypted.

## Restore

```
ops/restore.sh check   ~/fitness-app-backups/fitness-<stamp>.tar.gpg       # test restore into a temporary DB, row counts
ops/restore.sh extract ~/fitness-app-backups/fitness-<stamp>.tar.gpg DIR   # db.dump + photos.tar
```

Real restore (backend stopped, values from `.env`):

```
docker exec -i fitness-app-postgres-1 pg_restore -U "$DB_USER" -d "$DB_NAME" --clean --if-exists --no-owner < DIR/db.dump
tar -C "$(dirname "${PHOTOS_DIR:-$HOME/fitness-app-data/photos}")" -xf DIR/photos.tar
```
