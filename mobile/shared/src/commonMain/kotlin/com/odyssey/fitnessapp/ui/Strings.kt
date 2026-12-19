package com.odyssey.fitnessapp.ui

import com.odyssey.fitnessapp.domain.TaleObject
import com.odyssey.fitnessapp.domain.TaleAct
import com.odyssey.fitnessapp.domain.Tale
import com.odyssey.fitnessapp.data.repository.RecordType
import com.odyssey.fitnessapp.domain.BodyArea
import com.odyssey.fitnessapp.domain.DayPart
import com.odyssey.fitnessapp.domain.Experience
import com.odyssey.fitnessapp.domain.GymType
import com.odyssey.fitnessapp.domain.Meal
import com.odyssey.fitnessapp.domain.PlannedExercise
import com.odyssey.fitnessapp.domain.Recommendation
import com.odyssey.fitnessapp.domain.Rir
import com.odyssey.fitnessapp.domain.SetupStep
import com.odyssey.fitnessapp.domain.Suggestion
import com.odyssey.fitnessapp.domain.SuggestionType
import com.odyssey.fitnessapp.domain.TrainingFocus
import com.odyssey.fitnessapp.domain.TrainingProfile

/**
 * All user-facing text, in one place (Romanian). Moving to Compose resources for multiple
 * languages later only touches this file and its call sites.
 */
object Strings {
    const val appName = "Odyssey"
    const val tagline = "Fiecare antrenament e o etapă din drumul spre casă."

    // Common states
    const val somethingWentWrong = "Ceva n-a mers"
    const val retry = "Încearcă din nou"

    // Onboarding (shown once, before signing in)
    const val next = "Mai departe"
    const val beginJourney = "Pornește la drum"
    fun onboardingPage(page: Int, total: Int) = "Pagina $page din $total"
    const val onboardingTrainTitle = "Antrenează-te cu un plan"
    const val onboardingTrainText =
        "Rutine, serii, pauze care se adaptează exercițiului și sugestii de progres calculate din ultimele tale antrenamente. Merge și fără semnal în sală."
    const val onboardingFuelTitle = "Hrănește drumul"
    const val onboardingFuelText =
        "Calorii și macronutrienți, alimente căutate sau scanate dintr-o poză, greutatea și măsurătorile tale în timp."
    const val onboardingVoyageTitle = "Drumul spre Itaca"
    const val onboardingVoyageText =
        "Fiecare antrenament terminat te duce mai departe pe drumul lui Ulise: de la Troia, prin Ciclop și Sirene, până acasă."

    // Home
    fun greeting(part: DayPart) = when (part) {
        DayPart.DAWN -> "Bună dimineața"
        DayPart.DAY -> "Bună ziua"
        DayPart.DUSK, DayPart.NIGHT -> "Bună seara"
    }

    /** A Homeric epithet for the hour, above the greeting. */
    fun dayEpithet(part: DayPart) = when (part) {
        DayPart.DAWN -> "Zori cu degete trandafirii"
        DayPart.DAY -> "Soarele e sus pe cer"
        DayPart.DUSK -> "Umbrele se lungesc pe drumuri"
        DayPart.NIGHT -> "Noapte pe marea ca vinul"
    }

    // Cantos: every finished workout is one.
    const val moreOptions = "Mai multe opțiuni"
    const val canto = "Cântul"
    fun cantoAwaits(roman: String) = "Cântul $roman te așteaptă"
    const val raiseAnchor = "Ridică ancora"
    const val constellation = "Constelația ta"
    fun weeksUnit(n: Int) = if (n == 1) "săptămână" else "săptămâni"
    const val constellationHint = "Fiecare săptămână cu antrenament aprinde o stea."
    /** The card's note: short enough for two lines in half a 360dp screen. */
    const val constellationNote = "O stea pe săptămână cu antrenament"

    /** Closing lines of a canto (our own words, in the spirit of the poem — not a translation). */
    val cantoVerses = listOf(
        "Vâslele au bătut marea cenușie, iar corabia a mers mai departe.",
        "Vântul a umflat pânza, iar drumul spre casă s-a scurtat.",
        "Cine rabdă ca Ulise ajunge acasă.",
        "Bronzul s-a încălzit în mâini. Mâine va fi mai ușor.",
        "Încă o insulă a rămas în urmă, la orizont.",
        "Zeii au văzut. Tovarășii vor povesti.",
        "Marea a fost grea azi. Tu ai fost mai greu de oprit.",
        "Legat de catarg, ai trecut de cântecul care te chema să renunți.",
        "Corabia e trasă la mal. Odihna e câștigată.",
        "Fiecare serie, o vâslă. Fiecare vâslă, o milă spre Itaca.",
    )
    const val nextStage = "Următorul antrenament"
    const val quickStart = "Antrenament liber"
    fun routineShape(exercises: Int, sets: Int) = "${plural(exercises, "exercițiu", "exerciții")} · ${plural(sets, "serie", "serii")}"
    fun lastDone(daysAgo: Long?) = when (daysAgo) {
        null -> "Încă nefăcută"
        0L -> "Făcută azi"
        1L -> "Făcută ieri"
        else -> "Făcută acum $daysAgo zile"
    }
    const val noRoutinesTitle = "Pregătește-ți corabia"
    const val createFirstRoutine = "Creează prima rutină"

    // Journey
    const val journey = "Călătoria"
    const val journeyTitle = "Drumul spre Itaca"
    fun journeyRemaining(remaining: Int, next: String) = "Încă ${plural(remaining, "antrenament", "antrenamente")} până la $next"
    const val journeyNotStarted = "Primul antrenament terminat te scoate din Troia."
    const val journeyHome = "Ai ajuns acasă. Odiseea e a ta."
    fun journeyWorkouts(n: Int) = plural(n, "antrenament terminat", "antrenamente terminate")
    fun stageAt(workouts: Int) = "la ${plural(workouts, "antrenament", "antrenamente")}"
    const val stageReached = "Ai ajuns la"
    const val youAreHere = "Ești aici"

    fun stageName(key: String) = when (key) {
        "troy" -> "Troia"
        "cicones" -> "Ciconii"
        "lotus" -> "Lotofagii"
        "cyclops" -> "Ciclopul"
        "aeolus" -> "Insula lui Eol"
        "laestrygonians" -> "Lestrigonii"
        "circe" -> "Circe"
        "underworld" -> "Infernul"
        "sirens" -> "Sirenele"
        "scylla" -> "Scila și Caribda"
        "helios" -> "Insula lui Helios"
        "calypso" -> "Calipso"
        "phaeacians" -> "Feacii"
        "ithaca" -> "Itaca"
        else -> key
    }

    fun stageText(key: String) = when (key) {
        "troy" -> "Războiul s-a terminat. Drumul spre casă începe cu primul pas."
        "cicones" -> "Prima luptă pe drumul de întoarcere. Ai trecut de ea."
        "lotus" -> "Cine gustă lotusul uită de casă. Tu n-ai uitat de sală."
        "cyclops" -> "Polifem a căzut prin minte, nu doar prin forță. Antrenează-te cu cap."
        "aeolus" -> "Vânturile sunt închise în burduf. Nu lăsa o săptămână proastă să le scape."
        "laestrygonians" -> "Uriașii au scufundat flota. Corabia ta a scăpat."
        "circe" -> "Un an pe insula vrăjitoarei — o lecție despre răbdare."
        "underworld" -> "Ai coborât printre umbre și te-ai întors mai puternic."
        "sirens" -> "Legat de catarg, auzi cântecul scuzelor și treci mai departe."
        "scylla" -> "Între două pericole, alegi drumul și nu te oprești."
        "helios" -> "Disciplina se vede când ești flămând și obosit."
        "calypso" -> "Șapte ani de confort pe insulă. Tu ai ales să pleci."
        "phaeacians" -> "Ultimul port. Itaca se vede la orizont."
        "ithaca" -> "Acasă. Douăzeci de ani de drum, iar arcul se întinde doar pentru tine."
        else -> ""
    }

    // Workout summary
    const val workoutDone = "Etapă încheiată"
    const val done = "Gata"
    const val restOver = "Pauza s-a terminat"
    fun workoutProgress(started: Int, total: Int) = "$started din ${plural(total, "exercițiu", "exerciții")} începute"
    const val workingSetsLabel = "Serii"
    const val newRecords = "Recorduri noi"
    const val record = "Record"

    /** Glory: the name a record gets in the workout and the summary. */
    const val kleos = "Kleos"
    fun newKleos(n: Int) = if (n == 1) "Un nou kleos" else "$n noi kleos"
    const val kleosMeaning = "kleos = gloria eroului: un record nou"
    const val backToPort = "Înapoi în port"
    const val clepsydra = "Clepsidra"
    fun recordLine(weight: String, reps: Int, estimate: String) = "$weight × $reps · 1RM ≈ $estimate"
    fun recordGain(previous: String) = "înainte: $previous"
    const val noHistoryTitle = "Jurnalul de bord e gol"
    const val noMeasurementsTitle = "Nicio măsurătoare încă"
    const val noPhotosTitle = "Niciun portret încă"
    const val noBodyWeightTitle = "Nicio cântărire încă"
    const val noRecordsYet = "Fără recorduri azi — fiecare serie construiește următorul."


