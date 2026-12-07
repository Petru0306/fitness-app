# CLAUDE.md

## Proiect

Aplicație de fitness tracking (workout + nutriție + progres), în stilul Strong dar completă. Backend Spring Boot, client mobil Kotlin Multiplatform, hostat pe un VPS.

## Stack

- Backend: Java 21, Spring Boot, PostgreSQL, Flyway pentru migrări (necesită explicit `spring-boot-starter-flyway`, auto-configurarea Flyway nu mai vine din `flyway-core` singur — modularizare Spring Boot 4.x)
- Client mobil: Kotlin Multiplatform + Compose Multiplatform (Android + iOS din același codebase)
- Hosting: VPS (mașină virtuală Hyper-V, Ubuntu, accesat prin SSH) — vezi secțiunea 8 din spec

## ⚠️ Medii și porturi

Postgres pentru acest proiect rulează **în Docker pe portul 5433 în toate mediile** (default-ul din `docker-compose.yml`), ca setup-ul să fie identic peste tot. Motivul pentru 5433 diferă însă de la mașină la mașină:

- **Laptop de dezvoltare (Windows)**: 5432 e ocupat de o instanță Postgres nativă (serviciu Windows, `postgresql-x64-17`) folosită de alt proiect (`glink`). Verifică `.env`/`docker-compose.yml` dacă apar erori de conexiune sau tabele lipsă.
- **Server de hosting (VPS: mașină virtuală Hyper-V, Ubuntu 26.04, 4 vCPU Xeon E5-2698 v4, 7 GB RAM, accesat prin SSH)**: 5432 e **liber** (verificat pe 2026-12-03). Pe server rulează și alte containere (listmonk, caddy pe 80/443, ziff-portal); `listmonk-db` folosește 5432 doar intern în rețeaua lui Docker, nu pe host. Proiectul ăsta e izolat în compose project-ul `fitness-app`. Postgres e legat doar pe `127.0.0.1:5433` (Docker ocolește `ufw`, deci nu expunem DB-ul în rețea); acces din pgAdmin prin tunel SSH. Secretele (`DB_PASSWORD`, `JWT_SECRET`) sunt în `.env` (gitignored, `chmod 600`). Spring nu citește `.env` singur: rulează cu `set -a && . ./.env && set +a` înainte de `./mvnw`. Android SDK (linie de comandă) e în `~/android-sdk` (`ANDROID_HOME` în `~/.bashrc`): pe server se compilează și se testează clientul, dar **emulatorul nu poate rula aici** (VM fără KVM/virtualizare imbricată, RAM insuficient) — emulatorul rulează în Android Studio pe laptopul Windows, codul ajunge acolo prin GitHub.

## Convenții

- Toate greutățile se salvează intern în **kg**; conversia la lbs se face doar la afișare, pe baza preferinței utilizatorului (`users.weight_unit_pref`)
- Exercițiile predefinite nu au owner (`exercises.created_by_user_id` = NULL); cele custom au owner
- Migrările Flyway: numerotare secvențială `V{n}__{descriere}.sql`, niciodată editate după ce au fost aplicate — orice schimbare e o migrare nouă
- Cod de producție de la prima linie — fără shortcut-uri sau cod de prototip
- **Entități sincronizate (offline-first)** — `Exercise`, `Routine`, `WorkoutSession` extind `SyncableEntity`: ID-ul e atribuit (generat de client la sync, `UUID.randomUUID()` în constructor pe REST), nu de DB; copiii (`RoutineExercise`, `WorkoutSet`) au tot ID-uri atribuite. Orice mutator de agregat apelează `touch()` (altfel `updated_at` nu se schimbă și clienții nu primesc modificarea la pull). Orice ștergere a unei entități sincronizate trebuie să treacă prin `TombstoneService` (altfel celelalte dispozitive nu află). O entitate sincronizată nouă: extinde `SyncableEntity` + intră în push/pull din `SyncService`
- **Client mobil:** schema SQLDelight se schimbă doar cu migrare `.sqm` nouă + snapshot (`./gradlew :shared:generateCommonMainFitnessDatabaseSchema` înainte de schimbare); `verifyMigrations` e activ. Regulile de progresie, conversia kg/lbs și limitele de nutriție există și în `mobile/.../domain/` — se schimbă împreună cu backend-ul
- **Nutriție:** valorile nutritive au 2 zecimale (server `NUMERIC(..,2)`, telefon `Long` x100); intrările din jurnal păstrează o copie a valorilor alimentului — nu le recalcula din `foods`. Entitățile noi (alimente custom, jurnal, greutate) sunt doar prin sync, fără CRUD REST
- **Progres (Etapa 3):** măsurătorile au 4 zecimale (cm sau %; server `NUMERIC(8,4)`, telefon `Long` x10000), ca o valoare tastată în inch cu 2 zecimale să revină exact; lungimile se afișează în cm sau inch după unitatea de greutate (kg → cm, lbs → in). Pozele: metadatele prin sync, JPEG-ul separat (`PUT/GET /api/photos/{id}/content`), stocat pe disc în `app.photos.dir` (`PHOTOS_DIR`, implicit `~/fitness-app-data/photos`), **niciodată servit static** — doar prin API cu autentificare, doar owner-ului. Calendarul/seria se calculează pe telefon din sesiunile terminate (fără tabel nou)
- **Etapa 4:** scanarea meselor e doar online și **nu loghează nimic pe server** — telefonul arată estimările, userul le corectează, cele alese devin intrări `food_entry` obișnuite (nelegate de un aliment). Poza nu se păstrează (nici pe server, nici pe telefon). Configurare: `ANTHROPIC_API_KEY` (fără ea → 503), `MEAL_SCAN_MODEL` (implicit `claude-opus-5-5`), `MEAL_SCAN_DAILY_LIMIT` (implicit 20; zile UTC; o scanare eșuată nu se numără). Datele de sănătate (Health Connect / HealthKit) sunt doar citite, live, pe telefon — nu se salvează local și nu ajung pe server; permisiunile Android sunt în manifest și în `HealthConnectData.PERMISSIONS` (se schimbă împreună)
- **Autentificare:** access token JWT de 15 min (`app.jwt.expiration-ms`) + refresh token rotit la fiecare folosire (`refresh_tokens`, doar hash-ul; `app.auth.refresh-ttl=60d`). Orice cerere nouă cu autentificare pe telefon trece prin `authorized { token -> ... }` din `FitnessApi` (reînnoiește și repetă la 401/403) — nu pune `bearerAuth` direct, în afară de `currentUser` din sign-in
- Migrările care modifică exerciții predefinite trebuie să seteze și `updated_at = now()`, altfel clienții nu le primesc la pull
- **Niciodată `repository.save()`/`saveAndFlush()` pe o entitate deja managed (fetch-uită în aceeași tranzacție) după ce i-ai mutat o colecție `cascade=ALL`, dacă ai nevoie de id-ul generat al copilului nou imediat** — `save()` pe o entitate non-nouă apelează `merge()`, iar `merge()` creează o copie internă separată pentru orice element nou/tranzient din colecție (referința ta locală rămâne cu id `null` pentru totdeauna). Folosește `entityManager.flush()` direct — declanșează `PERSIST` normal pe colecția deja dirty, care atașează chiar obiectul tău, nu o copie

