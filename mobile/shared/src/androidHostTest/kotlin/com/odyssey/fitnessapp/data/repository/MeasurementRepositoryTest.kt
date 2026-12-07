package com.odyssey.fitnessapp.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.odyssey.fitnessapp.data.MutableClock
import com.odyssey.fitnessapp.data.inMemoryDatabase
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.sync.EntityType
import com.odyssey.fitnessapp.db.Measurement_type
import com.odyssey.fitnessapp.domain.MeasurementUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class MeasurementRepositoryTest {
    private var driver: JdbcSqliteDriver? = null
    private val clock = MutableClock()
    private val day = LocalDate(2026, 12, 1)

    @AfterTest
    fun close() {
        driver?.close()
    }

    private fun TestScope.setUp(): Pair<LocalDatabase, MeasurementRepository> {
        val (d, database) = inMemoryDatabase(UnconfinedTestDispatcher(testScheduler))
        driver = d
        // As a pull would leave them.
        database.db.progressQueries.upsertType(Measurement_type("t-waist", "waist", "length", false, 0))
        database.db.progressQueries.upsertType(Measurement_type("t-fat", "body_fat", "percent", false, 0))
        return database to MeasurementRepository(database, clock)
    }

    private fun LocalDatabase.outbox() = db.outboxQueries.selectAll().executeAsList().map { Triple(it.entity_type, it.entity_id, it.operation) }

    @Test
    fun aDayHasOneValuePerTypeAndAClearedFieldRemovesIt() = runTest {
        val (database, repo) = setUp()
        repo.saveDay(day, mapOf("t-waist" to 84_5000L, "t-fat" to 18_0000L))
        clock.advance(1.seconds)
        repo.saveDay(day, mapOf("t-waist" to 84_0000L))

        assertEquals(listOf(MeasurementPoint(day, 84_0000)), repo.observeDaily().first()["t-waist"])
        assertEquals(2, database.db.progressQueries.selectDailyMeasurements().executeAsList().size)

        repo.saveDay(day, mapOf("t-fat" to null))
        assertEquals(null, repo.observeDaily().first()["t-fat"])
        assertEquals(
            listOf("upsert", "delete"),
            database.outbox().filter { it.first == EntityType.MEASUREMENT.wire }.map { it.third },
        )
    }

    @Test
    fun valuesOutsideTheTypesRangeAreRefused() = runTest {
        val (_, repo) = setUp()
        assertFailsWith<IllegalArgumentException> { repo.saveDay(day, mapOf("t-fat" to 80_0000L)) }
        assertTrue(repo.observeDaily().first().isEmpty())
    }

    @Test
    fun deletingACustomTypeDropsItsValuesAndTheirUnsentChanges() = runTest {
        val (database, repo) = setUp()
        val wrist = repo.saveType(null, " Încheietura ", MeasurementUnit.LENGTH)
        repo.saveDay(day, mapOf(wrist to 17_5000L))

        repo.deleteType(wrist)

        assertTrue(repo.observeTypes().first().none { it.id == wrist })
        assertTrue(database.db.progressQueries.selectDailyMeasurements().executeAsList().isEmpty())
        // Only the type's deletion is left to send: the server deletes its values with it.
        assertEquals(listOf(Triple("measurement_type", wrist, "delete")), database.outbox())
    }

    @Test
    fun predefinedTypesAndUnitsCantBeChanged() = runTest {
        val (_, repo) = setUp()
        assertFailsWith<IllegalArgumentException> { repo.saveType("t-waist", "Talie", MeasurementUnit.LENGTH) }
        assertFailsWith<IllegalArgumentException> { repo.deleteType("t-waist") }

        val id = repo.saveType(null, "Încheietura", MeasurementUnit.LENGTH)
        repo.saveType(id, "Încheietura dreaptă", MeasurementUnit.PERCENT)
        val type = repo.observeTypes().first().single { it.id == id }
        assertEquals("Încheietura dreaptă", type.name)
        assertEquals(MeasurementUnit.LENGTH, type.unit)
    }
}