    // Auth
    const val email = "Email"
    const val password = "Parolă"
    const val showPassword = "Arată parola"
    const val hidePassword = "Ascunde parola"
    const val signIn = "Intră în cont"
    const val register = "Creează cont"
    const val switchToRegister = "Nu ai cont? Creează unul"
    const val switchToSignIn = "Ai deja cont? Intră în cont"
    const val sessionExpired = "Sesiunea a expirat. Intră din nou în cont — datele de pe telefon sunt păstrate."
    const val errorEmailRequired = "Introdu adresa de email."
    const val errorPasswordTooShort = "Parola trebuie să aibă cel puțin 8 caractere."
    const val errorInvalidCredentials = "Email sau parolă greșită."
    const val errorEmailTaken = "Există deja un cont cu acest email."
    const val errorRegistrationClosed = "Crearea de conturi nu e deschisă pentru acest email."
    fun errorTooManyAttempts(retryAfterSeconds: Long?): String {
        val minutes = retryAfterSeconds?.let { (it + 59) / 60 }
        return if (minutes == null) "Prea multe încercări greșite. Încearcă din nou mai târziu."
        else "Prea multe încercări greșite. Încearcă din nou peste $minutes min."
    }
    const val errorInvalidInput = "Datele introduse nu sunt valide."
    const val errorOffline = "Nu există conexiune la server. Încearcă din nou."
    const val errorServer = "Serverul a întâmpinat o problemă. Încearcă mai târziu."

    // Tabs
    const val tabWorkout = "Antrenament"
    const val tabNutrition = "Nutriție"
    const val tabProgress = "Progres"
    const val tabExercises = "Exerciții"
    const val tabProfile = "Profil"

    // Common
    const val back = "Înapoi"
    const val save = "Salvează"
    const val cancel = "Anulează"
    const val delete = "Șterge"
    /** The undo bar after a one-tap deletion; its action is [cancel]. */
    fun undoDeleted(name: String) = "Ai șters $name"
    fun undoDeletedSet(weight: String, reps: Int) = "Ai șters seria $weight × $reps"
    fun undoRemovedExercise(name: String) = "Ai scos $name"
    const val edit = "Editează"
    const val add = "Adaugă"
    const val close = "Închide"
    const val moveUp = "Mută în sus"
    const val moveDown = "Mută în jos"
    // "Serie / serii" everywhere in the UI — never "set / seturi" (one word for one thing).
    const val sets = "Serii"
    const val reps = "Rep."
    // Short enough to stay on one line in a quarter of the row (longer ones wrapped and made the fields uneven).
    const val rest = "Pauză"
    const val auto = "Auto"
    const val warmup = "Încălzire"
    const val warmupSet = "Serie de încălzire"
    // Spoken names of the set inputs, whose visible captions are the short "kg" / "Rep.".
    fun weightField(unit: String) = "Greutate în $unit"
    const val repsField = "Repetări"
    const val warmupHint = "Serie de încălzire: nu se numără la serii și recorduri."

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
    const val clearSearch = "Șterge căutarea"
    const val newExercise = "Exercițiu nou"
    const val exerciseName = "Nume"
    const val muscleGroup = "Grupă musculară"
    const val noResults = "Niciun exercițiu găsit."
    const val noResultsTitle = "Niciun exercițiu găsit"
    fun noResultsForQuery(query: String) = "Nimic pentru „${query.trim()}”. Verifică scrierea sau încearcă un cuvânt mai scurt."
    const val noResultsFiltered = "Niciun exercițiu nu se potrivește cu filtrele alese."
    const val clearFilters = "Șterge filtrele"
    fun createNamed(name: String) = "Creează „${name.trim()}”"
    fun exerciseCount(n: Int) = plural(n, "exercițiu", "exerciții")
    const val allMuscleGroups = "Toate"
    const val chooseMuscleGroup = "Alege grupa"
    const val equipmentFilter = "Echipament"
    fun equipmentFilterLabel(selected: String?) = "Echipament: ${selected ?: allEquipment}"
    const val pickExerciseAction = "Alege"
    const val openExerciseAction = "Deschide"
    const val chooseExercise = "Alege exercițiul"
    const val records = "Recorduri personale"
    const val noRecords = "Încă nu ai recorduri. Apar după ce sincronizezi un antrenament cu acest exercițiu."
    const val recentHistory = "Istoric recent"
    const val noExerciseHistory = "Nu ai făcut încă acest exercițiu."

    fun recordLabel(type: RecordType) = when (type) {
        RecordType.MAX_WEIGHT -> "Greutate maximă"
        RecordType.ESTIMATED_1RM -> "1RM estimat"
        RecordType.MAX_SET_VOLUME -> "Volum maxim pe serie"
    }

    // Splits
    const val splits = "Split-uri"
    const val splitsIntro = "Un split îți împarte săptămâna pe antrenamente. Le faci pe rând, în ordine, în orice zi poți."
    const val recommendedForYou = "Recomandat pentru tine"
    const val mySplits = "Ale tale"
    const val newSplit = "Split nou"
    const val noOwnSplits = "Niciunul încă. Alege unul gata făcut sau pornește unul de la zero."
    const val readySplits = "Gata făcute"
    const val activeSplit = "Activ"
    const val splitNameLabel = "Numele splitului"
    const val manageSplit = "Modifică"
    const val chooseSplit = "Alege un split"
    const val chooseSplitHint = "Antrenamentele săptămânii, puse în ordine"
    fun chooseRecommended(name: String) = "Recomandat pentru tine: $name"
    const val changeSplit = "Schimbă splitul sau fă altul"
    const val seeSplit = "Vezi splitul"
    const val firstSplitText = "După răspunsurile tale, ți se potrivește un split gata făcut. Îl poți schimba oricând."
    const val buildMyOwn = "Fac eu o rutină"
    const val freeRoutines = "Rutine libere"
    const val useSplit = "Folosește splitul"
    const val splitCopyNote = "Primești o copie a ta: exercițiile, seriile și ordinea le poți schimba oricând. Rutinele tale de acum rămân."
    const val splitDoesNotFit = "Cu echipamentul bifat în profil, splitul ăsta rămâne cu prea puține exerciții sau fără ridicările de bază."
    const val activeSplitNote = "Splitul activ. Următorul antrenament vine din el, în ordinea de mai jos."
    const val inactiveSplitNote = "Nu e activ. Dacă îl activezi, următorul antrenament vine din el."
    const val emptySplitNote = "Adaugă rutinele în ordinea în care vrei să le faci."
    const val activateSplit = "Activează splitul"
    const val stopSplit = "Oprește splitul"
    const val renameSplit = "Redenumește"
    const val splitDaysTitle = "Zile"
    const val addDay = "Adaugă o zi"
    const val removeFromSplit = "Scoate din split"
    const val deleteSplitTitle = "Ștergi splitul?"
    const val deleteSplitText = "Antrenamentele făcute rămân în istoric."
    fun deleteSplitRoutines(days: Int) = "Șterge și ${if (days == 1) "rutina lui" else "cele $days rutine ale lui"}"
    fun splitDay(number: Int) = "Ziua $number"
    fun splitDayOf(number: Int, total: Int) = "Ziua $number din $total"
    fun splitDays(days: Int) = if (days == 0) "Fără zile" else plural(days, "zi", "zile")
    fun splitSkipped(count: Int) = if (count == 1) "Un exercițiu lipsește: n-ai echipamentul pentru el."
        else "Lipsesc $count exerciții: n-ai echipamentul pentru ele."
    fun setsByReps(e: PlannedExercise) =
        "${e.sets} × ${range(e.repsMin, e.repsMax)}" + if (e.heldSeconds) "\u00A0s" else ""

    /** Names of the ready-made splits; also the name the user's copy gets. */
    fun splitName(key: String) = when (key) {
        "full_body_2" -> "Full Body A/B"
        "full_body_3" -> "Full Body A/B/C"
        "upper_lower" -> "Upper / Lower"
        "upper_lower_ppl" -> "Upper / Lower + PPL"
        "push_pull_legs" -> "Push / Pull / Legs"
        "strength_3", "strength_4" -> "Forță"
        "bro_split" -> "Bro Split"
        else -> humanize(key)
    }
    fun splitNote(key: String) = when (key) {
        "full_body_2" -> "Tot corpul la fiecare antrenament. Cel mai bun folos pentru două zile pe săptămână."
        "full_body_3" -> "Tot corpul de trei ori pe săptămână, cu exerciții diferite de fiecare dată."
        "upper_lower" -> "Sus, jos, sus, jos: fiecare mușchi de două ori pe săptămână."
        "upper_lower_ppl" -> "Două zile grele de sus și jos, apoi împins, tras și picioare."
        "push_pull_legs" -> "Împins, tras, picioare, de două ori. Pentru cine vine aproape zilnic."
        "strength_3" -> "Genuflexiuni, împins, îndreptări: greutăți mari și pauze lungi."
        "strength_4" -> "Câte o zi pentru fiecare ridicare mare: genuflexiuni, împins, îndreptări, presă deasupra capului."
        "bro_split" -> "O grupă pe zi. Fiecare mușchi lucrează o singură dată pe săptămână, așa că de obicei crește mai încet decât la celelalte."
        else -> ""
    }
    /** What the plan was fitted to; without answers, what it assumes. */
    fun splitFitted(profile: TrainingProfile?): String {
        val minutes = profile?.sessionMinutes
        val level = profile?.experience
        return if (minutes == null && level == null) "Gândit pentru cam o oră, cu echipamentul unei săli obișnuite. Completează profilul ca să-l potrivesc."
        else "Potrivit cu profilul tău: " + listOfNotNull(minutes?.let { "$it min" }, level?.let(::experienceLevel), "echipamentul bifat")
            .joinToString(", ") + "."
    }

    private fun experienceLevel(level: Experience) = when (level) {
        Experience.BEGINNER -> "nivel începător"
        Experience.INTERMEDIATE -> "nivel intermediar"
        Experience.ADVANCED -> "nivel avansat"
    }

