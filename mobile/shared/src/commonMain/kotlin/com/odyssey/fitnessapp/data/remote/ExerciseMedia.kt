package com.odyssey.fitnessapp.data.remote

/**
 * Where the exercise library's pictures live: the server serves them at /api/exercise-media/{path}
 * without authentication (public-domain photos, the same for everyone), so the image loader can
 * fetch and cache them with plain GETs.
 */
class ExerciseMedia(apiBaseUrl: String) {
    private val base = apiBaseUrl.trimEnd('/') + "/api/exercise-media/"

    /** [path] as the server sends it (e.g. "free-exercise-db/Barbell_Squat/0.jpg"). */
    fun url(path: String): String = base + path.trimStart('/')
}
