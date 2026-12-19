package com.odyssey.fitnessapp.ui.setup

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.odyssey.fitnessapp.AppContainer
import com.odyssey.fitnessapp.data.sync.SyncStatus
import com.odyssey.fitnessapp.ui.nutrition.GoalPlannerScreen
import com.odyssey.fitnessapp.ui.nutrition.GoalPlannerViewModel
import com.odyssey.fitnessapp.ui.theme.Motion
import com.odyssey.fitnessapp.ui.theme.OdysseyHelmet
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

private enum class Gate { CHECKING, SETUP, TARGETS, OPEN }

/**
 * Between sign-in and the app: the setup questions, for an account that hasn't answered them.
 * [account] keys everything, so a second account on the same phone starts its own.
 */
@Composable
fun SetupGate(container: AppContainer, account: String, content: @Composable () -> Unit) {
    var gate by rememberSaveable(account) { mutableStateOf(Gate.CHECKING) }
    LaunchedEffect(account) {
        if (gate != Gate.CHECKING) return@LaunchedEffect
        val ask = container.trainingProfiles.needsSetup {
            // The sync requested at sign-in. A slow or failed one never keeps anyone out of the app.
            withTimeoutOrNull(20.seconds) {
                container.sync.status.first { it is SyncStatus.UpToDate || it is SyncStatus.Offline || it is SyncStatus.Failed }
            }
        }
        gate = if (ask) Gate.SETUP else Gate.OPEN
    }
    Crossfade(gate, animationSpec = tween(Motion.SLOW), label = "setup-gate") { current ->
        when (current) {
            Gate.CHECKING -> Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) { Image(OdysseyHelmet, contentDescription = null, modifier = Modifier.size(96.dp)) }
            Gate.SETUP -> ProfileSetupScreen(
                viewModel = viewModel(key = "setup-$account") {
                    ProfileSetupViewModel(container.trainingProfiles, container.nutrition, container.sync)
                },
                onOpenTargets = { gate = Gate.TARGETS },
                onDone = { gate = Gate.OPEN },
            )
            Gate.TARGETS -> GoalPlannerScreen(
                viewModel = viewModel(key = "setup-targets-$account") {
                    GoalPlannerViewModel(container.goalPlan, container.nutrition, container.bodyWeight, container.workouts,
                        container.profile, container.auth, container.trainingProfiles, container.sync, onboarding = true)
                },
                // Back to the offer, where "Mai târziu" is.
                onBack = { gate = Gate.SETUP },
                onApplied = { gate = Gate.OPEN },
            )
            Gate.OPEN -> content()
        }
    }
}