    // Suggestions
    const val suggestions = "Sugestii la exerciții"
    const val suggestionsHint = "Greutatea și repetările propuse, după ultimele antrenamente"

    // Workout home + routines
    const val startEmptyWorkout = "Începe un antrenament gol"
    const val routines = "Rutine"
    const val newRoutine = "Rutină nouă"
    const val noRoutines = "Nu ai rutine. Creează una (ex.: Push, Pull, Legs) ca s-o pornești cu un tap."
    const val start = "Începe"
    const val nextUp = "Următorul"
    const val workoutInProgress = "Antrenament în curs"
    const val resume = "Continuă"
    const val editRoutine = "Editează rutina"
    const val routineName = "Numele rutinei"
    const val routineNamePlaceholder = "ex. Picioare A"
    const val addExercise = "Adaugă exercițiu"
    const val supersetWithNext = "Superset cu următorul"
    const val superset = "Superset"
    const val deleteRoutineTitle = "Ștergi rutina?"
    const val deleteRoutineText = "Antrenamentele făcute cu ea rămân în istoric."
    const val errorRoutineName = "Dă-i un nume rutinei."
    const val errorRoutineNameLong = "Numele e prea lung (maxim 255 de caractere)."
    const val errorRoutineEmpty = "Adaugă cel puțin un exercițiu."
    const val errorRoutineTooMany = "O rutină poate avea cel mult 100 de exerciții."
    const val errorRoutineTarget = "Verifică valorile: serii 1–100, repetări 1–1000, pauză 0–3600 s."
    const val routineExercises = "Exerciții"
    // Routine editor card: captions above the fields, the spoken names of the fields without one.
    const val repsRange = "Repetări"
    /** The same pair for a held exercise (plank): seconds, not repetitions. */
    const val holdRange = "Secunde"
    const val repsMinField = "Repetări, minimum"
    const val repsMaxField = "Repetări, maximum"
    const val setsField = "Număr de serii"
    const val restField = "Pauză în secunde; goală înseamnă automată"
    const val applyRecommendation = "Aplică"
    const val applyRecommendationLabel = "Aplică recomandarea"
    const val restSuffix = "s"
    const val supersetTag = "Superset"
    const val routineEmptyTitle = "Niciun exercițiu încă"
    const val routineEmptyText = "Adaugă exercițiile în ordinea în care le faci. Seriile, repetările și pauza pornesc de la recomandare."
    const val discardRoutineTitle = "Renunți la modificări?"
    const val discardRoutineText = "Ce ai schimbat în rutină nu se salvează."
    // Short pair, as for the workout: "Editează" (stay) can't be mistaken for the destructive one.
    const val discardRoutineConfirm = "Renunță"
    const val discardRoutineDismiss = "Editează"

    // Active workout
    const val finish = "Termină"
    const val discardWorkout = "Renunță la antrenament"
    // Short pair, so the dialog keeps one row; "Continuă" (go on training) can't be mistaken for the destructive one.
    const val discardConfirm = "Renunță"
    const val discardDismiss = "Continuă"
    const val discardTitle = "Renunți la antrenament?"
    const val discardText = "Seriile înregistrate în acest antrenament se pierd."
    const val finishEmptyTitle = "Antrenamentul nu are serii"
    const val finishEmptyText = "Nu ai înregistrat nicio serie, așa că antrenamentul nu va fi salvat."
    const val logSet = "Adaugă seria"
    const val lastTime = "Data trecută"
    const val firstTime = "Prima dată — alege o greutate cu care faci curat repetările."
    const val removeExercise = "Scoate exercițiul"
    const val editSet = "Editează seria"
    const val weightInvalid = "Greutate invalidă (maxim 2 zecimale, până la 1000 kg)."
    const val repsInvalid = "Repetări între 1 și 1000."
    const val restTimer = "Pauză"
    const val skip = "Sari peste"
    const val restShorter = "Pauză mai scurtă cu 15 secunde"
    const val restLonger = "Pauză mai lungă cu 15 secunde"
    const val restRemaining = "Pauza rămasă"
    const val alarmPermissionHint = "Ca alerta de final de pauză să vină la timp cu ecranul stins, permite „Alarme și mementouri”."
    const val allow = "Permite"
    const val emptyWorkout = "Adaugă primul exercițiu ca să începi."
    fun range(min: Int, max: Int) = if (min == max) "$min" else "$min–$max"

    /** One line for the info page and the workout card. */
    fun recommended(r: Recommendation): String {
        val work = if (r.holdSeconds) "${range(r.setsMin, r.setsMax)} serii, ține ${range(r.repsMin, r.repsMax)} s"
        else "${range(r.setsMin, r.setsMax)} serii × ${range(r.repsMin, r.repsMax)} repetări"
        return "$work · pauză ~${formatSeconds(r.restSeconds)}"
    }

    /**
     * The routine editor's compact line, under the "Recomandat" caption: "3–5 serii × 5–8 rep. · pauză 3:00".
     * Each number is tied to its word by a no-break space, so a narrow card breaks between the
     * parts, never leaving "3:00" alone on a line.
     */
    fun recommendedCompact(r: Recommendation): String {
        val nb = '\u00A0'
        val reps = if (r.holdSeconds) "${range(r.repsMin, r.repsMax)}${nb}s" else "${range(r.repsMin, r.repsMax)}${nb}rep."
        return "${range(r.setsMin, r.setsMax)}${nb}serii × $reps · pauză$nb${formatSeconds(r.restSeconds)}"
    }
    const val recommendedCaption = "Recomandat"
    const val recommendedTitle = "Interval recomandat"
    const val recommendedExplanation =
        "Pentru forță și masă musculară. Pauza automată crește la seriile grele (puține repetări) și la exercițiile compuse mari."

    /** Why the targets are what they are, in a sentence or two. */
    fun suggestionReason(s: Suggestion, held: Boolean) = when {
        s.type == SuggestionType.NO_HISTORY -> if (held) "Prima dată: pornește de la timpul minim." else firstTime
        held -> "Ține cu câteva secunde mai mult decât data trecută."
        else -> when (s.type) {
            SuggestionType.NO_HISTORY -> firstTime
            SuggestionType.INCREASE_WEIGHT -> "Data trecută ai avut loc de mai mult: crește greutatea și revino la puține repetări."
            SuggestionType.INCREASE_REPS -> "Ai atins ținta la toate seriile: mai adaugă o repetare."
            SuggestionType.BUILD_REPS -> "Saltul de greutate a fost prea mare: adaugă întâi repetări la greutatea asta."
            SuggestionType.HOLD_WEIGHT -> "Aceeași greutate, cu o repetare în plus la seria cea mai slabă."
            SuggestionType.PLATEAU -> "De ${s.sessionsAtWeight} antrenamente la aceeași greutate: caută încă o repetare."
            SuggestionType.DELOAD -> "Blocat de ${s.sessionsAtWeight} antrenamente: scade puțin și reconstruiește."
            SuggestionType.LOWER_WEIGHT -> "Data trecută greutatea te-a ținut sub țintă, aproape de epuizare: scade puțin."
        }
    }
    const val topSetReason = "Prima serie e cea grea; următoarele sunt mai ușoare, calculate după ea."
    const val suggestionsOff = "Sugestiile sunt oprite: rândurile repetă data trecută."
    const val whyTargets = "De ce atât?"
    const val rirShort = "RIR"
    const val extraSet = "Încă o serie"
    const val warmupOff = "Fără încălzire"
    const val showSets = "Arată seriile"
    const val hideSets = "Ascunde seriile"
    fun lastTimeShort(set: String) = "data trecută $set"
    const val expandedState = "deschis"
    const val collapsedState = "închis"
    fun fieldTarget(value: String) = "țintă $value"
    fun upcomingSet(n: Int, weight: String?, reps: String, rir: Int?) =
        listOfNotNull("Seria $n, țintă", weight, reps, rir?.let(::rirDescription)).joinToString(", ")
    fun rirTarget(rir: Int) = "Țintă: ${rirDescription(rir).replaceFirstChar { it.lowercase() }}. Atinge ca să alegi."
    const val rirChoose = "Alege câte repetări mai puteai face"
    fun repsOrSeconds(n: Int, held: Boolean) = if (held) "$n secunde" else plural(n, "repetare", "repetări")
    /** A card still folded: "3 × 6–8 · 60 kg", or "2/3 serii" once started. */
    fun cardSummary(done: Int, planned: Int, repsMin: Int, repsMax: Int, held: Boolean, weight: String?): String =
        if (done > 0) "$done/$planned serii"
        else listOfNotNull("$planned × ${range(repsMin, repsMax)}" + if (held) "\u00A0s" else "", weight).joinToString(" · ")

    // History
    const val history = "Istoric"
    const val noHistory = "Antrenamentele terminate apar aici."
    const val freeWorkout = "Antrenament liber"
    const val deleteWorkoutTitle = "Ștergi antrenamentul?"
    const val deleteWorkoutText = "Seriile lui dispar din istoric și din recorduri, pe toate dispozitivele."
    const val volume = "Volum"
    const val duration = "Durată"
    /** "1 serie", "12 serii", "20 de serii" (warm-ups aren't counted). */
    fun workingSets(n: Long) = plural(n.toInt(), "serie", "serii")
    // Session detail: the columns of the sets table, and the health strip.
    const val setColumn = "Seria"
    const val estimatedOneRm = "1RM ≈"
    const val heartRateAvg = "Puls mediu"
    const val heartRateMax = "Puls maxim"

