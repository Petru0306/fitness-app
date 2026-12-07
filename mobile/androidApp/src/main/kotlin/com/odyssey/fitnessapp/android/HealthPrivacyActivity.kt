package com.odyssey.fitnessapp.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.odyssey.fitnessapp.ui.profile.HealthPrivacyScreen

/** Opened by Health Connect from its permission screens: explains how health data is used. */
class HealthPrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { HealthPrivacyScreen(onBack = ::finish) }
    }
}
