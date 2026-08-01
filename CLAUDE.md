# CLAUDE.md

## Proiect

Aplicație de fitness tracking (workout + nutriție + progres), în stilul Strong dar completă. Backend Spring Boot, client mobil Kotlin Multiplatform, hostat pe server propriu.

## Stack

- Backend: Java 21, Spring Boot, PostgreSQL, Flyway pentru migrări (necesită explicit `spring-boot-starter-flyway`, auto-configurarea Flyway nu mai vine din `flyway-core` singur — modularizare Spring Boot 4.x)
- Client mobil: Kotlin Multiplatform + Compose Multiplatform (Android + iOS din același codebase)
- Hosting: server propriu (laptop dedicat, always-on)

## ⚠️ Mediu local (Windows)

- Postgres pentru acest proiect rulează în Docker pe **portul 5433**, NU 5432 — 5432 e ocupat de o instanță Postgres nativă (serviciu Windows, `postgresql-x64-17`) folosită de alt proiect (`glink`). Verifică `.env`/`docker-compose.yml` dacă apar erori de conexiune sau tabele lipsă.

## Convenții

- Toate greutățile se salvează intern în **kg**; conversia la lbs se face doar la afișare, pe baza preferinței utilizatorului (`users.weight_unit_pref`)
- Exercițiile predefinite nu au owner (`exercises.created_by_user_id` = NULL); cele custom au owner
- Migrările Flyway: numerotare secvențială `V{n}__{descriere}.sql`, niciodată editate după ce au fost aplicate — orice schimbare e o migrare nouă
- Cod de producție de la prima linie — fără shortcut-uri sau cod de prototip
- **Niciodată `repository.save()`/`saveAndFlush()` pe o entitate deja managed (fetch-uită în aceeași tranzacție) după ce i-ai mutat o colecție `cascade=ALL`, dacă ai nevoie de id-ul generat al copilului nou imediat** — `save()` pe o entitate non-nouă apelează `merge()`, iar `merge()` creează o copie internă separată pentru orice element nou/tranzient din colecție (referința ta locală rămâne cu id `null` pentru totdeauna). Folosește `entityManager.flush()` direct — declanșează `PERSIST` normal pe colecția deja dirty, care atașează chiar obiectul tău, nu o copie

## Ordine de construcție (dependințe tehnice, nu MVP)

1. Auth + schema users → workout tracking (exerciții, rutine, seturi, 1RM, PR-uri)
2. Nutriție (bază de date alimente + logare mese + target calorii/macro)
3. Progres vizual (poze, măsurători, calendar/streak)
4. AI photo scan mese + integrare wearables

## Status curent

**Etapa 1 (auth + workout tracking) — COMPLETĂ.** Schema (8 tabele), toate entitățile, `PersonalRecordService`, toate endpoint-urile REST (exerciții, rutine, sesiuni, seturi, personal records) — confirmate pe DB real, cu teste de integrare. Următorul pas: Etapa 2 (nutriție), sau discuție despre client mobil Kotlin Multiplatform.

Vezi tabelul de status din specificațiile complete pentru detalii pe fiecare piesă.

## Referință completă

Pentru context complet (trade-off-uri de design, opțiuni discutate, roadmap detaliat): @specificatii-app-fitness.md