package com.odyssey.fitnessapp.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.db.FitnessDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

class MutableClock(var instant: Instant = Instant.parse("2026-12-01T10:00:00Z")) : Clock {
    override fun now(): Instant = instant
    fun advance(by: Duration) {
        instant += by
    }
}

fun inMemoryDatabase(io: CoroutineDispatcher): Pair<JdbcSqliteDriver, LocalDatabase> {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = FitnessDatabase.Schema)
    return driver to LocalDatabase(driver, io, tempPhotoDirectory())
}

/** A fresh directory for a test database's photo files. */
fun tempPhotoDirectory(): String =
    java.nio.file.Files.createTempDirectory("fitness-photos").toFile().apply { deleteOnExit() }.path

/** Library data as a pull would leave it: one muscle group and a few predefined exercises. */
fun LocalDatabase.seedLibrary() {
    db.muscleGroupQueries.insert("mg-chest", "chest")
    db.exerciseQueries.upsert("ex-bench", "Bench Press", "mg-chest", false, 0)
    db.exerciseQueries.upsert("ex-fly", "Cable Fly", "mg-chest", false, 0)
    db.exerciseQueries.upsert("ex-dip", "Dip", "mg-chest", false, 0)
}
