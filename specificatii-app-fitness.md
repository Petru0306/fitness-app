# Specificații — Aplicație Fitness & Nutrition Tracking

## 1. Rezumat

Aplicație mobilă (Android/iOS) pentru urmărirea antrenamentelor (în stilul Strong, cu focus pe progressive overload), a nutriției, și a progresului fizic general. Backend Spring Boot + PostgreSQL, hostat pe un VPS propriu (vezi secțiunea 8).

---

## 2. Stack tehnic

| Componentă | Decizie |
|---|---|
| Backend | Java 21 + Spring Boot + PostgreSQL |
| Mobile client | Kotlin Multiplatform + Compose Multiplatform — vezi secțiunea 7 |
| Hosting | VPS (VM Hyper-V, Ubuntu), Postgres în Docker — vezi secțiunea 8 |
| Autentificare | JWT / OAuth2 (presupunere — de confirmat) |
| Sincronizare | Necesară cont de user + API remote (nu doar local storage, fiindcă vrei grafice de evoluție pe termen lung) |

---

## 3. Modul: Workout Tracking

**Confirmate:**
- [x] Bibliotecă de exerciții personalizabilă (adaugi exerciții proprii pe lângă cele predefinite)
- [x] Template-uri/rutine reutilizabile (ex: Push/Pull/Legs, Upper/Lower, salvate și reordonabile)
- [x] Timer de odihnă între seturi (cu notificare/vibrație la final; pauză automată după tipul exercițiului și setul făcut)
- [x] Sugestii automate de progressive overload (progresie dublă pe interval de repetări, pe ultimele 6 antrenamente, cu platou și deload — vezi rândul „Antrenament inteligent” din status)
- [x] Superseturi/circuite (grupare de exerciții fără pauză între ele)
- [x] Personal records automate (1RM estimat, greutate maximă, volum maxim per exercițiu, per grup muscular)

**Confirmate suplimentar:**
- [x] Calcul automat de 1RM estimat (formula Epley/Brzycki)
- [x] Grupare pe grupe musculare (piept/spate/picioare/etc) pentru fiecare exercițiu din bibliotecă
- [x] Istoric "ultima dată când ai făcut acest exercițiu" vizibil direct în timpul antrenamentului (ca în Strong)
- [x] Unități: kg + lbs configurabil (setare de user)

---

## 4. Modul: Nutriție & Calorii

**Confirmate:**
- [x] Căutare/bază de date alimente (ex: Open Food Facts API — gratuit, sau USDA FoodData Central)
- [x] Target zilnic de calorii + macro-uri (proteine/carbohidrați/grăsimi)
- [x] Logare mese pe categorii (mic dejun/prânz/cină/gustări)
- [x] Ținte calculate dintr-un chestionar, cu descrierea corpului dorit citită de AI (2026-12-11 — vezi rândul din status)
- [x] **AI photo scan** — analiză automată a macro-urilor dintr-o poză a mesei

**Notă tehnică importantă despre AI photo scan:**
Acesta e feature-ul cel mai complex tehnic din tot proiectul. Câteva puncte de care trebuie să ținem cont:
- Se poate implementa cu un model de vision (ex: Claude API cu image input) care estimează ingredientele și cantitățile dintr-o poză, apoi caută valorile nutriționale.
- **Acuratețea e limitată prin natura problemei** — estimarea vizuală a cantităților (grame de orez, mărimea unei porții de carne) e inerent aproximativă. Trebuie tratat ca "estimare de pornire, editabilă de user", nu ca valoare exactă.
- Costă bani per request (API call către un model de vision), deci ar trebui gândit ca feature opțional/premium sau cu limită de utilizări.
- Alternativ, poate fi fază 2, după ce restul aplicației e stabil.

**Confirmate suplimentar:**
- [x] AI photo scan se construiește după ce modelul de date pentru mese există (ordine logică de dependințe, nu "fază de test")
- [x] Opțiune manuală de căutare/adăugare aliment, ca variantă principală + fallback pentru AI scan

---

## 5. Modul: Progres & Extra

**Confirmate:**
- [x] Greutate corporală + grafic evoluție în timp
- [x] Poze de progres (comparație side-by-side în timp)
- [x] Măsurători corporale (talie, braț, piept, etc — configurabile)
- [x] Calendar/streak cu zilele de sală (inițial heatmap tip GitHub; din 2026-12-11 calendar lunar tip telefon, cu rutina, caloriile și semaforul nutriției pe fiecare zi)
- [x] Integrare cu wearables (Garmin/Apple Watch/Fitbit)

**Notă despre integrarea wearables:**
Aceasta e complexă din alt motiv — fiecare producător are propriul API/SDK (Garmin Connect API, Apple HealthKit, Fitbit Web API), cu procese diferite de autorizare și aprobare pentru acces la date. E realist ca **fază 3**, după ce core-ul aplicației e funcțional. De clarificat ce ai vrea să tragi de acolo: doar calorii arse / puls / somn?

---

## 6. Ordine de construcție (nu "MVP", ci dependințe tehnice)

Decizie: construim **toate** feature-urile cerute, la calitate de producție de la primul rând de cod — fără shortcut-uri, fără cod de prototip aruncat mai târziu. Ordinea de mai jos nu e o listă de "ce tăiem pentru moment", ci pur și simplu ordinea în care lucrurile pot fi construite, pentru că fiecare etapă depinde de infrastructura celei anterioare (nu poți construi scanarea AI de mese înainte să existe modelul de date pentru mese, de exemplu).

**Etapa 1 — Fundație:**
- Autentificare user + schema de bază de date
- Workout tracking complet (exerciții, grupe musculare, rutine, seturi/reps/greutăți, timer odihnă, 1RM estimat, PR-uri, istoric per exercițiu)
- Sugestii progressive overload

**Etapa 2 — Nutriție:**
- Integrare bază de date alimente (Open Food Facts / USDA)
- Logare mese manuală (căutare + target calorii/macro)
- Greutate corporală + grafic

**Etapa 3 — Progres vizual:**
- Poze de progres + măsurători corporale
- Calendar/streak (heatmap)

**Etapa 4 — Feature-uri avansate:**
- AI photo scan pentru mese
- Integrare wearables (Garmin/Apple Watch/Fitbit)

---

## 7. Client mobil — DECIS

**Kotlin Multiplatform + Compose Multiplatform.** Rămâi în ecosistemul JVM, un singur codebase pentru Android + iOS, și poți partaja logică de business (nu doar UI) cu backend-ul Spring Boot.

