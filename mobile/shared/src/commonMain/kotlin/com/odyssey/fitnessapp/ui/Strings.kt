package com.odyssey.fitnessapp.ui

import com.odyssey.fitnessapp.data.repository.RecordType
import com.odyssey.fitnessapp.domain.SuggestionType

/**
 * All user-facing text, in one place (Romanian). Moving to Compose resources for multiple
 * languages later only touches this file and its call sites.
 */
object Strings {
    const val appName = "Fitness"

    // Auth
    const val email = "Email"
    const val password = "Parolă"
    const val signIn = "Intră în cont"
    const val register = "Creează cont"
    const val switchToRegister = "Nu ai cont? Creează unul"
    const val switchToSignIn = "Ai deja cont? Intră în cont"
    const val sessionExpired = "Sesiunea a expirat. Intră din nou în cont — datele de pe telefon sunt păstrate."
    const val errorEmailRequired = "Introdu adresa de email."
    const val errorPasswordTooShort = "Parola trebuie să aibă cel puțin 8 caractere."
    const val errorInvalidCredentials = "Email sau parolă greșită."
    const val errorEmailTaken = "Există deja un cont cu acest email."
    const val errorInvalidInput = "Datele introduse nu sunt valide."
    const val errorOffline = "Nu există conexiune la server. Încearcă din nou."
    const val errorServer = "Serverul a întâmpinat o problemă. Încearcă mai târziu."

    // Tabs
    const val tabWorkout = "Antrenament"
    const val tabHistory = "Istoric"
    const val tabExercises = "Exerciții"
    const val tabProfile = "Profil"

    // Common
    const val back = "Înapoi"
    const val save = "Salvează"
    const val cancel = "Anulează"
    const val delete = "Șterge"
    const val edit = "Editează"
    const val add = "Adaugă"
    const val close = "Închide"
    const val moveUp = "Mută în sus"
    const val moveDown = "Mută în jos"
    const val sets = "Seturi"
    const val reps = "Rep."
    const val rest = "Pauză (s)"
    const val warmup = "Încălzire"
    const val warmupShort = "Î"

    // Sync
    const val sync = "Sincronizează"
    const val syncing = "Se sincronizează…"
    const val offline = "Offline — afișez datele salvate pe telefon."
    const val syncFailed = "Sincronizarea a eșuat."
    const val upToDate = "Totul e sincronizat."
    fun pendingChanges(count: Long) =
        if (count == 1L) "O modificare așteaptă sincronizarea." else "$count modificări așteaptă sincronizarea."
    fun rejectedChanges(count: Int) =
        if (count == 1) "O modificare a fost refuzată de server." else "$count modificări au fost refuzate de server."

    // Exercise library
    const val exercises = "Exerciții"
    const val custom = "Personalizat"
    const val emptyLibrary = "Încă nu există exerciții pe telefon. Trage în jos pentru sincronizare."
    const val search = "Caută exercițiu"
    const val newExercise = "Exercițiu nou"
    const val exerciseName = "Nume"
    const val muscleGroup = "Grupă musculară"
    const val noResults = "Niciun exercițiu găsit."
    const val chooseExercise = "Alege exercițiul"
    const val records = "Recorduri personale"
    const val noRecords = "Încă nu ai recorduri. Apar după ce sincronizezi un antrenament cu acest exercițiu."
    const val recentHistory = "Istoric recent"
    const val noExerciseHistory = "Nu ai făcut încă acest exercițiu."

    fun recordLabel(type: RecordType) = when (type) {
        RecordType.MAX_WEIGHT -> "Greutate maximă"
        RecordType.ESTIMATED_1RM -> "1RM estimat"
        RecordType.MAX_SET_VOLUME -> "Volum maxim pe set"
    }

