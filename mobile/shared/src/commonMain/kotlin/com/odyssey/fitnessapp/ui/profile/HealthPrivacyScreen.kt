package com.odyssey.fitnessapp.ui.profile

import com.odyssey.fitnessapp.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.theme.FitnessTheme

/**
 * Why the app reads health data and what it does with it. Shown from the profile and, on Android,
 * by Health Connect itself (its permission screen links here).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthPrivacyScreen(onBack: () -> Unit) {
    FitnessTheme {
        Scaffold(topBar = { TopAppBar(title = { Text(Strings.healthPrivacyTitle) }, navigationIcon = { BackButton(onBack) }) }) { padding ->
            Column(
                verticalArrangement = Arrangement.spacedBy(Space.sm),
                modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Space.md),
            ) {
                Strings.healthPrivacyParagraphs.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
            }
        }
    }
}
