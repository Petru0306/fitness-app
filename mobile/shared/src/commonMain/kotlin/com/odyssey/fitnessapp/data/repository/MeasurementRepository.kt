package com.odyssey.fitnessapp.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.odyssey.fitnessapp.core.newId
import com.odyssey.fitnessapp.core.nowMicros
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.sync.EntityType
import com.odyssey.fitnessapp.data.sync.Operation
import com.odyssey.fitnessapp.db.Measurement
import com.odyssey.fitnessapp.db.Measurement_type
import com.odyssey.fitnessapp.domain.MeasurementRules
import com.odyssey.fitnessapp.domain.MeasurementUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlin.time.Clock

/** [name] is an English key for predefined types (translated by the UI), the user's text otherwise. */
data class MeasurementTypeItem(val id: String, val name: String, val unit: MeasurementUnit, val custom: Boolean)

data class MeasurementPoint(val day: LocalDate, val valueE4: Long)

class MeasurementRepository(
    private val database: LocalDatabase,
    private val clock: Clock = Clock.System,
) {
    private val db get() = database.db

    fun observeTypes(): Flow<List<MeasurementTypeItem>> =
        db.progressQueries.selectTypes().asFlow().mapToList(database.io).map { rows -> rows.map { it.toItem() } }

    /** Per type id: one point per day (the latest change), oldest first. */
    fun observeDaily(): Flow<Map<String, List<MeasurementPoint>>> =
        db.progressQueries.selectDailyMeasurements().asFlow().mapToList(database.io).map { rows ->
            rows.groupBy({ it.type_id }, { MeasurementPoint(LocalDate.parse(it.measured_on), it.value_e4) })
        }

    /**
     * Saves one day's measurements, offline. A value replaces that type's value for the day; a
     * null removes it (the field was cleared). Types not in [values] are left alone.
     */
    suspend fun saveDay(day: LocalDate, values: Map<String, Long?>) = withContext(database.io) {
        db.transaction {
            for ((typeId, valueE4) in values) {
                val type = db.progressQueries.selectTypeById(typeId).executeAsOneOrNull() ?: continue
                val existing = db.progressQueries.selectMeasurementsOn(typeId, day.toString()).executeAsList()
                if (valueE4 == null) {
                    deleteRows(existing.map { it.id })
                    continue
                }
                require(MeasurementUnit.fromWire(type.unit).accepts(valueE4)) { "Value out of range: $valueE4" }
                val current = existing.firstOrNull()
                if (current?.value_e4 == valueE4) continue
                val id = current?.id ?: newId()
                val stamp = clock.nextStamp(current?.modified_at)
                db.progressQueries.upsertMeasurement(Measurement(id, typeId, day.toString(), valueE4, stamp))
                db.outboxQueries.enqueue(EntityType.MEASUREMENT.wire, id, Operation.UPSERT, null, stamp)
            }
        }
    }

    suspend fun delete(typeId: String, day: LocalDate) = withContext(database.io) {
        db.transaction {
            deleteRows(db.progressQueries.selectMeasurementsOn(typeId, day.toString()).executeAsList().map { it.id })
        }
    }

    fun validateTypeName(name: String): Boolean = name.trim().length in 1..MeasurementRules.MAX_TYPE_NAME_LENGTH

    /** Creates ([id] null) or renames a custom type. Returns its id. */
    suspend fun saveType(id: String?, name: String, unit: MeasurementUnit): String = withContext(database.io) {
        require(validateTypeName(name)) { "Invalid name" }
        db.transactionWithResult {
            val existing = id?.let { db.progressQueries.selectTypeById(it).executeAsOneOrNull() }
            require(existing == null || existing.custom) { "Predefined types can't be changed" }
            val typeId = existing?.id ?: newId()
            val stamp = clock.nextStamp(existing?.modified_at)
            // The unit of a type with values is fixed: cm values must not turn into percentages.
            val keptUnit = existing?.let { MeasurementUnit.fromWire(it.unit) } ?: unit
            db.progressQueries.upsertType(Measurement_type(typeId, name.trim(), keptUnit.wire, true, stamp))
            db.outboxQueries.enqueue(EntityType.MEASUREMENT_TYPE.wire, typeId, Operation.UPSERT, null, stamp)
            typeId
        }
    }

    /** Deletes a custom type and all its values; the server does the same (cascade). */
    suspend fun deleteType(id: String) = withContext(database.io) {
        val now = clock.nowMicros()
        db.transaction {
            val type = db.progressQueries.selectTypeById(id).executeAsOneOrNull() ?: return@transaction
            require(type.custom) { "Predefined types can't be deleted" }
            // The values go with the type everywhere: unsent changes to them are moot.
            db.progressQueries.selectMeasurementIdsOfType(id).executeAsList()
                .forEach { db.outboxQueries.remove(EntityType.MEASUREMENT.wire, it) }
            db.progressQueries.deleteMeasurementsOfType(id)
            db.progressQueries.deleteTypeById(id)
            db.outboxQueries.enqueue(EntityType.MEASUREMENT_TYPE.wire, id, Operation.DELETE, now, now)
        }
    }

    private fun deleteRows(ids: List<String>) {
        if (ids.isEmpty()) return
        val now = clock.nowMicros()
        ids.forEach {
            db.progressQueries.deleteMeasurementById(it)
            db.outboxQueries.enqueue(EntityType.MEASUREMENT.wire, it, Operation.DELETE, now, now)
        }
    }

    private fun Measurement_type.toItem() = MeasurementTypeItem(id, name, MeasurementUnit.fromWire(unit), custom)
}