    // Workout home + routines
    const val startEmptyWorkout = "Începe un antrenament gol"
    const val routines = "Rutine"
    const val newRoutine = "Rutină nouă"
    const val noRoutines = "Nu ai rutine. Creează una (ex.: Push, Pull, Legs) ca s-o pornești cu un tap."
    const val start = "Începe"
    const val workoutInProgress = "Antrenament în curs"
    const val resume = "Continuă"
    const val editRoutine = "Editează rutina"
    const val routineName = "Numele rutinei"
    const val addExercise = "Adaugă exercițiu"
    const val supersetWithNext = "Superset cu următorul"
    const val superset = "Superset"
    const val deleteRoutineTitle = "Ștergi rutina?"
    const val deleteRoutineText = "Antrenamentele făcute cu ea rămân în istoric."
    const val errorRoutineName = "Dă-i un nume rutinei."
    const val errorRoutineNameLong = "Numele e prea lung (maxim 255 de caractere)."
    const val errorRoutineEmpty = "Adaugă cel puțin un exercițiu."
    const val errorRoutineTooMany = "O rutină poate avea cel mult 100 de exerciții."
    const val errorRoutineTarget = "Verifică valorile: seturi 1–100, repetări 1–1000, pauză 0–3600 s."
    fun exerciseCount(n: Int) = if (n == 1) "1 exercițiu" else "$n exerciții"

    // Active workout
    const val finish = "Termină"
    const val discardWorkout = "Renunță la antrenament"
    const val discardTitle = "Renunți la antrenament?"
    const val discardText = "Seturile înregistrate în acest antrenament se pierd."
    const val finishEmptyTitle = "Antrenamentul nu are seturi"
    const val finishEmptyText = "Nu ai înregistrat niciun set, așa că antrenamentul nu va fi salvat."
    const val logSet = "Adaugă set"
    const val lastTime = "Data trecută"
    const val firstTime = "Prima dată — alege o greutate cu care faci curat repetările."
    const val removeExercise = "Scoate exercițiul"
    const val editSet = "Editează setul"
    const val weightInvalid = "Greutate invalidă (maxim 2 zecimale, până la 1000 kg)."
    const val repsInvalid = "Repetări între 1 și 1000."
    const val restTimer = "Pauză"
    const val skip = "Sari peste"
    const val alarmPermissionHint = "Ca alerta de final de pauză să vină la timp cu ecranul stins, permite „Alarme și mementouri”."
    const val allow = "Permite"
    const val emptyWorkout = "Adaugă primul exercițiu ca să începi."
    fun target(sets: Int, reps: Int) = "Țintă: $sets × $reps"
    fun restLabel(seconds: Int) = "pauză ${formatSeconds(seconds)}"

    fun suggestion(type: SuggestionType) = when (type) {
        SuggestionType.NO_HISTORY -> "Prima dată"
        SuggestionType.INCREASE_WEIGHT -> "Crește greutatea"
        SuggestionType.INCREASE_REPS -> "Mai fă o repetare"
        SuggestionType.HOLD_WEIGHT -> "Aceeași greutate, mai multe repetări"
    }

    // History
    const val history = "Istoric"
    const val noHistory = "Antrenamentele terminate apar aici."
    const val freeWorkout = "Antrenament liber"
    const val deleteWorkoutTitle = "Ștergi antrenamentul?"
    const val deleteWorkoutText = "Seturile lui dispar din istoric și din recorduri, pe toate dispozitivele."
    const val volume = "Volum"
    const val duration = "Durată"
    fun workingSets(n: Long) = if (n == 1L) "1 set" else "$n seturi"

    // Profile
    const val profile = "Profil"
    const val weightUnit = "Unitate de greutate"
    const val weightUnitNeedsConnection = "Schimbarea unității cere conexiune la server."
    const val signOut = "Ieși din cont"
    const val signOutPendingTitle = "Ai modificări nesincronizate"
    const val signOutPendingText = "Dacă ieși acum, ele rămân pe telefon și se sincronizează când intri din nou cu același cont. Dacă intri cu alt cont, se pierd."
    const val signOutAnyway = "Ieși oricum"

    private val muscleGroupNames = mapOf(
        "chest" to "Piept",
        "back" to "Spate",
        "shoulders" to "Umeri",
        "legs" to "Picioare",
        "biceps" to "Biceps",
        "triceps" to "Triceps",
        "core" to "Abdomen",
        "glutes" to "Fesieri",
        "calves" to "Gambe",
        "forearms" to "Antebrațe",
    )

    /** Muscle groups come from the server by their English key. */
    fun muscleGroup(key: String): String =
        muscleGroupNames[key] ?: key.replaceFirstChar { it.uppercase() }

    /** 90 -> "1:30", 45 -> "0:45" */
    fun formatSeconds(seconds: Int): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