    // Nutrition
    const val today = "Azi"
    const val yesterday = "Ieri"
    const val tomorrow = "Mâine"
    const val previousDay = "Ziua anterioară"
    const val nextDay = "Ziua următoare"
    const val kcal = "kcal"
    const val protein = "Proteine"
    const val carbs = "Carbohidrați"
    const val fat = "Grăsimi"
    const val proteinShort = "P"
    const val carbsShort = "C"
    const val fatShort = "G"
    const val eaten = "Consumat"
    const val remaining = "Rămas"
    const val over = "Peste țintă"
    const val noGoal = "Setează o țintă zilnică de calorii și macronutrienți."
    const val setGoal = "Setează ținta"
    const val addFood = "Adaugă aliment"
    const val nothingLogged = "Nimic înregistrat."
    const val editEntry = "Editează"
    const val meal = "Masa"
    const val quantity = "Cantitate"
    const val grams = "g"
    const val servings = "porții"
    const val halfServing = "½ porție"
    const val oneServing = "1 porție"
    const val twoServings = "2 porții"
    fun gramsAmount(grams: String) = "$grams g"
    /** A remembered quantity and what it holds: "144 g · 403 kcal". */
    fun gramsKcal(grams: String, kcal: String) = "$grams g · $kcal kcal"
    const val quantityInvalid = "Cantitate între 0,01 și 5000 g (maxim 2 zecimale)."
    fun mealName(meal: Meal) = when (meal) {
        Meal.BREAKFAST -> "Mic dejun"
        Meal.LUNCH -> "Prânz"
        Meal.DINNER -> "Cină"
        Meal.SNACK -> "Gustări"
    }
    fun macroLine(p: String, c: String, f: String) = "P $p g · C $c g · G $f g"

    // AI meal scan: photo, description, barcode
    const val scanMeal = "Scanează masa"
    const val scanMealShort = "Scanează"
    fun scanMealNamed(meal: Meal) = "Scanează " + when (meal) {
        Meal.BREAKFAST -> "micul dejun"
        Meal.LUNCH -> "prânzul"
        Meal.DINNER -> "cina"
        Meal.SNACK -> "gustarea"
    }
    fun caloriesLeft(left: String) = "mai ai $left"
    fun caloriesOver(over: String) = "peste țintă cu $over"
    fun ofGoalKcal(goal: Int) = "din $goal kcal"
    const val scanNothing = "Nu am recunoscut alimente. Încearcă altă poză, adaugă câteva detalii sau caută manual."
    const val scanLimitReached = "Ai folosit toate analizele AI de azi. Poți căuta alimentele manual sau scana codul de bare."
    const val scanUnavailable = "Analiza AI nu e disponibilă acum. Încearcă mai târziu sau caută manual."
    const val scanDisabled = "Analiza AI nu e activată pe server."
    const val scanOffline = "Analiza AI are nevoie de internet. Codul de bare și căutarea merg și cu alimentele de pe telefon."
    const val scanRejected = "Poza nu a putut fi folosită. Încearcă alta."
    const val photoUnreadable = "Nu am putut citi poza. Încearcă din nou."
    const val editEstimate = "Corectează"
    fun scansLeft(n: Int) = when (n) {
        0 -> "Nicio analiză AI rămasă azi"
        1 -> "O analiză AI rămasă azi"
        else -> "$n analize AI rămase azi"
    }
    fun addScanned(n: Int) = if (n == 1) "Adaugă 1 aliment" else "Adaugă $n alimente"

    // Add food: the hub
    fun addTo(meal: Meal) = "Adaugă la ${mealName(meal).lowercase()}"
    const val capturePhotoTitle = "Fotografiază masa"
    const val capturePhotoText = "AI-ul recunoaște alimentele și estimează porțiile. Tu doar verifici."
    const val aiBadge = "AI"
    const val describeTitle = "Descrie masa"
    const val describeText = "Scrie ce ai mâncat"
    const val barcodeTitle = "Cod de bare"
    const val barcodeText = "Produse ambalate"
    const val orSearch = "Sau caută"

    // Capture: camera
    const val modeMeal = "Masă"
    const val modeBarcode = "Cod de bare"
    const val modeDescribe = "Descrie"
    const val takeMealPhoto = "Fă poza"
    const val fromGallery = "Din galerie"
    const val torchOn = "Aprinde lanterna"
    const val torchOff = "Stinge lanterna"
    const val frameMealHint = "Încadrează toată farfuria"
    const val frameBarcodeHint = "Ține codul de bare în cadru"
    const val cameraDeniedTitle = "Camera nu e permisă"
    const val cameraDeniedText = "Ca să fotografiezi mese și să citești coduri de bare, permite accesul la cameră din setări. Între timp poți alege o poză din galerie sau descrie masa."
    const val cameraUnavailableTitle = "Camera nu pornește"
    const val cameraUnavailableText = "Poți alege o poză din galerie sau descrie masa în cuvinte."
    const val openSettings = "Deschide setările"
    const val typeBarcode = "Scrie codul"
    const val lookUp = "Caută"
    const val barcodeDialogTitle = "Codul de bare"
    const val barcodeDialogHint = "Cifrele de sub bare (8, 12 sau 13)"
    const val barcodeInvalid = "Un cod de bare are 8, 12, 13 sau 14 cifre."
    const val lookingUpProduct = "Caut produsul…"
    const val productNotFoundTitle = "Produs necunoscut"
    const val productNotFoundText = "Codul nu e în Open Food Facts. Îl poți adăuga ca aliment propriu, cu valorile de pe etichetă."
    const val productIncompleteTitle = "Valori nutritive lipsă"
    fun productIncompleteText(name: String?) =
        (name?.let { "„$it” e în Open Food Facts, dar" } ?: "Produsul e în Open Food Facts, dar") +
            " fără toate valorile nutritive. Adaugă-l ca aliment propriu, cu valorile de pe etichetă."
    const val productOffline = "Fără internet, găsesc doar produsele scanate sau alese înainte."
    const val productUnavailable = "Open Food Facts nu răspunde acum. Încearcă din nou peste puțin timp."
    const val createFood = "Creează alimentul"
    const val scanAnother = "Scanează alt cod"
    const val addProduct = "Adaugă"
    const val searchInstead = "Caută manual"

    // Capture: compose (photo + details, or description)
    const val yourMeal = "Masa ta"
    const val retakePhoto = "Refă poza"
    const val addPhoto = "Adaugă o poză"
    const val removePhoto = "Fără poză"
    const val photoDetailsLabel = "Detalii pe care poza nu le arată (opțional)"
    const val photoDetailsHint = "ex.: prăjit în ulei, fără pâine, am mâncat jumătate"
    const val describeLabel = "Ce ai mâncat?"
    const val describeHint = "ex.: 2 ouă ochiuri, o felie de pâine integrală și o roșie"
    const val describeExamplesTitle = "Exemple"
    val describeExamples = listOf(
        "200 g piept de pui la grătar cu orez",
        "un castron de ciorbă de perișoare cu smântână",
        "un iaurt grecesc cu o banană și o lingură de miere",
        "2 felii de pizza quattro formaggi",
    )
    const val analyze = "Analizează"
    const val scanPrivacy = "Poza și descrierea sunt trimise doar pentru analiză și nu sunt păstrate."

    // Capture: analyzing
    const val analyzingTitle = "Analizez masa"
    val analyzingSteps = listOf("Recunosc alimentele", "Estimez porțiile", "Calculez caloriile și macronutrienții")

    // Capture: review
    fun foundFoods(n: Int) = when (n) {
        1 -> "Am găsit un aliment"
        in 2..19 -> "Am găsit $n alimente"
        else -> "Am găsit $n de alimente"
    }
    const val reviewHint = "Estimarea e aproximativă: atinge un aliment ca să corectezi porția."
    const val reanalyze = "Reanalizează cu alte detalii"
    fun logToJournal(n: Int, kcal: String) = (if (n == 1) "Adaugă 1 aliment" else "Adaugă $n alimente") + " · $kcal kcal"
    const val nothingSelected = "Bifează cel puțin un aliment"
    fun addedTo(meal: Meal) = "Adăugat la ${mealName(meal).lowercase()}"
    const val portion = "Porția"
    const val portionLess = "Cu 10 g mai puțin"
    const val portionMore = "Cu 10 g mai mult"
    const val per100gValues = "Valori la 100 g"
    const val showPer100 = "Ajustează valorile la 100 g"
    const val estimateInvalid = "Verifică valorile: nume, cantitate între 0,01 și 5000 g, calorii 0–1000 și macronutrienți 0–100 la 100 g."
    const val ofCalories = "din calorii"

    // Food search + custom foods
    const val searchFood = "Caută aliment"
    const val searchHint = "Scrie cel puțin 2 litere."
    const val recentFoods = "Recente"
    const val myFoods = "Alimentele mele"
    const val noFoodResults = "Niciun aliment găsit. Îl poți crea tu."
    const val noFoodResultsTitle = "Niciun aliment găsit"
    fun noFoodResultsFor(query: String) = "Nimic pentru „${query.trim()}”. Încearcă alt cuvânt sau creează-l tu, cu valorile de pe etichetă."
    const val quantityUnit = "Măsor în"
    const val portionContains = "Conține"
    const val searchOffline = "Offline — caut doar în alimentele de pe telefon."
    const val searchPartial = "Open Food Facts nu răspunde acum — rezultate doar din cache."
    const val newFood = "Aliment nou"
    const val editFood = "Editează alimentul"
    const val foodName = "Nume"
    const val brand = "Marcă (opțional)"
    const val per100g = "Valori la 100 g"
    const val serving = "Porție (opțional)"
    const val servingGrams = "Grame într-o porție"
    const val servingLabel = "Descriere (ex.: 1 felie)"
    const val servingGramsShort = "Grame"
    const val servingLabelCaption = "Descriere"
    const val servingLabelPlaceholder = "ex.: 1 felie"
    const val deleteFoodTitle = "Ștergi alimentul?"
    const val deleteFoodText = "Zilele în care l-ai înregistrat își păstrează valorile."
    const val errorFoodName = "Dă-i un nume alimentului (maxim 255 de caractere)."
    const val errorFoodKcal = "Calorii între 0 și 1000 la 100 g."
    const val errorFoodMacro = "Macronutrienți între 0 și 100 g la 100 g."
    const val errorFoodServing = "Porția trebuie să aibă între 0,01 și 5000 g."
    const val errorFoodLabel = "Descrierea porției e prea lungă (maxim 100 de caractere)."
    const val errorNumber = "Număr invalid (maxim 2 zecimale)."
    fun per100(kcal: String) = "$kcal kcal / 100 g"

