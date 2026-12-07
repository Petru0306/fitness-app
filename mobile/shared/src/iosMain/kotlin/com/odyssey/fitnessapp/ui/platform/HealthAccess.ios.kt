package com.odyssey.fitnessapp.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import com.odyssey.fitnessapp.data.health.HealthKitData
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.HealthKit.HKHealthStore
import kotlin.coroutines.resume

@Composable
actual fun rememberHealthAccessRequest(onResult: (Boolean) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    return {
        scope.launch {
            if (!HKHealthStore.isHealthDataAvailable()) {
                onResult(false)
                return@launch
            }
            // success = the sheet was shown and answered, not that reading was allowed.
            val answered = suspendCancellableCoroutine { cont ->
                HealthKitData.store.requestAuthorizationToShareTypes(null, HealthKitData.readTypes()) { success, _ ->
                    cont.resume(success)
                }
            }
            if (answered) HealthKitData.markRequested()
            onResult(answered)
        }
    }
}