**Decizii (2026-12-03):**
- **Când:** clientul pentru Etapa 1 se face **acum, înainte de Etapa 2**. Apoi fiecare etapă (2, 3, 4) se livrează complet: backend + ecranele ei împreună. Motiv: timer-ul de odihnă cu notificare și istoricul „ultima dată” din timpul antrenamentului sunt feature-uri de client, iar un client real validează contractele API înainte ca etapele următoare să le copieze pattern-urile.
- **Platforme:** iOS e țintă principală, alături de Android. Dezvoltarea de zi cu zi se face pe **laptopul Windows, în emulatorul Android**. UI-ul și logica sunt în cod comun (`commonMain`), deci se comportă la fel pe iOS. Build-ul și testarea iOS cer macOS (simulatorul iOS și Xcode există doar pe Mac); instalarea pe iPhone peste limita de 7 zile cere cont Apple Developer (99 $/an).
- **Offline-first:** aplicația funcționează complet offline în timpul antrenamentului. Arhitectura:
  - bază de date locală pe telefon (**SQLDelight**, KMP); UI-ul citește doar din DB-ul local, sync-ul cu serverul rulează în fundal;
  - **ID-uri UUID generate de client**, ca retrimiterea aceluiași set după o reconectare să fie idempotentă (fără duplicate);
  - sync incremental: `updated_at` + `deleted_at` (tombstones) pe tabelele sincronizate + endpoint „schimbări de la momentul X”;
  - PR-urile rămân calculate pe server (are istoricul complet); offline clientul afișează valori provizorii (1RM Epley local), înlocuite la sync;
  - **Sugestiile de progresie se calculează pe telefon** (decis 2026-12-03, la implementarea ecranelor): trebuie să meargă offline în sală, iar pull-ul nu conține sugestii. Algoritmul e portat 1:1 din `ProgressionService` în `mobile/.../domain/Progression.kt`, cu aceleași cazuri de test pe ambele părți — **orice schimbare a regulilor se face în ambele locuri**. Conversia kg/lbs e la fel (aritmetică exactă, HALF_UP, ca `WeightUnit` din backend);
  - merge offline: antrenament complet (sesiuni, seturi, timer, rutine, exerciții, istoric din cache). Cere internet: login-ul inițial, iar în Etapa 2 căutarea de alimente.

- **Repo:** clientul stă în același repo, în folderul `mobile/` (backend-ul rămâne în rădăcină). Contractele API și clientul evoluează împreună.
- **Conflicte de sync:** „ultima scriere câștigă” (last-write-wins), per entitate — suficient pentru un singur user pe cont.
- **macOS:** nu există Mac disponibil. Se dezvoltă și se testează întâi pe Android; codul iOS-specific (`iosMain`) se ține minim. Build-urile iOS se vor face prin GitHub Actions cu runner macOS (sau Mac în cloud) când ajungem acolo.

**Contract sync (implementat 2026-12-03):**
- **Flux client:** la fiecare sincronizare, întâi `POST /api/sync/push` cu outbox-ul local, apoi `GET /api/sync/pull?since=<cursor>` (fără `since` la prima pornire). Se salvează `cursor`-ul din răspuns pentru următorul pull.
- **Push:** `exercises` (doar custom), `routines` și `sessions` ca agregate întregi (cu exercițiile/seturile lor, potrivite după id), plus `deletions` (`entityType`: `exercise`/`routine`/`session`). Fiecare element are `modifiedAt` (ceasul telefonului). Se aplică în ordinea exerciții → rutine → sesiuni → ștergeri, fiecare în tranzacția lui. Rezultat per element:
  - `APPLIED`: salvat (sau era deja identic — retrimiterea e idempotentă) → se scoate din outbox;
  - `STALE`: serverul are o modificare mai nouă (editare sau ștergere) → se scoate din outbox, versiunea serverului vine la următorul pull;
  - `REJECTED` (cu `message`): invalid/nepermis → se scoate din outbox (retrimis neschimbat ar pica din nou) și se semnalează în UI.
- **Pull:** agregatele schimbate de la cursor (inclusiv exercițiile predefinite), lista completă de grupe musculare și de PR-uri (recalculate pe server), plus `deletions` de aplicat local. Cursorul se suprapune intenționat 30 s cu fereastra anterioară, deci aplicarea pe client trebuie să fie upsert după id.
- **Greutăți în sync: mereu kg** (`weightKg`, 3 zecimale); conversia în lbs e doar la afișare.
- **Reguli de conflict:** câștigă `modifiedAt` mai mare; la egalitate e același push retrimis. O editare mai veche decât o ștergere nu readuce entitatea; una mai nouă o readuce. Timestamp-uri cu peste 10 min în viitor sunt respinse (ceas greșit pe telefon ar câștiga orice conflict).
- **Rutină ștearsă:** sesiunile care o referă rămân, cu `routineId = null` pe server; clientul face la fel local când primește ștergerea rutinei.
- **Nutriție (Etapa 2, implementat 2026-12-07):** tipuri noi în push/pull/ștergeri: `food` (doar alimente custom), `food_entry` (jurnalul de mese: zi locală `loggedOn` ISO, masa, cantitate în grame, plus **copia** numelui și a valorilor la 100 g din momentul logării — editarea/ștergerea alimentului nu schimbă zilele trecute; `foodId` doar indică sursa, devine null dacă alimentul dispare sau nu e al userului) și `body_weight` (zi + kg cu 3 zecimale; o zi poate avea mai multe rânduri din dispozitive offline diferite, clientul arată ultima modificare). Valorile nutritive au 2 zecimale. Țintele zilnice (`nutrition_goals`, valabile de la o zi încolo) se setează online cu `PUT /api/nutrition/goals` și vin complete în fiecare pull. Căutarea de alimente (`GET /api/foods/search?q=`) e online; offline, telefonul caută în alimentele proprii și în produsele alese anterior. Entitățile noi nu au CRUD REST (aplicația mobilă e singurul client) — doar sync.
- **Progres (Etapa 3, implementat 2026-12-07):** tipuri noi în push/pull/ștergeri: `measurement_type` (doar tipurile proprii în push; pull-ul aduce și cele 14 predefinite, cu cheie englezească în `name` — `waist`, `body_fat` etc. — tradusă pe telefon; unitatea `length`/`percent` se alege la creare și nu se mai schimbă), `measurement` (zi + valoare în cm sau %, 4 zecimale; ștergerea unui tip îi șterge valorile peste tot, fără tombstone-uri separate) și `photo` (doar metadate: zi, unghi `front`/`side`/`back`/`other`; `hasContent` e setat de server). Poza propriu-zisă se urcă **după** ce metadatele au fost acceptate, cu `PUT /api/photos/{id}/content` (`image/jpeg`, max 10 MB, idempotent; altă poză pe același id → 409) și se descarcă cu `GET` (doar owner-ul; `Cache-Control: private, immutable`). Urcarea schimbă `updated_at`, deci celelalte dispozitive află din pull că poza se poate descărca. Pe telefon, pozele neurcate contează ca modificări nesincronizate (avertisment la ieșirea din cont); o urcare refuzată (4xx) nu se mai reîncearcă, una eșuată (rețea/5xx) da. Calendarul de sală se calculează pe telefon din sesiunile terminate: o serie = săptămâni consecutive (luni–duminică) cu cel puțin un antrenament; săptămâna în curs nu rupe seria până nu se termină.
- **STALE garantează retrimiterea:** când un push pierde (STALE), serverul „atinge” versiunea câștigătoare (`updated_at`, respectiv `recorded_at` pe tombstone), ca să apară sigur în următorul pull incremental, chiar dacă cursorul clientului trecuse deja de ea.

