package com.odyssey.fitnessapp.ui.platform

import androidx.compose.runtime.Composable

/**
 * True when the user asked the system for less motion (Android: animations off in the developer
 * or accessibility settings; iOS: Reduce Motion). Looping, decorative animation then stops and
 * the illustrations show their resting state; transitions that explain a change stay.
 */
@Composable
expect fun systemReducedMotion(): Boolean
