package com.odyssey.fitnessapp.data.local

import kotlinx.coroutines.withContext

/**
 * Settings of this device rather than of an account: they survive signing out (the account's data
 * is wiped, see [LocalDatabase.wipe]). Stored in the same key-value table as the sync state.
 */
class DeviceSettings(private val database: LocalDatabase) {

    /** The welcome pages were seen (or skipped): sign-in opens directly from now on. */
    suspend fun onboardingSeen(): Boolean = withContext(database.io) {
        database.db.localStateQueries.selectValue(ONBOARDING_SEEN).executeAsOneOrNull() == "1"
    }

    suspend fun markOnboardingSeen() = withContext(database.io) {
        database.db.localStateQueries.putValue(ONBOARDING_SEEN, "1")
    }

    companion object {
        private const val ONBOARDING_SEEN = "device.onboarding_seen"

        /** Every key above: kept by [LocalDatabase.wipe]. */
        val KEYS = listOf(ONBOARDING_SEEN)
    }
}
