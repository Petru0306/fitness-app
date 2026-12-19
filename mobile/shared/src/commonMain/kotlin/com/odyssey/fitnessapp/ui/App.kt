package com.odyssey.fitnessapp.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.odyssey.fitnessapp.ui.onboarding.OnboardingScreen
import com.odyssey.fitnessapp.ui.setup.SetupGate
import com.odyssey.fitnessapp.ui.theme.Motion
import com.odyssey.fitnessapp.ui.theme.OdysseyHelmet
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import com.odyssey.fitnessapp.AppContainer
import com.odyssey.fitnessapp.data.auth.AuthState
import com.odyssey.fitnessapp.ui.auth.LoginScreen
import com.odyssey.fitnessapp.ui.auth.LoginViewModel
import com.odyssey.fitnessapp.ui.components.dismissKeyboardOnTap
import com.odyssey.fitnessapp.ui.navigation.MainNavigation
import com.odyssey.fitnessapp.ui.theme.FitnessTheme

/** Root composable, shared by Android and iOS. */
@Composable
fun App(container: AppContainer) {
    // Exercise library pictures: memory + disk cache (Coil's defaults), downloaded with Ktor.
    // The disk cache ignores HTTP expiry, so pictures seen once (or prefetched before a workout)
    // stay available offline.
    setSingletonImageLoaderFactory { context ->
        ImageLoader.Builder(context)
            .components { add(KtorNetworkFetcherFactory()) }
            .crossfade(true)
            .build()
    }
    FitnessTheme {
        // Every screen: a tap outside the text fields closes the keyboard.
        Box(Modifier.fillMaxSize().dismissKeyboardOnTap()) { Content(container) }
    }
}

@Composable
private fun Content(container: AppContainer) {
    val authState by container.auth.state.collectAsStateWithLifecycle()
    LaunchedEffect(container) {
        if (container.auth.state.value == AuthState.Unknown) container.auth.restore()
    }
    when (val state = authState) {
        // Restoring the session takes a moment: the helmet on the night sea, like the launch screen.
        AuthState.Unknown -> Box(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            Image(OdysseyHelmet, contentDescription = null, modifier = Modifier.size(96.dp))
        }
        AuthState.SignedOut, AuthState.SessionExpired -> {
            // First launch on this device: the welcome pages, then sign-in.
            var onboardingSeen by remember { mutableStateOf<Boolean?>(null) }
            val scope = rememberCoroutineScope()
            LaunchedEffect(Unit) { onboardingSeen = container.deviceSettings.onboardingSeen() }
            Crossfade(onboardingSeen, animationSpec = tween(Motion.SLOW), label = "onboarding") { seen ->
                when (seen) {
                    null -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
                    false -> OnboardingScreen(onDone = {
                        onboardingSeen = true
                        scope.launch { container.deviceSettings.markOnboardingSeen() }
                    })
                    true -> LoginScreen(
                        viewModel = viewModel { LoginViewModel(container.auth, container.sync) },
                        sessionExpired = state == AuthState.SessionExpired,
                    )
                }
            }
        }
        is AuthState.SignedIn -> {
            LaunchedEffect(Unit) {
                container.restTimer.restore()
                container.sync.requestSync()
            }
            SetupGate(container, account = state.email) { MainNavigation(container) }
        }
    }
}
