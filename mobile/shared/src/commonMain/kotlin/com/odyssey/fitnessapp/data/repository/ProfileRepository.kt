package com.odyssey.fitnessapp.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.domain.WeightUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class Profile(val email: String, val weightUnit: WeightUnit)

class ProfileRepository(
    private val database: LocalDatabase,
    private val api: FitnessApi,
) {
    fun observe(): Flow<Profile?> =
        database.db.localStateQueries.selectProfile().asFlow().mapToOneOrNull(database.io)
            .map { it?.let { p -> Profile(p.email, WeightUnit.fromWire(p.weight_unit)) } }

    fun observeWeightUnit(): Flow<WeightUnit> = observe().map { it?.weightUnit ?: WeightUnit.KG }

    /**
     * Needs a connection: the preference lives on the account (it is not part of sync). Throws
     * [com.odyssey.fitnessapp.data.remote.ApiException] when offline.
     */
    suspend fun setWeightUnit(unit: WeightUnit) {
        val user = api.updateWeightUnit(unit.wire)
        database.saveProfile(user.id, user.email, user.weightUnit)
    }
}