    // Goals
    const val goals = "Ținte zilnice"
    const val goalKcal = "Calorii (kcal)"
    const val goalProtein = "Proteine (g)"
    const val goalCarbs = "Carbohidrați (g)"
    const val goalFat = "Grăsimi (g)"
    const val goalsNeedConnection = "Salvarea țintelor cere conexiune la server."
    const val goalsInvalid = "Calorii între 500 și 10000, macronutrienți între 0 și 1000 g."
    const val goalsApplyFromToday = "Se aplică de azi înainte; zilele trecute își păstrează ținta de atunci."

    // Daily-targets questionnaire
    const val planner = "Calculează-mi țintele"
    const val plannerHint = "Câteva întrebări despre tine și ce vrei să obții. Poți descrie și corpul pe care îl vrei: îl citește AI-ul."
    const val plannerTitle = "Ținte personalizate"
    const val orByHand = "Sau completează-le de mână"
    fun stepOf(step: Int, of: Int) = "Pasul $step din $of"
    const val calculate = "Calculează"
    const val calculating = "Calculez…"
    const val qGoal = "Ce vrei să obții?"
    const val goalLoseFat = "Să slăbesc"
    const val goalLoseFatHint = "Mai puțină grăsime, păstrând mușchii"
    const val goalRecomp = "Să mă definesc"
    const val goalRecompHint = "Puțină grăsime jos, puțin mușchi sus, greutatea aproape la fel"
    const val goalMaintain = "Să-mi păstrez forma"
    const val goalMaintainHint = "Aceeași greutate, mai multă forță"
    const val goalBuild = "Să pun masă musculară"
    const val goalBuildHint = "Surplus mic de calorii, ca să crești în greutate"
    const val decideForMe = "Descriu eu, alege AI-ul"
    const val decideForMeHint = "Scrie ce corp îți dorești, iar AI-ul alege obiectivul și ritmul."
    const val descriptionOptional = "Corpul pe care îl vrei (opțional)"
    const val descriptionRequired = "Descrie corpul pe care îl vrei"
    const val descriptionPlaceholder = "ex.: abdomen vizibil până la vară, fără să pierd forță la genuflexiuni"
    const val coachOff = "Descrierea nu poate fi citită acum (AI indisponibil); țintele se calculează din răspunsuri."
    fun coachRemaining(n: Int) = "Descrieri citite de AI azi: mai ai $n."
    const val coachLimit = "Ai folosit azi toate descrierile citite de AI; țintele se calculează din răspunsuri."
    const val qBody = "Despre tine"
    const val bodyNote = "Sexul, vârsta și înălțimea schimbă câte calorii arzi în repaus."
    const val sexCaption = "Sex"
    fun descriptionCount(used: Int, max: Int) = "$used / $max"
    const val sexMale = "Bărbat"
    const val sexFemale = "Femeie"
    const val heightCm = "Înălțime (cm)"
    const val heightIn = "Înălțime (in)"
    fun weightIn(unit: String) = "Greutate ($unit)"
    const val weightFromLog = "Completată din ultima cântărire."
    const val qBodyFat = "Procentul de grăsime"
    const val bodyFatHint = "Dacă îl știi aproximativ (cântar inteligent, DEXA, oglindă cinstită), calculul ține cont de masa slabă."
    const val dontKnow = "Nu știu"
    fun bodyFatChoice(percent: Int, last: Boolean) = if (last) "$percent%+" else "~$percent%"
    const val qActivity = "Cât te miști în afara sălii?"
    const val occSedentary = "Mai mult stând"
    const val occSedentaryHint = "birou, condus, studiu"
    const val occStanding = "Mult în picioare"
    const val occStandingHint = "magazin, predat, plimbări zilnice lungi"
    const val occPhysical = "Muncă fizică"
    const val occPhysicalHint = "șantier, depozit, livrări pe jos"
    const val qTraining = "Cât te antrenezi?"
    const val sessionsPerWeek = "Antrenamente pe săptămână"
    const val minutesPerSession = "Cât durează unul (minute)"
    const val trainingFromHistory = "Completat din antrenamentele din ultimele 4 săptămâni."
    const val qPace = "Cât de repede?"
    const val paceSlow = "Lent"
    const val paceModerate = "Moderat"
    const val paceFast = "Rapid"
    fun paceLoss(perWeek: String) = "≈ $perWeek pe săptămână"
    const val paceGainSlow = "Surplus mic: crești încet, aproape fără grăsime în plus"
    const val paceGainModerate = "Surplus moderat: echilibrul obișnuit"
    const val paceGainFast = "Surplus mare: crești mai repede, pui și grăsime"
    fun targetWeight(unit: String) = "Greutatea la care vrei să ajungi (opțional, $unit)"
    const val qEating = "Cum îți place să mănânci?"
    const val carbBalanced = "Echilibrat"
    const val carbBalancedHint = "Carbohidrați și grăsimi în proporții obișnuite"
    const val carbHigher = "Mai mulți carbohidrați"
    const val carbHigherHint = "Pâine, orez, paste, fructe — bine pentru antrenamente lungi"
    const val carbLower = "Mai puțini carbohidrați"
    const val carbLowerHint = "Mai multe grăsimi: ouă, brânză, nuci, ulei de măsline"
    const val yourDailyTarget = "Ținta ta zilnică"
    const val applyGoals = "Aplică țintele"
    const val changeAnswers = "Modifică răspunsurile"
    const val coachUnderstood = "Ce a înțeles AI-ul"
    const val coachTips = "Sfaturi"
    const val howCalculated = "Cum am calculat"
    fun restingLine(kcal: String, leanMass: Boolean) =
        "Metabolism de bază: $kcal kcal (" + (if (leanMass) "Katch-McArdle, din masa slabă" else "Mifflin-St Jeor") + ")"
    fun maintenanceLine(kcal: String, exercise: String) = "Întreținere: $kcal kcal, din care antrenamentele ~$exercise kcal pe zi"
    fun deficitLine(kcal: String) = "Deficit: $kcal kcal pe zi"
    fun surplusLine(kcal: String) = "Surplus: $kcal kcal pe zi"
    fun proteinLine(perKg: String) = "Proteine: $perKg g pe kg"
    fun weeklyChange(amount: String, gain: Boolean) = (if (gain) "+" else "−") + "$amount pe săptămână, estimat"
    fun weeksToTarget(target: String, weeks: Int) = "Ajungi la $target în ~$weeks " + (if (weeks == 1) "săptămână" else "săptămâni")
    const val floorNote = "Nu coborâm sub caloriile arse în repaus: ritmul ales ar fi cerut mai puțin, așa că slăbești ceva mai încet."
    fun macroShare(percent: Int) = "$percent%"
    const val plannerOffline = "Calculul cere conexiune la server."
    const val plannerFailed = "Calculul n-a mers. Încearcă din nou."
    const val estimateNote = "Formulele dau un punct de plecare. Urmărește greutatea 2–3 săptămâni și ajustează cu ±100–200 kcal."
    fun macroCalories(kcal: Int) = "Macronutrienții însumează $kcal kcal (4/4/9 kcal pe gram)."

    // Body weight
    const val bodyWeight = "Greutate corporală"
    const val logWeight = "Adaugă greutatea"
    const val editBodyWeight = "Editează greutatea"
    const val noEntriesInRange = "Nicio înregistrare în perioada aleasă."
    const val noBodyWeight = "Înregistrează-ți greutatea ca să vezi evoluția."
    const val bodyWeightInvalid = "Greutate între 20 și 500 kg (maxim 2 zecimale)."
    const val day = "Ziua"
    const val deleteWeightTitle = "Ștergi greutatea din această zi?"
    const val range1m = "1 lună"
    const val range3m = "3 luni"
    const val range1y = "1 an"
    const val rangeAll = "Tot"
    const val entries = "Înregistrări"
    fun change(text: String) = "$text față de prima zi din interval"