## Ordine de construcție (dependințe tehnice, nu MVP)

1. Auth + schema users → workout tracking (exerciții, rutine, seturi, 1RM, PR-uri)
2. Nutriție (bază de date alimente + logare mese + target calorii/macro)
3. Progres vizual (poze, măsurători, calendar/streak)
4. AI photo scan mese + integrare wearables

## Status curent

**Etapa 1 (auth + workout tracking) — COMPLETĂ (backend), verificată pe server 2026-12-03.** 13 migrări (V1–V13), auth JWT, exerciții (predefinite + custom CRUD), grupe musculare, rutine (cu `restSeconds` + superseturi), sesiuni/seturi, PR-uri (per exercițiu + per grup muscular, recalculate la ștergere), istoric per exercițiu, sugestii progressive overload, kg/lbs (stocare kg cu 3 zecimale, conversie la margine API). Backend pregătit pentru sync (V13, `/api/sync/push` + `/api/sync/pull`, last-write-wins, tombstones). 47 teste + e2e. **Client mobil Etapa 1 — ecrane complete** în `mobile/` (KMP: `shared` + `androidApp`; SQLDelight + outbox + `SyncEngine`; rutine, antrenament în curs cu timer de odihnă, istoric, PR-uri, kg/lbs), verificat în emulator. **Etapa 2 (nutriție + greutate corporală) — backend + ecrane** (2026-12-07): Open Food Facts (căutare prin server, cache în `foods`), jurnal de mese, alimente proprii, ținte zilnice, greutate cu grafic; 65 teste backend, 54 host + 2 e2e. **Etapa 3 (progres vizual) — backend + ecrane** (2026-12-07): tab „Progres” (calendar heatmap + serie pe săptămâni, istoric, greutate, măsurători, poze), măsurători predefinite + proprii cu grafic, poze de progres (cameră/galerie, redimensionate la 1600 px fără metadate EXIF/GPS, grilă pe unghiuri, comparație alăturată); 71 teste backend, 71 host + 3 e2e. Build din `mobile/`: `./gradlew -Pkotlin.compiler.execution.strategy=in-process :shared:testAndroidHostTest :androidApp:assembleDebug :shared:compileKotlinIosArm64` (in-process: pe VPS RAM-ul e puțin, mai ales cu IDE-ul remote deschis; rulează task-urile grele separat). **Etapa 4 (scanare AI a meselor + date de sănătate) — backend + ecrane** (2026-12-07): `POST /api/meals/scan` (Claude vision prin SDK-ul oficial `anthropic-java`, răspuns structurat, limită zilnică per cont în `meal_scan_usage`, V16), ecran de revizuire pe telefon → intrări normale în jurnal; Health Connect / Apple Health citite pe telefon (calorii active arse, puls în antrenament, puls în repaus), nestocate și nesincronizate; 77 teste backend, 78 host. **Refresh tokens** (2026-12-07, V17): access JWT 15 min + refresh token rotit, 60 de zile; 83 teste backend, 84 host. Următorul pas: verificarea în emulator a ecranelor din etapele 2–4 (camera și Health Connect incluse), retestarea scanării cu credite pe contul Anthropic. Backup: zilnic, criptat, pe același VPS (`ops/backup.sh` din cron, vezi `ops/README.md`).

Vezi tabelul de status din specificațiile complete pentru detalii pe fiecare piesă.

## Referință completă

Pentru context complet (trade-off-uri de design, opțiuni discutate, roadmap detaliat): @specificatii-app-fitness.md