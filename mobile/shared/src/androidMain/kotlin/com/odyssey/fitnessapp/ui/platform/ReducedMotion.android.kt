package com.odyssey.fitnessapp.ui.platform

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun systemReducedMotion(): Boolean {
    val context = LocalContext.current
    // "Remove animations" (accessibility) sets the animator scale to 0.
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}