    // Progress
    const val progress = "Progres"
    const val workoutHistory = "Istoric antrenamente"
    // The streak is a "șir" (weeks in a row, the linked stars of the constellation) — never "serie",
    // which is a set of an exercise everywhere else.
    const val streakWeeks = "Șir actual"
    const val longestStreak = "Cel mai lung șir"
    const val last30Days = "Ultimele 30 de zile"
    fun weeks(n: Int) = if (n == 1) "1 săptămână" else "$n săptămâni"
    fun days(n: Int) = if (n == 1) "1 zi" else "$n zile"
    const val weeksShort = "săpt."
    fun daysWord(n: Int) = if (n == 1) "zi" else "zile"
    const val streakHint = "Un șir: săptămâni la rând cu cel puțin un antrenament — stelele legate din constelația ta."
    const val legendWorkout = "Antrenament"
    // Calendar
    const val calendar = "Calendar"
    const val wholeCalendar = "Tot calendarul"
    val weekdayInitials = listOf("L", "M", "M", "J", "V", "S", "D")
    private val monthNames = listOf(
        "Ianuarie", "Februarie", "Martie", "Aprilie", "Mai", "Iunie",
        "Iulie", "August", "Septembrie", "Octombrie", "Noiembrie", "Decembrie",
    )
    fun monthName(month: Int) = monthNames[month - 1]
    fun monthTitle(year: Int, month: Int, currentYear: Int) =
        if (year == currentYear) monthName(month) else "${monthName(month)} $year"
    fun monthSummary(workouts: Int, onTarget: Int, judged: Int) = buildList {
        add(plural(workouts, "antrenament", "antrenamente"))
        if (judged > 0) add("$onTarget din $judged zile pe țintă")
    }.joinToString(" · ")
    const val freeWorkoutShort = "Liber"
    fun moreWorkouts(n: Int) = "+$n"
    const val verdictOnTarget = "Pe țintă"
    const val verdictClose = "Aproape"
    const val verdictOff = "Departe de țintă"
    const val verdictIncomplete = "Jurnal incomplet"
    const val verdictInProgress = "Ziua e în curs"
    const val verdictLegendIncomplete = "Incomplet"
    fun verdictExplain(kcalDelta: Int, proteinPercent: Int?) = buildList {
        add(when {
            kcalDelta == 0 -> "calorii exact pe țintă"
            kcalDelta > 0 -> "calorii cu $kcalDelta% peste țintă"
            else -> "calorii cu ${-kcalDelta}% sub țintă"
        })
        proteinPercent?.let { add("proteine $it% din țintă") }
    }.joinToString(" · ").replaceFirstChar { it.uppercase() }
    const val incompleteExplain = "Sub jumătate din țintă: probabil n-ai logat tot ce ai mâncat."
    const val noGoalForDay = "Fără țintă setată pentru ziua asta."
    const val restDay = "Zi de odihnă — nimic înregistrat."
    const val noMealsLogged = "Nicio masă logată."
    const val workoutsOfDay = "Antrenamente"
    const val nutritionOfDay = "Nutriție"
    fun kcalOf(eaten: String, target: String) = "$eaten / $target kcal"
    fun workoutsOn(day: String, count: Int) = when (count) {
        0 -> "$day: niciun antrenament"
        1 -> "$day: 1 antrenament"
        else -> "$day: $count antrenamente"
    }
    const val tapADay = "Atinge o zi ca să vezi câte antrenamente ai făcut."

    // Measurements
    const val measurements = "Măsurători"
    const val logMeasurements = "Adaugă măsurători"
    const val noMeasurements = "Notează-ți măsurătorile ca să vezi cum evoluează."
    const val measurementsHint = "Completează doar ce ai măsurat; un câmp golit șterge valoarea din acea zi."
    const val newMeasurementType = "Măsurătoare nouă"
    const val editMeasurementType = "Redenumește"
    const val measurementName = "Nume"
    const val measurementUnitLength = "Lungime (cm / in)"
    const val measurementUnitPercent = "Procent (%)"
    const val measurementUnitFixed = "Unitatea nu se mai poate schimba după creare."
    const val measurementNameInvalid = "Numele trebuie să aibă între 1 și 100 de caractere."
    const val deleteMeasurementTypeTitle = "Ștergi această măsurătoare?"
    const val deleteMeasurementTypeText = "Se șterg și toate valorile ei, de pe toate dispozitivele."
    const val deleteMeasurementTitle = "Ștergi valoarea din această zi?"
    const val measured = "Măsurate"
    const val toMeasure = "De măsurat"
    const val logFirstValue = "Adaugă prima valoare"
    fun measurementInvalid(min: String, max: String) = "Valoare între $min și $max (maxim 2 zecimale)."
    fun sinceLast(change: String) = "$change față de data trecută"

    private val measurementNames = mapOf(
        "neck" to "Gât",
        "shoulders" to "Umeri",
        "chest" to "Piept",
        "waist" to "Talie",
        "hips" to "Șolduri",
        "arm_left" to "Braț stâng",
        "arm_right" to "Braț drept",
        "forearm_left" to "Antebraț stâng",
        "forearm_right" to "Antebraț drept",
        "thigh_left" to "Coapsă stângă",
        "thigh_right" to "Coapsă dreaptă",
        "calf_left" to "Gambă stângă",
        "calf_right" to "Gambă dreaptă",
        "body_fat" to "Grăsime corporală",
    )

    /** Predefined measurement types come from the server by their English key. */
    fun measurementType(name: String, custom: Boolean): String =
        if (custom) name else measurementNames[name] ?: name.replace('_', ' ').replaceFirstChar { it.uppercase() }

    // Photos
    const val photos = "Poze de progres"
    const val noPhotos = "Fă poze din aceleași unghiuri, în aceeași lumină, ca să vezi diferența în timp. Pozele sunt private: se văd doar din contul tău."
    const val takePhoto = "Fă o poză"
    const val pickPhoto = "Alege din galerie"
    const val compare = "Compară"
    const val compareHint = "Alege două poze de comparat."
    const val pose = "Unghi"
    const val allPoses = "Toate"
    const val noPhotosForPose = "Nicio poză din unghiul ales."
    const val photoDetails = "Detalii poză"
    const val deletePhotoTitle = "Ștergi poza?"
    const val deletePhotoText = "Se șterge de pe toate dispozitivele."
    const val photoUnavailable = "Poza nu e încă pe server: dispozitivul pe care a fost făcută trebuie să se sincronizeze."
    const val photoOffline = "Poza nu e descărcată pe acest telefon. Conectează-te la internet ca s-o vezi."
    const val photoNotUploaded = "Neîncărcată încă"
    const val photoProcessing = "Se pregătește poza…"
    const val photoFailed = "Poza nu a putut fi citită."
    fun poseName(wire: String) = when (wire) {
        "front" -> "Față"
        "side" -> "Profil"
        "back" -> "Spate"
        else -> "Alt unghi"
    }
    fun daysApart(n: Int) = when (n) {
        0 -> "Aceeași zi"
        1 -> "La 1 zi distanță"
        else -> "La $n zile distanță"
    }

    // Health (Health Connect / Apple Health)
    const val health = "Sănătate"
    fun healthIntro(store: String) = "Citește din $store caloriile arse (activ) și pulsul înregistrate de ceas sau de alte aplicații. Datele se afișează doar pe acest telefon și nu sunt trimise pe server."
    fun healthConnect(store: String) = "Conectează $store"
    fun healthConnected(store: String) = "Conectat la $store."
    fun healthInstall(store: String) = "Instalează $store"
    fun healthNeedsInstall(store: String) = "Pentru calorii arse și puls ai nevoie de aplicația $store."
    const val healthNotSupported = "Telefonul nu are o aplicație de sănătate compatibilă."
    const val healthDenied = "Accesul nu a fost acordat. Îl poți da oricând din setările aplicației de sănătate."
    const val healthManageHint = "Accesul se poate retrage oricând din setările aplicației de sănătate."
    const val healthPrivacy = "Cum folosim datele"
    const val healthPrivacyTitle = "Date de sănătate"
    val healthPrivacyParagraphs = listOf(
        "Aplicația citește din Health Connect (Android) sau Apple Health (iPhone), doar dacă îi dai acces: caloriile arse prin activitate, pulsul și pulsul în repaus.",
        "Le folosește ca să-ți arate caloriile arse lângă cele mâncate în ziua respectivă, pulsul din timpul unui antrenament și ultimul puls în repaus.",
        "Datele sunt citite pe telefon de fiecare dată când le vezi. Nu sunt salvate de aplicație, nu sunt trimise pe server și nu sunt folosite în alt scop.",
        "Aplicația nu scrie nimic în aplicația de sănătate. Poți retrage accesul oricând din setările ei.",
    )
    const val burnedActive = "Arse (activitate)"
    const val netCalories = "Bilanț (mâncat − ars)"
    const val heartRate = "Puls"
    const val restingHeartRate = "Puls în repaus"
    const val bpm = "bpm"
    fun heartRateLine(avg: Long, max: Long) = "medie $avg · maxim $max $bpm"

    // Profile
    const val profile = "Profil"
    const val weightUnit = "Unitate de greutate"
    const val weightUnitNeedsConnection = "Schimbarea unității cere conexiune la server."
    const val weightUnitHint = "Greutățile se afișează în unitatea aleasă."
    const val profileSubtitle = "Cont Odyssey"
    const val preferences = "Preferințe"
    const val syncSection = "Sincronizare"
    const val account = "Cont"
    const val signOut = "Ieși din cont"
    const val signOutHint = "Datele rămân pe telefon și se sincronizează când intri din nou."
    const val signOutPendingTitle = "Ai modificări nesincronizate"
    const val signOutPendingText = "Dacă ieși acum, ele rămân pe telefon și se sincronizează când intri din nou cu același cont. Dacă intri cu alt cont, se pierd."
    const val signOutAnyway = "Ieși oricum"

