package com.odyssey.fitnessapp.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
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
        AuthState.Unknown -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        AuthState.SignedOut, AuthState.SessionExpired -> LoginScreen(
            viewModel = viewModel { LoginViewModel(container.auth, container.sync) },
            sessionExpired = state == AuthState.SessionExpired,
        )
        is AuthState.SignedIn -> {
            LaunchedEffect(Unit) {
                container.restTimer.restore()
                container.sync.requestSync()
            }
            MainNavigation(container)
        }
    }
}
