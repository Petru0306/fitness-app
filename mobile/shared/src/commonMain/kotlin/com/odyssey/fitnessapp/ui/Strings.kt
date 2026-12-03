package com.odyssey.fitnessapp.ui

/**
 * All user-facing text, in one place (Romanian). Moving to Compose resources for multiple
 * languages later only touches this file and its call sites.
 */
object Strings {
    const val appName = "Fitness"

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

    const val exercises = "Exerciții"
    const val custom = "Personalizat"
    const val signOut = "Ieși din cont"
    const val sync = "Sincronizează"
    const val syncing = "Se sincronizează…"
    const val offline = "Offline — afișez datele salvate pe telefon."
    const val syncFailed = "Sincronizarea a eșuat."
    const val emptyLibrary = "Încă nu există exerciții pe telefon. Trage în jos pentru sincronizare."

    fun rejectedChanges(count: Int) =
        if (count == 1) "O modificare a fost refuzată de server." else "$count modificări au fost refuzate de server."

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
}