    // Setup after the first sign-in, and the training profile
    const val setupTitle = "Să ne cunoaștem"
    const val later = "Mai târziu"
    fun setupQuestion(step: SetupStep) = when (step) {
        SetupStep.FOCUS -> "Pentru ce te antrenezi?"
        SetupStep.EXPERIENCE -> "De când mergi la sală?"
        SetupStep.SCHEDULE -> "Cât timp ai?"
        SetupStep.EQUIPMENT -> "Unde te antrenezi?"
        SetupStep.GUIDANCE -> "Cine face planul?"
    }
    fun setupSection(step: SetupStep) = when (step) {
        SetupStep.FOCUS -> "Obiectiv la sală"
        SetupStep.EXPERIENCE -> "Experiență"
        SetupStep.SCHEDULE -> "Program"
        SetupStep.EQUIPMENT -> "Sală și echipament"
        SetupStep.GUIDANCE -> "Planul"
    }
    fun focus(focus: TrainingFocus) = when (focus) {
        TrainingFocus.STRENGTH -> "Forță"
        TrainingFocus.HYPERTROPHY -> "Masă musculară"
        TrainingFocus.GENERAL -> "Formă generală"
        TrainingFocus.HYBRID -> "Hibrid"
    }
    fun focusHint(focus: TrainingFocus) = when (focus) {
        TrainingFocus.STRENGTH -> "Greutăți mari, repetări puține, pauze lungi"
        TrainingFocus.HYPERTROPHY -> "Mușchi mai mari, repetări medii, mult volum"
        TrainingFocus.GENERAL -> "Puțin din toate, ca să te simți bine"
        TrainingFocus.HYBRID -> "Sală lângă alergare sau alt sport, cu mai puțin volum"
    }
    fun experience(level: Experience) = when (level) {
        Experience.BEGINNER -> "Sunt la început"
        Experience.INTERMEDIATE -> "Am ceva experiență"
        Experience.ADVANCED -> "Sunt avansat"
    }
    fun experienceHint(level: Experience) = when (level) {
        Experience.BEGINNER -> "Mai puțin de 6 luni sau revin după o pauză lungă"
        Experience.INTERMEDIATE -> "Între 6 luni și 2–3 ani, destul de constant"
        Experience.ADVANCED -> "Peste 3 ani, iar progresul vine greu"
    }
    const val gymTypeCaption = "Locul"
    fun gymType(gym: GymType) = when (gym) {
        GymType.COMMERCIAL -> "Sală obișnuită"
        GymType.HOME -> "Acasă"
        GymType.CROSSFIT -> "Box de CrossFit"
        GymType.BODYWEIGHT -> "Fără echipament"
    }
    const val equipmentCaption = "Ce ai la dispoziție"
    const val equipmentNote = "Am bifat ce are de obicei un astfel de loc. Scoate ce lipsește."
    const val guidedYes = "Ghidează-mă"
    const val guidedYesHint = "Aplicația îți recomandă un plan potrivit răspunsurilor"
    const val guidedNo = "Îmi fac singur planul"
    const val guidedNoHint = "Fără recomandări de plan; rutinele le faci tu"
    const val targetsOfferTitle = "Vrei și ținte de calorii?"
    const val targetsOfferText = "Încă vreo 6 întrebări despre corp și mâncare, iar aplicația îți calculează caloriile și macronutrienții zilnici."
    const val targetsOfferNote = "Le poți calcula oricând din Nutriție."
    const val birthDate = "Data nașterii"
    const val birthDatePlaceholder = "zz.ll.aaaa"
    const val birthDateInvalid = "Verifică data (vârsta trebuie să fie între 14 și 100 de ani)."
    const val weightWillBeLogged = "Greutatea se salvează și ca prima ta cântărire."
    // AI apps connected to the account
    const val aiSection = "Asistent AI"
    const val connectedApps = "Aplicații conectate"
    const val connectedAppsHint = "Claude și ChatGPT pot citi antrenamentele și adăuga rutine"
    const val connectionsIntro = "Întreabă Claude sau ChatGPT cum evoluezi ori cere un split nou, care apare direct aici. " +
        "Nu pot schimba sau șterge nimic și nu văd pozele, zonele de menajat sau datele contului."
    const val connectedNow = "Conectate acum"
    const val connectNew = "Conectează o aplicație"
    val connectSteps = listOf(
        "În setările Claude sau ChatGPT, adaugă un conector personalizat (MCP) cu adresa de mai jos.",
        "Intră cu contul Odyssey pe pagina care se deschide și alege ce permiți.",
    )
    const val copyAddress = "Copiază adresa"
    const val addressCopied = "Adresă copiată"
    const val connectorOff = "Conectarea cu Claude și ChatGPT nu e pornită pe server."
    const val connectionsOffline = "Aplicațiile conectate se văd doar cu internet."
    const val connectionsFailed = "Nu am putut încărca aplicațiile conectate."
    const val disconnect = "Deconectează"
    const val disconnecting = "Se deconectează…"
    const val disconnectFailed = "Nu am putut opri accesul, aplicația e încă conectată. Încearcă din nou."
    fun disconnectTitle(app: String) = "Deconectezi $app?"
    fun disconnectText(app: String) = "$app pierde imediat accesul la datele tale. Ce a citit deja rămâne în conversațiile de acolo. " +
        "Rutinele și spliturile adăugate rămân în aplicație."
    fun connectionScopes(scopes: List<String>): String = listOfNotNull(
        "Vede antrenamentele",
        "adaugă rutine și splituri".takeIf { "plans:write" in scopes },
        "vede nutriția și greutatea".takeIf { "nutrition:read" in scopes },
    ).joinToString(" · ")
    fun connectionDates(connected: String?, used: String?): String = listOfNotNull(
        connected?.let { "Conectată: $it" },
        if (used == null) "nefolosită încă" else "folosită: $used",
    ).joinToString(" · ")

    const val trainingSection = "Antrenament"
    const val trainingProfile = "Profilul tău"
    const val trainingProfileNote = "Se salvează pe măsură ce schimbi."
    fun trainingProfileSummary(profile: TrainingProfile?): String = listOfNotNull(
        profile?.focus?.let(::focus),
        profile?.daysPerWeek?.let { plural(it, "zi pe săptămână", "zile pe săptămână") },
        profile?.sessionMinutes?.let { "$it min" },
    ).joinToString(" · ").ifEmpty { "Spune-ne cum te antrenezi: obiectiv, program, echipament" }
    const val priorityMuscles = "Mușchi prioritari"
    fun priorityMusclesNote(max: Int) = "Opțional, cel mult $max."
    const val areasToAvoid = "Zone de menajat"
    const val areasToAvoidNote = "Te avertizăm la exercițiile care le solicită. Răspunsul rămâne doar pe acest telefon."
    fun bodyArea(area: BodyArea) = when (area) {
        BodyArea.NECK -> "Gât"
        BodyArea.SHOULDER -> "Umăr"
        BodyArea.ELBOW -> "Cot"
        BodyArea.WRIST -> "Încheietura mâinii"
        BodyArea.LOWER_BACK -> "Zona lombară"
        BodyArea.HIP -> "Șold"
        BodyArea.KNEE -> "Genunchi"
        BodyArea.ANKLE -> "Gleznă"
    }
    fun areaWarningTitle(areas: List<BodyArea>) = "Atenție: " + areas.joinToString(", ") { bodyArea(it).lowercase() }
    const val areaWarningText =
        "Exercițiul solicită o zonă pe care ai marcat-o. E o estimare după mușchii lucrați, nu un sfat medical: dacă doare, oprește-te."

    // Reps in reserve
    const val rirQuestion = "Câte repetări mai puteai face?"
    fun rirDescription(rir: Int) = when {
        rir == 0 -> "Nicio repetare în rezervă"
        rir == 1 -> "O repetare în rezervă"
        rir >= Rir.MAX -> "${Rir.MAX} sau mai multe repetări în rezervă"
        else -> "$rir repetări în rezervă"
    }

