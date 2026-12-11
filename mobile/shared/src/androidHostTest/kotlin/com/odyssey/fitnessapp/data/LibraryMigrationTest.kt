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
}
