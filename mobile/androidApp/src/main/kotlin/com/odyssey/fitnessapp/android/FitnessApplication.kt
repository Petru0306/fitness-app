package com.odyssey.fitnessapp.android

import android.app.Application
import com.odyssey.fitnessapp.AppContainer
import com.odyssey.fitnessapp.createAppContainer

class FitnessApplication : Application() {
    /** One per process: the database, auth state and sync loop outlive activities. */
    val container: AppContainer by lazy { createAppContainer(this, BuildConfig.API_BASE_URL) }
}
