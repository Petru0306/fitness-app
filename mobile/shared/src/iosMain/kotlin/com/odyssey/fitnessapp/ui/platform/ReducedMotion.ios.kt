package com.odyssey.fitnessapp.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled

@Composable
actual fun systemReducedMotion(): Boolean = remember { UIAccessibilityIsReduceMotionEnabled() }
