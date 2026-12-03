package com.odyssey.fitnessapp.ui.platform

import androidx.compose.runtime.Composable

/**
 * Asks once for permission to show notifications (the rest timer's end alert), when the
 * platform requires it and it has not been granted yet.
 */
@Composable
expect fun RequestNotificationPermission()
