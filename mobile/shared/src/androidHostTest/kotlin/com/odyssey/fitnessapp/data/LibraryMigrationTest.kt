package com.odyssey.fitnessapp.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.db.FitnessDatabase
import kotlinx.coroutines.Dispatchers
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Upgrading a phone that already has data (schema v4, the released snapshot) to the exercise
 * library (v5): its exercises keep everything, get empty content, and the next pull is a full one,
 * so the library content arrives even if this device's cursor is already past the server change.
 */
class LibraryMigrationTest {

    @Test
    fun upgradeKeepsExercisesAndForcesAFullPull() {
        val file = Files.createTempFile("fitness-v4", ".db").toFile().also { it.deleteOnExit() }
        File("src/commonMain/sqldelight/databases/4.db").copyTo(file, overwrite = true)
        val driver = JdbcSqliteDriver("jdbc:sqlite:${file.absolutePath}")
        try {
            driver.execute(null, "INSERT INTO exercise (id, name, muscle_group_id, custom, modified_at) VALUES ('e1', 'Squat', 'mg', 0, 5)", 0)
            driver.execute(null, "INSERT INTO sync_state (key, value) VALUES ('pull_cursor', '2026-12-10T00:00:00Z')", 0)
            driver.execute(null, "INSERT INTO sync_state (key, value) VALUES ('other', 'kept')", 0)

            FitnessDatabase.Schema.migrate(driver, 4, FitnessDatabase.Schema.version)

            val db = LocalDatabase(driver, Dispatchers.Unconfined, tempPhotoDirectory()).db
            val squat = db.exerciseQueries.selectById("e1").executeAsOne()
            assertEquals("Squat", squat.name)
            assertEquals(emptyList(), squat.media_frames)
            assertEquals(emptyList(), squat.instructions)
            assertNull(squat.media_thumbnail)
            assertNull(db.localStateQueries.selectValue("pull_cursor").executeAsOneOrNull())
            assertEquals("kept", db.localStateQueries.selectValue("other").executeAsOneOrNull())
        } finally {
            driver.close()
        }
    }

    /**
     * v5 -> v6 rebuilds routine_exercise (rest becomes optional, rep range added): every row and
     * value survives, and the new columns accept null.
     */
    @Test
    fun routineExercisesSurviveTheRestAndRangeUpgrade() {
        val file = Files.createTempFile("fitness-v5", ".db").toFile().also { it.deleteOnExit() }
        File("src/commonMain/sqldelight/databases/5.db").copyTo(file, overwrite = true)
        val driver = JdbcSqliteDriver("jdbc:sqlite:${file.absolutePath}")
        try {
            driver.execute(null, "INSERT INTO routine (id, name, modified_at) VALUES ('r1', 'Push', 5)", 0)
            driver.execute(null, "INSERT INTO routine_exercise (id, routine_id, exercise_id, order_index, target_sets, " +
                "target_reps, rest_seconds, superset_group) VALUES ('re1', 'r1', 'e1', 0, 4, 6, 150, 2)", 0)

            FitnessDatabase.Schema.migrate(driver, 5, FitnessDatabase.Schema.version)

            val db = LocalDatabase(driver, Dispatchers.Unconfined, tempPhotoDirectory()).db
            val row = db.routineQueries.selectExercises("r1").executeAsOne()
            assertEquals(listOf(4, 6, 150, 2), listOf(row.target_sets, row.target_reps, row.rest_seconds, row.superset_group))
            assertNull(row.target_reps_min)

            db.routineQueries.insertExercise("re2", "r1", "e1", 1, 3, 12, 8, null, null)
            val auto = db.routineQueries.selectExercises("r1").executeAsList().single { it.id == "re2" }
            assertNull(auto.rest_seconds)
            assertEquals(8, auto.target_reps_min)
        } finally {
            driver.close()
        }
    }

    /** v6 -> v7: logged sets survive without a RIR, and the profile table starts empty. */
    @Test
    fun setsSurviveTheRirUpgrade() {
        val file = Files.createTempFile("fitness-v6", ".db").toFile().also { it.deleteOnExit() }
        File("src/commonMain/sqldelight/databases/6.db").copyTo(file, overwrite = true)
        val driver = JdbcSqliteDriver("jdbc:sqlite:${file.absolutePath}")
        try {
            driver.execute(null, "INSERT INTO workout_set (id, session_id, exercise_id, set_number, weight_grams, reps, warmup) " +
                "VALUES ('w1', 's1', 'e1', 1, 100000, 5, 0)", 0)

            FitnessDatabase.Schema.migrate(driver, 6, FitnessDatabase.Schema.version)

            val db = LocalDatabase(driver, Dispatchers.Unconfined, tempPhotoDirectory()).db
            val set = db.workoutSessionQueries.selectSetById("w1").executeAsOne()
            assertEquals(100_000, set.weight_grams)
            assertNull(set.rir)
            assertNull(db.trainingProfileQueries.selectOne().executeAsOneOrNull())
        } finally {
            driver.close()
        }
    }
}