**Deschis:**
- Scanare AI: pornește doar după ce `ANTHROPIC_API_KEY` e pus în `.env` pe server. Costul e per scanare; limita implicită e 20/zi/cont (`MEAL_SCAN_DAILY_LIMIT`).
- Wearables — decis 2026-12-07: doar Health Connect + Apple Health, citite pe telefon (fără API-uri Garmin/Fitbit directe: ceasurile lor scriu deja acolo). Date: calorii active arse și puls (nu pași, nu somn). Nu se sincronizează pe server (sunt deja în magazinul de sănătate al telefonului; nu trimitem date medicale inutil). Unele ceasuri scriu doar calorii totale, nu active — atunci cardul nu apare.
- Scanare cod de bare (cameră) pentru alimente — de făcut (OFF are codurile; backend-ul le salvează deja).
- **Build iOS fără Mac (2026-12-10):** `mobile/iosApp/` (XcodeGen: `project.yml` + wrapper SwiftUI care cheamă `MainViewController(apiBaseUrl)`, `Info.plist`, entitlement HealthKit; `.xcodeproj` nu e în git) + workflow manual `.github/workflows/ios.yml` pe runner macOS → `.ipa` semnat ad-hoc, ca artefact. Instalare pe iPhone fără App Store: Sideloadly/AltStore cu Apple ID gratuit (resemnare la 7 zile) sau, cu cont Developer (99 $/an), TestFlight. Backend-ul trebuie să fie accesibil public prin HTTPS (iOS blochează http) — URL-ul e input al workflow-ului, implicit `https://fitness.tail622837.ts.net`. Primul build pe CI reușit (2026-12-10; a cerut un fix: Kotlin/Native nu compilează un `object` care extinde `NSObject` — delegatul de notificări e acum clasă ținută într-un `val`). Neverificat încă: prima rulare pe telefon. Ideea unei versiuni web a fost abandonată (2026-12-10).
- Limba UI: texte în română, centralizate în `ui/Strings.kt`; trecerea la Compose resources (multi-limbă) când e nevoie.
- Cont Apple Developer (99 $/an) — necesar abia pentru instalarea pe iPhone / TestFlight.

---

## 8. Hosting — DECIS

**Corectat 2026-12-03:** serverul real nu e un laptop fizic, ci un **VPS** — mașină virtuală pe Hyper-V (hypervisor Microsoft), Ubuntu 26.04, 4 vCPU (Intel Xeon E5-2698 v4), 7 GB RAM, ~150 GB disc liber, accesat prin SSH. Pe el rulează și alte servicii (listmonk, Caddy pe 80/443, ziff-portal).

Implicații:
- RAM-ul e limitat (~3 GB liberi cu tot ce rulează) — de ținut cont la deployment (limite de memorie pentru JVM) și la build-uri Gradle/Maven pe server.
- VM-ul nu expune virtualizare hardware (KVM), deci **emulatorul Android nu poate rula pe server**; rulează în Android Studio pe laptopul Windows de dezvoltare.
- Caddy, deja pornit pe 80/443, poate servi API-ul prin HTTPS (subdomeniu + certificat automat) când ajungem la deployment / testare pe telefon real.
- Backup-urile DB **și ale pozelor de progres** (`PHOTOS_DIR`, implicit `~/fitness-app-data/photos`, director `700`) trebuie să plece de pe VPS (dacă VM-ul se pierde, se pierd și datele) — de decis la deployment. Pozele sunt date sensibile: backup-ul trebuie criptat.
- **Backup — decis 2026-12-07: pe același server.** `ops/backup.sh` din cron, zilnic la 03:30 UTC: `pg_dump` + pozele într-o arhivă criptată gpg AES-256 în `~/fitness-app-backups/` (14 zile + câte una pe lună, 6 luni); fiecare arhivă e verificată (decriptare + `pg_restore --list`), `ops/restore.sh check` restaurează într-o bază temporară. Parola în `~/.config/fitness-backup/passphrase`, cu o copie în afara serverului. Limitare asumată: nu protejează la pierderea VM-ului; arhivele, fiind criptate, se pot copia oricând pe altă mașină.

---

## 9. Bază de date alimente — DECIS

**Decis 2026-12-07: doar Open Food Facts** (fără cheie, produse ambalate inclusiv românești). Alimentele generice („orez fiert”, „piept de pui gătit”) le acoperă alimentele proprii ale userului (custom). USDA se poate adăuga ulterior lângă OFF, fără schimbări de model (`foods.source`).

Implementare: serverul caută prin search-a-licious (`https://search.openfoodfacts.org/search`), cu User-Agent propriu (`OFF_USER_AGENT`, ideal cu un contact) și maxim 60 de cereri/minut pe tot serverul. Produsele găsite se salvează în `foods` (după cod de bare), iar rezultatele căutărilor se țin 6 h în memorie; dacă OFF nu răspunde, căutarea întoarce produsele deja salvate (`complete: false`). Produsele fără calorii sau fără vreun macronutrient sunt ignorate (ar număra greșit ziua). Scanarea codului de bare cu camera nu e făcută încă.

Notă inițială (comparația):
- **Open Food Facts** — gratuit, fără cheie API, bază de date comunitară (calitate variabilă pe produse locale/românești), acoperire bună pe produse ambalate cu cod de bare.
- **USDA FoodData Central** — necesită cheie API gratuită (înregistrare simplă), date foarte solide pentru alimente de bază/generice (ex: "piept de pui", "orez fiert"), acoperire slabă pe produse comerciale specifice.
- Realist, o combinație a celor două acoperă cel mai bine cazul de utilizare (OFF pentru produse ambalate, USDA pentru alimente gătite/generice).

---

## 10. Mod de lucru (orchestrare Claude ↔ Claude Code)

