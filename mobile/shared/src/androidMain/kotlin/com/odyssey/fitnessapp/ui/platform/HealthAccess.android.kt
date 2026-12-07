package com.odyssey.fitnessapp.ui.platform

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.health.connect.client.PermissionController
import com.odyssey.fitnessapp.data.health.HealthConnectData

@Composable
actual fun rememberHealthAccessRequest(onResult: (Boolean) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        onResult(granted.containsAll(HealthConnectData.PERMISSIONS))
    }
    return { launcher.launch(HealthConnectData.PERMISSIONS) }
}
