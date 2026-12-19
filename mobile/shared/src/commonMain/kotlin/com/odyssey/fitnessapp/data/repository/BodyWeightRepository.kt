package com.odyssey.fitnessapp.data.repository

import kotlinx.coroutines.flow.first
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.odyssey.fitnessapp.core.newId
import com.odyssey.fitnessapp.core.nowMicros
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.sync.EntityType
import com.odyssey.fitnessapp.data.sync.Operation
import com.odyssey.fitnessapp.db.Body_weight
import com.odyssey.fitnessapp.domain.NutritionRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlin.time.Clock

/** The weight shown for a day, kg x 1000. */
data class BodyWeightPoint(val day: LocalDate, val weightMilli: Long)

class BodyWeightRepository(
    private val database: LocalDatabase,
    private val clock: Clock = Clock.System,
) {
    private val db get() = database.db

    /** One point per day, oldest first. */
    fun observeDaily(): Flow<List<BodyWeightPoint>> =
        db.bodyWeightQueries.selectDaily().asFlow().mapToList(database.io).map { rows ->
            rows.map { BodyWeightPoint(LocalDate.parse(it.measured_on), it.weight_grams) }
        }

    /** The weight to count with on [day]: the latest one up to then, else the first one after; null if never weighed. */
    suspend fun weightOn(day: LocalDate): Long? {
        val points = observeDaily().first()
        return (points.lastOrNull { it.day <= day } ?: points.firstOrNull())?.weightMilli
    }

    fun isValid(weightMilli: Long): Boolean =
        weightMilli in NutritionRules.MIN_BODY_WEIGHT_MILLI..NutritionRules.MAX_BODY_WEIGHT_MILLI

    /** Works offline. A day has one weight: logging it again replaces that day's value. */
    suspend fun log(day: LocalDate, weightMilli: Long) = withContext(database.io) {
        require(isValid(weightMilli)) { "Body weight out of range: $weightMilli" }
        db.transaction {
            val existing = db.bodyWeightQueries.selectOnDay(day.toString()).executeAsList().firstOrNull()
            val id = existing?.id ?: newId()
            val stamp = clock.nextStamp(existing?.modified_at)
            db.bodyWeightQueries.upsert(Body_weight(id, day.toString(), weightMilli, stamp))
            db.outboxQueries.enqueue(EntityType.BODY_WEIGHT.wire, id, Operation.UPSERT, null, stamp)
        }
    }

    /** Removes the day's weight, including copies another device logged for the same day. */
    suspend fun delete(day: LocalDate) = withContext(database.io) {
        val now = clock.nowMicros()
        db.transaction {
            db.bodyWeightQueries.selectOnDay(day.toString()).executeAsList().forEach {
                db.bodyWeightQueries.deleteById(it.id)
                db.outboxQueries.enqueue(EntityType.BODY_WEIGHT.wire, it.id, Operation.DELETE, now, now)
            }
        }
    }
}