    // The small joke under the volume: one ("un scut…") and many ("scuturi…").
    private fun taleObject(thing: TaleObject): Pair<String, String> = when (thing) {
        TaleObject.SHIELD -> "un scut de hoplit" to "scuturi de hoplit"
        TaleObject.LYRE -> "o liră de aed" to "lire de aed"
        TaleObject.WINE_CUP -> "o cupă plină cu vin" to "cupe pline cu vin"
        TaleObject.CAULDRON -> "un cazan de bronz" to "cazane de bronz"
        TaleObject.HOUND -> "bătrânul câine Argos" to "câini ca Argos"
        TaleObject.ARMOUR -> "o armură de bronz" to "armuri de bronz"
        TaleObject.AMPHORA -> "o amforă plină cu vin" to "amfore pline cu vin"
        TaleObject.LOOM -> "războiul de țesut al Penelopei" to "războaie de țesut ca al Penelopei"
        TaleObject.WIND_BAG -> "burduful cu vânturi al lui Eol" to "burdufuri cu vânturi de la Eol"
        TaleObject.SIREN -> "o sirenă care cântă fals" to "sirene care cântă fals"
        TaleObject.RAM -> "berbecul sub care a evadat Ulise" to "berbeci din turma lui Polifem"
        TaleObject.ULYSSES -> "Ulise, cu armură cu tot" to "Ulise în armură, unul peste altul"
        TaleObject.CIRCE_PIG -> "un marinar prefăcut în porc de Circe" to "marinari prefăcuți în porci de Circe"
        TaleObject.ANCHOR -> "o ancoră de piatră" to "ancore de piatră"
        TaleObject.SCYLLA_HEAD -> "un cap al Scilei" to "capete ale Scilei (are doar șase, dar cine le mai numără)"
        TaleObject.LION -> "un leu de pe insula lui Circe" to "lei de pe insula lui Circe"
        TaleObject.OLIVE_BED -> "patul lui Ulise, cel care nu se poate muta" to "paturi ca al lui Ulise, care nu se pot muta"
        TaleObject.MAST -> "catargul de care s-a legat Ulise" to "catarge, cu tot cu Ulise legat de ele"
        TaleObject.WAR_HORSE -> "un cal de război (unul adevărat)" to "cai de război (dintre cei adevărați)"
        TaleObject.CERBERUS -> "Cerber, cu toate trei capetele" to "Cerberi, cu câte trei capete"
        TaleObject.OIL_JAR -> "un chiup plin cu ulei" to "chiupuri pline cu ulei"
        TaleObject.SUN_OX -> "un bou al Soarelui (nu-l mânca)" to "boi ai Soarelui (nu-i mânca)"
        TaleObject.CHARIOT -> "un car de luptă cu tot cu cai" to "care de luptă cu tot cu cai"
        TaleObject.CYCLOPS -> "un Ciclop înainte de cină" to "Ciclopi înainte de cină"
        TaleObject.THROWN_ROCK -> "stânca aruncată de Polifem" to "stânci aruncate de Polifem"
        TaleObject.TROY_GATE -> "o poartă a Troiei" to "porți ale Troiei"
        TaleObject.CAVE_DOOR -> "bolovanul de la ușa lui Polifem" to "bolovani ca la ușa lui Polifem"
        TaleObject.TROJAN_HORSE -> "Calul Troian, cu greci cu tot" to "Cai Troieni, cu greci cu tot"
        TaleObject.SUITORS -> "toți cei 108 pețitori ai Penelopei" to "cete de pețitori ai Penelopei, câte 108 în fiecare"
        TaleObject.SHIP -> "corabia lui Ulise" to "corăbii ca a lui Ulise"
        TaleObject.TEMPLE_COLUMN -> "o coloană de templu" to "coloane de templu"
    }
    private fun taleAct(act: TaleAct): Pair<String, String> = when (act) {
        TaleAct.OAR_STROKES -> "lovitură de vâslă" to "lovituri de vâslă"
        TaleAct.OLYMPUS_STEPS -> "treaptă spre Olimp" to "trepte spre Olimp"
        TaleAct.WEB_KNOTS -> "nod desfăcut de Penelopa" to "noduri desfăcute noaptea de Penelopa"
        TaleAct.ARROWS -> "săgeată din arcul lui Ulise" to "săgeți din arcul lui Ulise"
        TaleAct.SHEEP -> "oaie numărată de Polifem" to "oi numărate de Polifem"
        TaleAct.WAVES -> "val trimis de Poseidon" to "valuri trimise de Poseidon"
        TaleAct.SIREN_NOTES -> "notă din cântecul sirenelor" to "note din cântecul sirenelor"
        TaleAct.BEACH_STEPS -> "pas pe plaja din Itaca" to "pași pe plaja din Itaca"
        TaleAct.WALL_STAIRS -> "treaptă pe zidul Troiei" to "trepte pe zidul Troiei"
        TaleAct.STARS -> "stea numărată de la cârmă" to "stele numărate de la cârmă"
        TaleAct.PITCHED_STONES -> "pietricică aruncată în mare" to "pietricele aruncate în mare"
        TaleAct.HAMMER_BLOWS -> "lovitură de ciocan a lui Hefaistos" to "lovituri de ciocan ale lui Hefaistos"
    }
    fun tale(tale: Tale): String = when (tale) {
        is Tale.Volume -> {
            val (one, many) = taleObject(tale.thing)
            "Cam cât " + (if (tale.count == 1) one else plural(tale.count, one, many)) + "."
        }
        is Tale.Reps -> taleAct(tale.act).let { (one, many) -> plural(tale.count, "repetare", "repetări") + ", cât " + plural(tale.count, one, many) + "." }
    }

    const val workoutEnergy = "Calorii arse"
    fun energyRange(kcal: IntRange) = "~${kcal.first}–${kcal.last} kcal"
    const val energyEstimated = "Estimare după greutatea ta, durată și serii. Nu o adăuga la ținta zilei: țintele calculate includ deja antrenamentele."
    const val energyMeasured = "Măsurate de ceas, în timpul antrenamentului."
    const val energyNeedsWeight = "Adaugă-ți greutatea în Progres și îți estimăm caloriile arse."
    const val workoutOfDayEnergy = "Antrenament (estimat)"
    const val workoutOfDayEnergyNote = "Ținta zilei rămâne aceeași."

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
        "neck" to "Gât",
    )

    /** Muscle groups come from the server by their English key. */
    fun muscleGroup(key: String): String =
        muscleGroupNames[key] ?: key.replaceFirstChar { it.uppercase() }

    // Exercise info (library content from the server, keys in English)
    const val exerciseInfo = "Despre exercițiu"
    const val howTo = "Cum se execută"
    const val instructionsInEnglish = "Pașii sunt în engleză, din biblioteca free-exercise-db."
    // The exercise's facts, each with its name (the values alone mixed kinds: "Altele · Intermediar").
    const val guideEquipment = "Echipament"
    const val guideLevel = "Nivel"
    const val guideMechanic = "Mișcare"
    const val guideForce = "Efort"
    const val primaryMuscles = "Mușchi principali"
    const val secondaryMuscles = "Mușchi secundari"
    const val recordsAndHistory = "Recorduri și istoric"
    const val noGuide = "Exercițiu propriu: nu are imagini sau instrucțiuni."
    const val mediaUnavailable = "Animația nu e disponibilă offline"
    const val playAnimation = "Pornește animația"
    const val pauseAnimation = "Oprește animația"
    const val allEquipment = "Tot echipamentul"

    private val equipmentNames = mapOf(
        "barbell" to "Bară",
        "dumbbell" to "Gantere",
        "cable" to "Cablu",
        "machine" to "Aparat",
        "body_only" to "Greutatea corpului",
        "kettlebells" to "Kettlebell",
        "bands" to "Benzi elastice",
        "ez_curl_bar" to "Bară EZ",
        "medicine_ball" to "Minge medicinală",
        "exercise_ball" to "Minge de fitness",
        "foam_roll" to "Rulou de spumă",
        "other" to "Altele",
    )
    const val pullUpBar = "Bară de tracțiuni"
    private val levelNames = mapOf("beginner" to "Începător", "intermediate" to "Intermediar", "expert" to "Avansat")
    private val categoryNames = mapOf(
        "strength" to "Forță",
        "stretching" to "Stretching",
        "plyometrics" to "Pliometrie",
        "powerlifting" to "Powerlifting",
        "olympic_weightlifting" to "Haltere olimpice",
        "strongman" to "Strongman",
        "cardio" to "Cardio",
    )
    private val mechanicNames = mapOf("compound" to "Multiarticular", "isolation" to "Izolare")
    private val forceNames = mapOf("push" to "Împingere", "pull" to "Tracțiune", "static" to "Static")
    private val muscleNames = mapOf(
        "abdominals" to "Abdomen",
        "abductors" to "Abductori",
        "adductors" to "Adductori",
        "biceps" to "Biceps",
        "calves" to "Gambe",
        "chest" to "Piept",
        "forearms" to "Antebrațe",
        "glutes" to "Fesieri",
        "hamstrings" to "Femurali",
        "lats" to "Dorsali",
        "lower_back" to "Lombari",
        "middle_back" to "Spate (mijloc)",
        "neck" to "Gât",
        "quadriceps" to "Cvadricepși",
        "shoulders" to "Umeri",
        "traps" to "Trapez",
        "triceps" to "Triceps",
    )

    const val warrior = "Războinicul văzut din față și din spate, cu mușchii lucrați colorați"
    const val musclesSoFar = "Mușchi lucrați până acum"
    const val musclesSoFarEmpty = "După prima serie, mușchii lucrați se colorează aici."
    const val musclesToday = "Mușchi lucrați"
    const val musclesThisWeek = "Mușchi lucrați săptămâna asta"
    const val musclesThisWeekEmpty = "Niciun antrenament de luni încoace. Mușchii lucrați se colorează după primul."
    const val muscleSetsNote = "O serie contează întreagă la mușchii principali și pe jumătate la cei secundari."
    /** Half sets as sets: 9 → "4,5". */
    fun halfSets(n: Int) = if (n % 2 == 0) "${n / 2}" else "${n / 2},5"

    /** Muscles someone may want to bring up, most asked for first. */
    val trainableMuscles: List<String> = listOf("chest", "lats", "middle_back", "shoulders", "traps", "biceps", "triceps",
        "forearms", "abdominals", "glutes", "quadriceps", "hamstrings", "calves")

    /** Order of the equipment filter: most common in a gym first, "other" last. */
    val equipmentOrder: List<String> = equipmentNames.keys.toList()

    fun equipment(key: String): String = equipmentNames[key] ?: humanize(key)
    fun level(key: String): String = levelNames[key] ?: humanize(key)
    fun category(key: String): String = categoryNames[key] ?: humanize(key)
    fun mechanic(key: String): String = mechanicNames[key] ?: humanize(key)
    fun force(key: String): String = forceNames[key] ?: humanize(key)
    fun muscle(key: String): String = muscleNames[key] ?: humanize(key)

    /** A key the app doesn't know yet (newer server): still readable. */
    private fun humanize(key: String): String = key.replace('_', ' ').replaceFirstChar { it.uppercase() }

    /** 90 -> "1:30", 45 -> "0:45" */
    fun formatSeconds(seconds: Int): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

    /** "1 serie", "3 serii", "20 de serii" (Romanian: "de" from 20 up, except ..01-..19). */
    fun plural(n: Int, one: String, many: String): String = when {
        n == 1 -> "1 $one"
        n % 100 in 1..19 || n < 20 -> "$n $many"
        else -> "$n de $many"
    }
}
