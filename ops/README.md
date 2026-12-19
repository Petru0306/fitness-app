# Operations

## Public address (Tailscale Funnel)

The API is public at **https://fitness.tail622837.ts.net** through Tailscale Funnel, from the
`tailscale` service in `docker-compose.yml` (node `fitness` in the app owner's tailnet). It is a
second, separate Tailscale: the host's own `tailscaled` (node `vps`) belongs to another tailnet and
is not touched. No port is opened on the machine; Funnel traffic comes in over the node's outbound
connection and is proxied to the backend on `127.0.0.1:8081` (`ops/tailscale/serve.json`).

- Status: `docker compose exec tailscale tailscale --socket /tmp/tailscaled-fitness.sock funnel status`
- The login lives in the `tailscale_state` volume. If it's lost, log in again without the service's
  60-second limit:
  ```
  docker compose stop tailscale
  docker compose run --rm --entrypoint sh tailscale -c 'tailscaled --tun=userspace-networking --statedir=/var/lib/tailscale --socket=/tmp/ts.sock --port=0 & sleep 3; tailscale --socket=/tmp/ts.sock login --hostname=fitness --timeout=20m'
  docker compose up -d tailscale
  ```
  (open the printed link in the owner's Tailscale account). Disable key expiry for the `fitness`
  machine in the Tailscale console, or it has to log in again every 180 days.
- The tailnet needs HTTPS certificates and the Funnel attribute (both enabled 2026-12-10).
- Funnel sets `X-Forwarded-For` to the real client (a header sent by the client is not trusted;
  verified), which the login limit uses.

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

## Exercise library photos

The predefined exercises' pictures (free-exercise-db, public domain) are files on disk, not in the
database: `ops/exercise-library/fetch-media.sh` downloads the pinned dataset commit, makes the
thumbnails and swaps them into `EXERCISE_MEDIA_DIR` (default `~/fitness-app-data/exercise-media`,
~110 MB). Run it once on a new server (done here 2026-12-11) and again only if a migration moves the
library to another commit. Reproducible, so not in the backup. Without the files the app still works
and shows placeholders.

## Logo și iconițe (`ops/branding/`)

Logo-ul (coif cu creastă văzut din spate, cu o împletitură legată în vertebre aurii, pe ceață albastră) e un desen original, definit ca trasee într-un spațiu 100×100 în `generate_logo.py` — singura sursă. După o schimbare:

```
python3 ops/branding/generate_logo.py                                # Android (adaptiv + monocrom), OdysseyLogo.kt, logo.svg, layers.txt
java -Djava.awt.headless=true ops/branding/RenderIcon.java [preview] # iosApp/.../AppIcon-1024.png (+ previzualizări în [preview])
```

Nu edita de mână fișierele generate. Fontul Inter e sub licența OFL (`mobile/licenses/Inter-OFL.txt`).

## APK Android (release)

- Build (din `mobile/`): `./gradlew -Pkotlin.compiler.execution.strategy=in-process :androidApp:assembleRelease` → `mobile/androidApp/build/outputs/apk/release/androidApp-release.apk`. Varianta release vorbește cu `https://fitness.tail622837.ts.net`; cea de debug rămâne pentru emulator (`10.0.2.2:8081`).
- Semnare: cheia e în `~/.config/fitness-release/` (`odyssey-release.jks` + `signing.properties` cu parolele, `700`/`600`, în afara git-ului; altă cale prin `ODYSSEY_SIGNING_PROPERTIES`). Fără fișier, APK-ul iese nesemnat. Amprenta certificatului (SHA-256): `9C:EF:69:72:0A:3A:7A:0E:C6:6B:A1:3B:FA:72:8D:A2:C6:4B:6E:1D:17:27:F6:4D:7F:6C:D6:80:EB:DC:E1:96`.
- **Directorul trebuie copiat și în afara serverului.** Fără aceeași cheie, o versiune nouă nu se instalează peste cea veche (trebuie dezinstalată, cu pierderea datelor nesincronizate).
- Actualizare: mărește `versionCode` (și `versionName`) în `mobile/androidApp/build.gradle.kts`, reconstruiește, instalează peste.
- Instalare: copiază APK-ul pe telefon și deschide-l (permite „Instalează aplicații necunoscute”), sau `adb install -r androidApp-release.apk`. Contul nou cere emailul în `REGISTRATION_ALLOWLIST` (`.env`) + repornirea backend-ului.

## Conectorul AI (Claude, ChatGPT)

- Pornire: `CONNECTOR_PUBLIC_URL=https://fitness.tail622837.ts.net` în `.env` (fără `/` la final), apoi repornirea backend-ului. Oprire: șterge linia și repornește; tot ce ține de conector răspunde 404.
- Adresa de adăugat în Claude sau ChatGPT: `https://fitness.tail622837.ts.net/mcp`.
- Verificare: `curl -si -X POST https://fitness.tail622837.ts.net/mcp` → 401 cu `resource_metadata` în `WWW-Authenticate`.
- Ce a folosit AI-ul: `grep "Connector tool" ~/fitness-app.log` (ore UTC; unealta, ok/refused, durata; fără date).
- Toate conexiunile unui cont se închid din telefon (Profil → Aplicații conectate). Urgență, pentru toată lumea: `UPDATE connector_grants SET revoked_at = now() WHERE revoked_at IS NULL;`
