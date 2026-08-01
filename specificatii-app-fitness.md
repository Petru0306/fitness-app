# Specificații — Aplicație Fitness & Nutrition Tracking

## 1. Rezumat

Aplicație mobilă (Android/iOS) pentru urmărirea antrenamentelor (în stilul Strong, cu focus pe progressive overload), a nutriției, și a progresului fizic general. Backend Spring Boot + PostgreSQL, posibil hostat pe infrastructura proprie (similar cu setup-ul de la RAL).

---

## 2. Stack tehnic

| Componentă | Decizie |
|---|---|
| Backend | Java 21 + Spring Boot + PostgreSQL |
| Mobile client | **⚠️ Decizie deschisă** — vezi secțiunea 7 |
| Hosting | De decis: VM propriu (ca la RAL) vs cloud (ex: Hetzner, Railway, Fly.io) |
| Autentificare | JWT / OAuth2 (presupunere — de confirmat) |
| Sincronizare | Necesară cont de user + API remote (nu doar local storage, fiindcă vrei grafice de evoluție pe termen lung) |

---

## 3. Modul: Workout Tracking

**Confirmate:**
- [x] Bibliotecă de exerciții personalizabilă (adaugi exerciții proprii pe lângă cele predefinite)
- [x] Template-uri/rutine reutilizabile (ex: Push/Pull/Legs, Upper/Lower, salvate și reordonabile)
- [x] Timer de odihnă între seturi (cu notificare/vibrație la final)
- [x] Sugestii automate de progressive overload (algoritm simplu: dacă ai atins target-ul de reps la toate seturile ultima dată, sugerează +2.5kg sau +1 rep)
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
- [x] Calendar/streak cu zilele de sală (heatmap tip GitHub contributions)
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

---

## 8. Hosting — DECIS

Laptop dedicat exclusiv ca server (nu cel de facultate), ținut mereu pornit. Fără conflict de utilizare. Networking-ul (acces remote la nevoie, port-uri deschise pentru API) se configurează când ajungem la etapa de deployment.

---

## 9. Bază de date alimente — de finalizat

Nu ai încă alese Open Food Facts vs USDA. Notă rapidă pentru decizie ulterioară:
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
| 1 | **Etapa 1 completă** (auth, schema, entități, service-uri, toate endpoint-urile REST) | ✅ Toate cele 3 batch-uri de endpoint-uri confirmate pe DB real, cu 6 bug-uri reale găsite și reparate prin testare end-to-end (nu doar compilare), plus gap de autorizare pe vizibilitate exerciții corectat |
| 2 | Nutriție | Neînceput |
| 3 | Progres vizual | Neînceput |
| 4 | AI photo scan + wearables | Neînceput |

---

## 11. Status final

Toate deciziile majore sunt confirmate. Următorul pas: schema bazei de date (Etapa 1 — auth + workout tracking) și structura de bază a proiectului (Spring Boot backend + Kotlin Multiplatform client).