Această conversație funcționează ca **arhitect/orchestrator**: aici se iau deciziile de design, se dau specificațiile exacte (schema SQL, entități, contracte de API), iar implementarea propriu-zisă se face în VSCode cu **Claude Code**.

Flux per pas:
1. Aici primești specificația exactă de implementat (cod SQL/Java concret, nu doar descriere vagă).
2. Dai specificația lui Claude Code să o implementeze.
3. Îmi trimiți înapoi:
   - Pentru cod structural (migrări Flyway, entități JPA, schema bazei de date) → **fișierul generat propriu-zis**, ca să verific exact ce s-a scris.
   - Pentru cod de rutină (controllere CRUD simple, boilerplate, teste) → rezumatul output-ului lui Claude Code e suficient.
4. Actualizez secțiunea de status de mai jos, ca să avem mereu un singur document sursă-de-adevăr.

### Status implementare

| Etapă | Componentă | Status |
|---|---|---|
| 1 | Migrare Flyway `V1__create_users_table.sql` | ✅ Confirmat pe DB real (Docker, port 5433) |
| 1 | Entitate JPA `User` + `WeightUnit` + `WeightUnitConverter` | ✅ Făcut |
| 1 | Migrări `V2__create_muscle_groups_table.sql` + `V3__create_exercises_table.sql` | ✅ Confirmat pe DB real |
| 1 | Entități JPA `MuscleGroup` + `Exercise` | ✅ Făcut |
| 1 | Auth (JWT + BCrypt password hashing) | ✅ Confirmat funcțional end-to-end pe DB real (register/login/duplicate/wrong-password/protected-endpoints toate testate cu curl) |
| 1 | Refactor `UserPrincipal` (wraps `User`, expune `getId()`) | ✅ Complet, testat pe DB real |
| 1 | Schema + entități `routines` + `routine_exercises` (agregat cu `addExercise`/`removeExercise`) | ✅ Confirmat pe DB real + test integrare cascade/orphanRemoval (validat prin mutation testing — dezactivat temporar `orphanRemoval` pentru a confirma că testul chiar pică) |
| 1 | Schema + entități `workout_sessions` + `workout_sets` (agregat cu `addSet`/`removeSet`, `endSession()`) | ✅ Confirmat pe DB real + teste integrare (cascade/orphanRemoval + `ON DELETE SET NULL` pe `routine_id`, ambele verificate pe DB real). `reps` corectat pe `@Positive` (nu `@PositiveOrZero`) |
| 1 | Schema + entitate `personal_records` (`max_weight`, `estimated_1rm`, `max_set_volume` — volum per set, confirmat, nu per sesiune) + `PersonalRecordService` | ✅ Confirmat pe DB real + 3 teste integrare (creare, warmup exclus, upsert cu mutation-testing pe comparator) |
| 1 | **Schema completă Etapa 1 (8 tabele)** | ✅ Toate migrările + entitățile + testele confirmate pe DB real |
| 1 | Endpoint-uri REST — Exerciții + Rutine (batch 1/3) | ✅ Confirmat pe DB real. 3 bug-uri reale găsite prin testare (`@Transactional` lipsă → `LazyInitializationException`; `createdAt`/`id` null din `save()` fără flush; `UNIQUE(routine_id, order_index)` ciocnind pe INSERT-before-DELETE la `replaceExercises` → fix cu `DEFERRABLE INITIALLY DEFERRED`). Gap de autorizare (vizibilitate exerciții custom) — corectat retroactiv cu `findVisibleExercise`, testat cu 2 useri |
| 1 | Endpoint-uri REST — Sesiuni + Seturi + Personal Records (batch 2/3) | ✅ Confirmat pe DB real. Bug real prins prin testare: `save()`/`merge()` pe entitate deja managed crea copie separată pentru copilul nou din colecția `cascade=ALL` → `id: null` local + `TransientPropertyValueException` la `PersonalRecordService`. Fix: `entityManager.flush()` direct (persist, nu merge) |
| 1 | Server de hosting (VPS, VM Hyper-V, Ubuntu) | ✅ 2026-12-02/03: Java 21 (OpenJDK, apt), Docker deja prezent; Postgres 17 în Docker pe `127.0.0.1:5433` cu `restart: unless-stopped`; `.env` cu secrete generate (gitignored, `chmod 600`). Acces din pgAdmin prin tunel SSH |
| 1 | Audit spec vs. cod (2026-12-03) | ⚠️ Statusul anterior „Etapa 1 completă” era incorect: lipseau progressive overload, superseturi, istoric per exercițiu, PR per grup muscular, kg/lbs efectiv, durată de odihnă, endpoint grupe musculare. Toate implementate în rândurile de mai jos |
| 1 | Migrări `V10` (rest + superset pe `routine_exercises`), `V11` (greutăți `NUMERIC(7,3)`, PR `NUMERIC(11,3)`), `V12` (indexuri istoric) | ✅ Confirmat pe DB real. V11 necesar pentru kg/lbs: cu 2 zecimale, 225 lbs → 102.06 kg → 225.01 lbs; cu 3 zecimale orice valoare introdusă cu ≤2 zecimale revine exact (test parametrizat) |
| 1 | Unități kg/lbs | ✅ `GET/PATCH /api/users/me` (`weightUnit`: `kg`/`lbs`). Request-urile primesc greutatea în unitatea userului, stocarea e mereu kg, răspunsurile convertesc și includ `weightUnit`. Validare: max 2000, max 2 zecimale |
| 1 | `GET /api/muscle-groups` + `PUT`/`DELETE /api/exercises/{id}` (doar custom, doar owner) | ✅ Ștergerea unui exercițiu folosit în rutine/istoric → 409 cu mesaj clar; predefinite / ale altui user → 404 |
| 1 | Timer odihnă (`restSeconds` per exercițiu în rutină, default 90, 0–3600) | ✅ Backend-ul stochează durata; timer-ul + notificarea/vibrația sunt în clientul mobil |
| 1 | Superseturi/circuite (`supersetGroup` în rutină) | ✅ Exercițiile cu același `supersetGroup` se fac back-to-back, odihna după ultimul membru. Validat în agregatul `Routine`: ≥2 membri, adiacenți după `orderIndex`. Limitare: doar la nivel de rutină (sesiunile libere nu au superseturi) |
| 1 | Istoric „ultima dată” — `GET /api/exercises/{id}/history?limit=&excludeSessionId=` | ✅ Sesiuni newest-first cu seturile exercițiului; `excludeSessionId` = sesiunea în curs, ca să nu apară ea însăși ca „ultima dată” |
| 1 | Sugestii progressive overload — `GET /api/routines/{id}/suggestions?excludeSessionId=` | ✅ Toate seturile de lucru ≥ target reps și ≥ target sets → `INCREASE_WEIGHT` (+2.5 kg / +5 lbs); altfel `HOLD_WEIGHT` (aceeași greutate, +1 rep față de cel mai slab set, plafonat la target); bodyweight (0 kg) atins → `INCREASE_REPS`; fără istoric → `NO_HISTORY` |
| 1 | PR per grup muscular — `GET /api/personal-records/by-muscle-group` | ✅ Pentru fiecare grupă + tip de record: cel mai bun record dintre exercițiile grupei, cu exercițiul care îl deține (derivat din `personal_records`, fără tabel nou) |
| 1 | `DELETE /api/workout-sessions/{id}` + recalculare PR | ✅ **Bug real (existent dinainte) reparat**: ștergerea unui set care deținea un PR ștergea PR-ul prin `ON DELETE CASCADE` fără recalculare → următorul set, oricât de slab, devenea „PR”. Acum PR-urile se recalculează din seturile rămase (`PersonalRecordService.recomputeRecords`). Validat prin mutation testing (fără recalculare, ambele teste pică) |
| 1 | **Etapa 1 completă (backend)** | ✅ 2026-12-03: 38 teste (unit + integrare pe DB real) + 36 verificări end-to-end cu curl pe aplicația pornită (2 useri, inclusiv autorizare cross-user). Rămâne pentru client: UI, timer-ul propriu-zis, notificări |
| 1 | Backend pregătit pentru sync (offline-first) | ✅ 2026-12-03. Migrare `V13` (`modified_at` + `updated_at` pe `exercises`/`routines`/`workout_sessions`, tabel `sync_tombstones`, unicitatea seturilor `DEFERRABLE`). ID-uri date de client (`SyncableEntity` + `Persistable`), `POST /api/sync/push` (per element, tranzacție proprie, last-write-wins), `GET /api/sync/pull?since=`. Ștergerile din REST lasă și ele tombstone. 7 teste de integrare (idempotență, LWW, renumerotare seturi, tombstone vs. editări vechi/noi, cursor incremental, ID-uri străine, exercițiu în uz) + mutation testing pe LWW și tombstone + 19 verificări e2e HTTP; regresia REST (36 verificări) curată. Bug evitat: `saveAndFlush` pe rutina managed din `PUT /api/routines/{id}` → `flush()` (regula din CLAUDE.md, critică acum cu ID-uri date de client) |
| 1 | Android SDK pe server | ✅ 2026-12-03: command-line tools în `~/android-sdk` (platforms 36 + 37.2, build-tools 37.0.0, platform-tools; Compose 1.13 cere compileSdk 37.x); fără emulator (VM fără KVM). Ecranele se verifică pe server prin randare JVM (Roborazzi), interacțiunea în emulatorul de pe laptopul Windows |
| 1 | Backend: STALE → retrimitere garantată la pull | ✅ 2026-12-03. `requestResend()` pe entitate/tombstone la STALE; 2 teste de integrare noi (validate prin mutation testing). 47 teste backend verzi |
| 1 | Client mobil — fundație (`mobile/`) | ✅ 2026-12-03. Gradle 9.9.3, Kotlin 2.5.0, AGP 9.5.3, Compose MP 1.13.0, compileSdk 37.2 / target 36 / min 26. Module `shared` (KMP: Android + iosArm64/iosSimulatorArm64) și `androidApp`. SQLDelight (`FitnessDatabase`: exerciții, rutine, sesiuni/seturi în grame, PR-uri, `outbox`, `sync_state`, profil; timestamp-uri în microsecunde ca la server), Ktor (`FitnessApi`, erori tipizate), `SyncEngine` (push outbox în loturi de 100 → pull incremental într-o tranzacție; LWW pe ambele părți; o modificare făcută cât push-ul e în zbor rămâne în outbox), `SyncCoordinator` (cereri comasate, stări Offline/Failed/UpToDate). Token: Android Keystore AES-GCM, iOS Keychain. UI: login/înregistrare + biblioteca de exerciții pe grupe (pull-to-refresh, banner offline). 8 teste host (SQLite in-memory + server mock), 2 validate prin mutation testing. APK debug se construiește; codul iOS compilează (klib) pe Linux. Debug: `http://10.0.2.2:8081` prin tunel SSH |
| 1 | Client mobil — ecrane Etapa 1 | ✅ 2026-12-03. 4 tab-uri (Antrenament, Istoric, Exerciții, Profil). **Rutine**: listă, editor (seturi/repetări/pauză per exercițiu, reordonare, superseturi „cu următorul”), ștergere. **Antrenament în curs**: pornit gol sau din rutină, seturi cu greutate/repetări/încălzire, editare/ștergere set (renumerotare), „data trecută”, sugestie de progresie, 1RM provizoriu, exerciții adăugate din picker (inclusiv exercițiu nou), terminare/renunțare. **Timer de odihnă**: pornește după set (în superset doar după ultimul membru), ±15 s, persistă la restart; alertă cu sunet/vibrație prin AlarmManager (Android; exactă cu permisiunea „Alarme și mementouri”, altfel aproximativă — UI-ul oferă permisiunea) și notificare locală (iOS). **Istoric** (durată, seturi, volum) + detaliu cu ștergere. **Exercițiu**: PR-uri de la server + istoric recent; căutare în bibliotecă. **Profil**: kg/lbs (cere conexiune), stare sync, ieșire din cont cu avertisment. DB local v2 (migrare `1.sqm`, verificată față de `databases/1.db`). 40 teste host + 1 test end-to-end (2 „telefoane” pe serverul real: rutină cu superset, seturi în lbs, ștergere set, PR calculat de server, ștergere propagată, unitate) — rulează cu `FITNESS_E2E_URL=http://localhost:8081` și creează un cont `e2e-…@example.invalid` de șters apoi. Neverificat încă vizual: UI-ul se testează în emulatorul de pe laptop |
| 2 | Nutriție + greutate corporală (backend + ecrane) | ✅ 2026-12-07. **Backend:** migrare `V14` (`foods` OFF+custom, `food_log_entries` cu copia valorilor, `body_weight_entries`, `nutrition_goals` cu dată de start), căutare OFF cu cache + fallback, ținte prin REST, sync pentru `food`/`food_entry`/`body_weight`. 18 teste noi (65 total; parsare OFF, client cu server mock, căutare cu cache/fallback/escaping LIKE, sync LWW/STALE/tombstone/autorizare cross-user/validare/ținte), 2 validate prin mutation testing. Bug prins de teste: `NutritionGoal` salvat înainte de a avea valorile → `persist` captura rândul cu 0 kcal (CHECK). **Mobil:** tab „Nutriție”: zi cu navigare, total vs. țintă (kcal + macro), 4 mese, căutare (recente, alimentele mele, OFF), cantitate în grame sau porții cu calcul live, alimente proprii (creare/editare/ștergere), ținte, greutate corporală cu grafic (1 lună/3 luni/1 an/tot, tap/drag pe grafic) și listă. DB local v3 (`2.sqm`, verificat față de `2.db`). Valori stocate exact (x100, greutate în grame), totaluri rotunjite o singură dată. 54 teste host (13 noi) + e2e nou pe serverul real (căutare OFF reală, zi logată pe un telefon → identică pe altul, kg/lbs exact, ștergere aliment propagată fără a atinge ziua). Neverificat încă vizual în emulator |
| 3 | Progres vizual (backend + ecrane) | ✅ 2026-12-07. **Backend:** migrare `V15` (`measurement_types` cu 14 predefinite + proprii, `body_measurements` `NUMERIC(8,4)`, `progress_photos` cu hash SHA-256 + mărime), sync pentru `measurement_type`/`measurement`/`photo` (LWW comun extras în `LastWriteWins`), `PUT`/`GET /api/photos/{id}/content` (verificare JPEG, limită 10 MB citită înainte de tranzacție, scriere atomică pe disc în `PHOTOS_DIR`, fișierul șters doar după commit-ul ștergerii). 6 teste noi (71 total), inclusiv parsarea JSON-ului exact trimis de telefon — **bug prins de e2e**: `boolean hasContent` pe record făcea push-ul să pice cu 400 când telefonul omitea câmpul (Jackson 3: `FAIL_ON_NULL_FOR_PRIMITIVES`); validat prin mutation testing. **Mobil:** DB local v4 (`3.sqm`, verificat față de `3.db`), tab „Progres” (înlocuiește „Istoric”, care e acum un ecran din el): heatmap tip GitHub (cât încape pe lățime, tap pe zi), serie curentă / cea mai lungă / zile în ultimele 30; măsurători (listă cu ultima valoare și diferența, introducere pe zi pentru toate tipurile, grafic per tip, tipuri proprii); poze (FileKit 0.17.1 pentru cameră/galerie și compresie: max 1600 px, JPEG 85, fără EXIF/GPS, miniaturi 480 px; grilă pe zile cu filtru de unghi, detaliu cu editare/ștergere, comparație a două poze alăturate). Graficul de greutate e acum componenta comună `TrendChart`. 71 teste host (17 noi; un mutant pe păstrarea upload-ului la pull, prins) + e2e nou pe serverul real (măsurători în inch exacte pe al doilea telefon, poza urcată de A descărcată identic de B, ștergeri propagate inclusiv fișierul local). Neverificat încă vizual în emulator (camera, mai ales) |
| 4 | Scanare AI a meselor + wearables (backend + ecrane) | ✅ 2026-12-07. **Backend:** `GET /api/meals/scan` (disponibil? câte au rămas azi) și `POST /api/meals/scan` (`image/jpeg`, max 5 MB) → alimente estimate cu grame și valori la 100 g, deja în limitele jurnalului (2 zecimale, plafonate, max 20). Claude vision prin SDK-ul oficial Java (`anthropic-java` 3.17.0), răspuns structurat pe schema `ScannedMeal`, efort `medium`, fallback pe server la refuz (`fallbacks: "default"`). Limită zilnică per cont (`meal_scan_usage`, V16, rezervare atomică — cereri paralele nu o depășesc; o scanare eșuată se restituie). 6 teste noi (77 total), limita validată prin mutation testing. Fără cheie: 503, verificat pe serverul real. **Mobil:** buton „Scanează masa” în căutarea de alimente → cameră/galerie → poza redimensionată (1600 px, fără EXIF/GPS) → listă de revizuire (bifă, corectare nume/grame/valori, masa) → intrări în jurnal într-o tranzacție. Health Connect (Android, `connect-client` 1.1.0) / HealthKit (iOS): conectare din Profil + ecran „Cum folosim datele” (cerut de Health Connect), calorii active arse + bilanț pe ziua din Nutriție, puls mediu/maxim și calorii în detaliul antrenamentului, ultimul puls în repaus în Progres. 7 teste host noi (78 total). APK + klib iOS se construiesc. Neverificat încă în emulator (camera, Health Connect); HealthKit cere capability + `NSHealthShareUsageDescription` în proiectul Xcode |
| — | Refresh tokens (backend + mobil) | ✅ 2026-12-07. Access token JWT de 15 min + refresh token opac (256 biți, în DB doar SHA-256), valabil 60 de zile de la ultima folosire, rotit la fiecare `POST /api/auth/refresh`. Refolosirea unui token deja rotit revocă toată sesiunea dispozitivului (furt), cu 60 s de grație pentru reîncercarea după un răspuns pierdut. `POST /api/auth/logout` revocă sesiunea dispozitivului. Migrare `V17`. Telefonul: la 401/403 reînnoiește o singură dată (cereri simultane împart reînnoirea) și repetă cererea; offline nu deloghează; tokenul vechi (format dinainte) merge până expiră. 6 teste backend (83 total) + 6 host (84 total), câte un mutant prins pe fiecare parte; flux verificat cu curl pe serverul real |
| — | Securitate înainte de expunerea publică (backend + mobil) | ✅ 2026-12-10. Motiv: fiecare cont poate cheltui bani (scanări AI) și disc (poze), iar login-ul nu avea limită. **Înregistrare doar pentru emailurile din `REGISTRATION_ALLOWLIST`** (`RegistrationPolicy`; gol = închis, `*` = deschis doar local/teste; 403 verificat înaintea existenței contului). **Limită la parole greșite** (`LoginThrottle`, fereastră glisantă în memorie): 5 / cont, 20 / adresă de client în 15 min → 429 cu `Retry-After`, chiar și cu parola corectă; succesul șterge contorul contului; telefoanele deja logate nu sunt afectate (refresh token). **Backend doar pe `127.0.0.1`** + adresa clientului din `X-Forwarded-For` de la proxy-ul local. Telefonul: mesaje dedicate pentru 403 la înregistrare și 429 la login (cu minutele de așteptat). 10 teste backend (93 total; inclusiv HTTP real cu `X-Forwarded-For`), 2 mutanți prinși; 3 host (87 total). Verificat pe serverul real: înregistrare străină → 403, a 6-a încercare → 429 `Retry-After: 900`, port inaccesibil din rețeaua locală. Firewall (`ufw`) evaluat și respins: cu Tailscale Funnel nu se deschide niciun port, iar serverul e al lui Marc. De setat manual: limită lunară de cheltuieli în consola Anthropic |
| — | API public prin Tailscale Funnel | ✅ 2026-12-10. `https://fitness.tail622837.ts.net`. Serverul e într-un tailnet străin (al lui Marc), routerul nu redirecționează 80/443, iar domeniile existente trec prin Cloudflare-ul altcuiva — deci: un al doilea Tailscale, în container (`tailscale/tailscale:v1.104.7`, rețeaua host, userspace, `--port=0`), logat în tailnet-ul lui Petru, cu Funnel → `127.0.0.1:8081`. Fără porturi deschise, fără domeniu, fără atingerea Caddy-ului sau a Tailscale-ului host-ului. Verificat: răspunde de pe internet cu certificat valid; `X-Forwarded-For` e adresa reală (antetul trimis de client e ignorat), deci limita de login pe client funcționează. Login-ul inițial: separat de containerboot (care renunță după 60 s) — vezi `ops/README.md` |
| 1 | Bibliotecă de exerciții cu animații (backend + mobil) | ✅ 2026-12-11. **Sursă: free-exercise-db** (public domain, 880 de exerciții, câte 2 poze start/final pentru fiecare). Respinse: ExerciseDB/AscendAPI și hasaneyldrm (GIF-urile sunt © Gym Visual, nu se pot folosi într-o aplicație publicată fără licență), RepDB (animațiile doar plătite), wger (imagini puține și inegale). **Backend:** `V18` (coloane de conținut pe `exercises` + grupa `neck`), `V19` generată de `ops/exercise-library/generate_migration.py` din commit-ul fixat (SHA-256 verificat): cele 10 exerciții din V3 își păstrează id-ul și numele și primesc conținutul, restul de 870 primesc id-uri deterministe (uuid5); `updated_at = now()` pe toate. Conținut read-only în JPA (`ExerciseContent`), în pull și în `GET /api/exercises` ca `content` (null la cele proprii; ignorat la push). Pozele (~110 MB, + miniaturi de 240 px generate cu Java) pe disc, servite public la `/api/exercise-media/**` cu `Cache-Control: public, max-age=30 zile`; restul API-ului cere în continuare token. Compresie gzip pe JSON (primul pull are ~1 MB). 3 teste noi (96 total; seed, pull + push care ignoră conținutul, media prin HTTP inclusiv path traversal). **Mobil:** DB local v5 (`4.sqm`, verificat față de `4.db`; resetează cursorul ca primul pull să aducă biblioteca întreagă — validat prin mutation testing), Coil 3.7.0 (cache pe disc; pozele exercițiilor din antrenament se descarcă la deschiderea lui, ca info-ul să meargă fără semnal în sală). Animație: cele 2 poze suprapuse, crossfade în buclă, pauză la atingere. Pagina exercițiului: animație, echipament/nivel/tip, mușchi principali/secundari, pași numerotați, apoi recorduri și istoric. În antrenament: numele exercițiului + ⓘ deschid o foaie de jos (antrenamentul și timer-ul rămân dedesubt), cu link spre recorduri și istoric. ⓘ și în editorul de rutine și în picker; listele au miniaturi și filtru pe echipament. 3 teste host noi (90 total). Limitări: pașii sunt în engleză (traducerea ar fi o migrare nouă), căutarea e pe numele englezești, variațiile nu sunt legate între ele. Pe server: imaginile descărcate, backend repornit, verificat local și prin adresa publică. Neverificat încă în emulator |
| — | Redesign UI/UX „Odyssey” (mobil) | ✅ 2026-12-11. Temă inspirată din „The Odyssey” (Nolan, 2026) — doar „inspirată”: fără materiale sau branding din film. **Fundamente:** temă doar întunecată (`Palette`: Abyss 0A0E14 → Plank 1A222C, text marmură E9EDF2, bronz C9A24A ca singur accent cald, egean 7FA3C4, semantice laur/ocru/sânge), spațiere 4/8/12/16/24/32/48, Inter (OFL) în 6 mărimi, raze 8/12/16/24, mișcări 150–300 ms. **Componente** (`Design.kt`): card cu linie fină (varianta „hero” cu bronz), butoane primar (cu stare de încărcare)/secundar/ghost, empty state cu titlu + acțiune, eroare cu „Încearcă din nou”, schelet cu shimmer în loc de spinner, haptice. **Logo:** coif corintic cu creastă, desen original generat de `ops/branding/` (iconiță adaptivă Android + monocromă, iconița iOS 1024, ImageVector în app), splash fără flash alb. **UX:** onboarding în 3 pagini (o singură dată per dispozitiv), login refăcut; ecranul principal pornește „următorul antrenament” (rutina de după ultima făcută, în ordinea listei; fără istoric, prima — schimbat 2026-12-16) dintr-un tap; în antrenament: progres pe serii, serii numerotate, **record** marcat live (1RM Epley peste toate antrenamentele anterioare) cu vibrație, timer de pauză cu inel; după „Termină” — rezumat (durată, serii, volum, recorduri, etapa atinsă). **„Drumul spre Itaca”**: 14 etape din Odiseea (Troia 1 → Itaca 250 de antrenamente terminate), traseu desenat în Progres și ecran dedicat. Bara de jos și tranzițiile între ecrane refăcute; toate cardurile din aplicație pe noul sistem; banner de sync cu „Reîncearcă”. 121 teste host (Journey + rotația rutinelor). Ecranele principale randate și verificate cu Robolectric (setup temporar, necomis) |
| 3 | Calendar de progres (mobil) | ✅ 2026-12-11, cerut în locul heatmap-ului tip GitHub. **Lună tip calendar de telefon** (luni–duminică, linie fină între săptămâni, azi în cerc de bronz, zilele viitoare estompate). Sub numărul fiecărei zile: **rutina făcută** (bronz; „Liber” pentru antrenament liber, „+1” dacă au fost mai multe) și **caloriile cu semaforul** zilei. **Semafor** (`NutritionVerdict`, pe ținta valabilă în ziua respectivă): verde = calorii în ±10% și proteine ≥ 90%; galben = ±20% și ≥ 70%; roșu = altfel; zi logată sub 50% din țintă = cerc gri „jurnal incomplet” (aproape sigur o zi nelogată complet, nu una proastă); fără țintă → doar caloriile; azi = cerc gol (ziua nu s-a terminat). **În Progres:** seria/recordul/ultimele 30 de zile deasupra, luna curentă glisabilă (și cu săgeți) spre lunile trecute, rezumat pe lună („6 antrenamente · 4 din 8 zile pe țintă”, azi nu se numără), legendă, „Tot calendarul”. **Calendar complet:** lunile una sub alta, derulare verticală ca în Calendarul de pe telefon, se deschide pe luna curentă, buton „Azi”; înapoi până la cele mai vechi date (minim 6 luni). **Tap pe zi** → foaie cu antrenamentele zilei (durată, serii, volum; tap → detaliu) și nutriția (verdict + explicație: „calorii cu 5% sub țintă · proteine 89% din țintă”, bare pentru proteine/carbohidrați/grăsimi). Date: o interogare nouă de totaluri pe zi (`selectDailyTotals`, aceeași rotunjire ca ziua din Nutriție; fără schimbare de schemă). 127 teste host (grilă, luni peste an, început de calendar, praguri de semafor, totaluri identice cu ziua). Verificat vizual prin randare Robolectric (temporară) |
| 2 | Ținte de nutriție din chestionar + AI (backend + mobil) | ✅ 2026-12-11. **Ideea:** „AI-ul interpretează, matematica decide”. **Backend:** `GET/POST /api/nutrition/goals/plan` (status / propunere; nu salvează nimic). `GoalPlanner` determinist: metabolism bazal Mifflin-St Jeor (sau Katch-McArdle când se știe % de grăsime), × mișcarea zilnică (1.2/1.35/1.5) + antrenamentele (~5 MET, net), apoi obiectivul: slăbire 0.25/0.5/0.75% din greutate pe săptămână (max 25% din întreținere), recompoziție −8%, menținere, masă +5/10/15% (max 500 kcal); niciodată sub metabolismul bazal sau 1500 (bărbați) / 1200 (femei) kcal — atunci planul spune că se oprește la prag. Proteine 2.2 g/kg la slăbire/recompoziție, 1.8 la menținere, 2.0 la masă, pe greutatea de referință (la % mare de grăsime: greutatea cu aceeași masă slabă la 15%/25%; fără %: plafon la IMC 27); grăsimi 0.6/0.8/1.2 g/kg după preferință (min 20% din calorii), restul carbohidrați; săptămâni până la greutatea țintă. **AI opțional** (`ClaudeGoalCoach`, structured output pe `CoachAdvice`, aceeași cheie, fallback pe server la refuz): doar dacă userul scrie o descriere; alege ce a lăsat deschis + proteinele (1.6–2.4 g/kg), scrie un rezumat, 3 sfaturi și un avertisment dacă ținta pare nesănătoasă; serverul validează (greutate țintă plauzibilă, texte tăiate), alegerile userului au prioritate. Limită 5/zi/cont (`goal_coach_usage`, V21; cererea eșuată nu se numără); fără cheie/limită atinsă → plan doar din formule, cu mesaj. 18 teste noi (133 total), 2 mutanți prinși (pragul de siguranță, restituirea cererii eșuate). **Mobil:** în „Ținte zilnice” card „Calculează-mi țintele” → 7 pași (obiectiv sau „Descriu eu, alege AI-ul” + descriere; sex/vârstă/înălțime/greutate — greutatea din ultima cântărire, înălțimea în inch pentru lbs; % grăsime pe intervale sau „Nu știu”; mișcare zilnică; antrenamente pe săptămână și durată — din ultimele 4 săptămâni; ritm cu kg/săptămână, doar la slăbire/masă, + greutate țintă; preferință de carbohidrați) → rezultat: kcal + macro în g și %, ce a înțeles AI-ul și sfaturi, „Cum am calculat”, ritm estimat și săptămâni până la țintă → „Aplică țintele”. Răspunsurile rămân pe telefon pentru precompletare (șterse la ieșirea din cont). 11 teste host noi (138 total). Randat cu Robolectric (temporar) |
| 1 | Antrenament inteligent + căutare în română (backend + mobil) | ✅ 2026-12-11. **Pauză dinamică:** în rutină pauza poate rămâne „Auto” (V20: `rest_seconds` NULL; cele 23 de rânduri cu vechiul implicit 90 s au devenit Auto, rutinele atinse ca să ajungă la pull). Pe telefon, `TrainingGuidance` clasifică exercițiul (forță/olimpic, compus cu bară, compus, izolare, mușchi mici, abdomen, pliometrie, stretching, cardio — din datele bibliotecii, la cele proprii din grupă) și calculează pauza după setul făcut: compuse grele 2:30 (≤5 rep. 3 min, ≤3 rep. 4 min), compuse 2 min, izolare 1:30, mușchi mici/abdomen 1 min, +30 s la picioare cu exerciții compuse, −30 s la ≥15 rep., încălzire max 1 min; o pauză fixă din rutină are prioritate. **Interval recomandat:** în info (pagină + foaia din antrenament) „3–5 serii × 5–8 repetări · pauză ~3 min”; pe cardul din antrenament „Serii: 2 din 3–4” (colorat când ești în interval); sub fiecare exercițiu din editorul de rutine; exercițiile noi din rutină pornesc de la recomandare. **Progresie (dublă, pe interval):** rutina are rep. min–max (V20 `target_reps_min`); se uită la ultimele 6 antrenamente: toate seriile la capătul de sus → crește greutatea (saltul după Epley, 1–max 10%, doar unul dacă o încercare mai grea a eșuat recent; dacă saltul tocmai a eșuat → „adaugă repetări” la greutatea mai mică); 2 antrenamente fără record de repetări la aceeași greutate → platou, încă o repetare explicit; 4 → deload ~10% spre capătul de sus; altfel +1 rep. la cea mai slabă serie. Exercițiile adăugate liber folosesc intervalul recomandat. Reguli identice pe server și telefon (18 cazuri comune). **Căutare în română:** fiecare cuvânt trebuie să se potrivească în nume, grupă, mușchi sau echipament (cheie engleză + traducere) sau, prin dicționar, în cuvântul englezesc („genuflexiuni” → squat, „împins” → press, „îndreptări” → deadlift, „fandări”, „flotări”, „bară”, „gantere”, „inclinat”…); fără diacritice, cuvintele mici ignorate, prefixele merg în timp ce tastezi. 115 teste backend (18 progresie + integrare), 113 host (progresie, ghidaj, căutare, migrarea v5→v6); mutant pe pragul de platou prins. Pe telefoanele cu build-ul anterior, pull-ul rutinelor cu pauză Auto pică până la actualizare |

---

## 11. Status final

Backend-ul Etapei 1 (auth + workout tracking) e complet și verificat pe serverul de hosting (2026-12-03). Următorul pas: clientul mobil pentru Etapa 1 (KMP, offline-first, dezvoltat în emulatorul Android pe Windows, iOS ca țintă) — începând cu pregătirea backend-ului pentru sync. Etapa 2 (nutriție) vine după, livrată împreună cu ecranele ei.
