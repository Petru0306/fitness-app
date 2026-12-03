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
import com.odyssey.fitnessapp.AppContainer
import com.odyssey.fitnessapp.data.auth.AuthState
import com.odyssey.fitnessapp.ui.auth.LoginScreen
import com.odyssey.fitnessapp.ui.auth.LoginViewModel
import com.odyssey.fitnessapp.ui.navigation.MainNavigation
import com.odyssey.fitnessapp.ui.theme.FitnessTheme

/** Root composable, shared by Android and iOS. */
@Composable
fun App(container: AppContainer) {
    FitnessTheme {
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
}
