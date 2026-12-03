package com.odyssey.fitnessapp.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.odyssey.fitnessapp.ui.Strings
import kotlinx.coroutines.flow.drop

@Composable
fun LoginScreen(viewModel: LoginViewModel, sessionExpired: Boolean) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LoginContent(
        state = state,
        sessionExpired = sessionExpired,
        password = viewModel.password,
        onEmailChange = viewModel::onEmailChange,
        onPasswordEdited = viewModel::onPasswordEdited,
        onSubmit = viewModel::submit,
        onToggleMode = viewModel::toggleMode,
    )
}

@Composable
fun LoginContent(
    state: LoginUiState,
    sessionExpired: Boolean,
    password: TextFieldState = rememberTextFieldState(),
    onEmailChange: (String) -> Unit,
    onPasswordEdited: () -> Unit,
    onSubmit: () -> Unit,
    onToggleMode: () -> Unit,
) {
    LaunchedEffect(password) {
        snapshotFlow { password.text.toString() }.drop(1).collect { onPasswordEdited() }
    }
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().imePadding()) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(24.dp),
            ) {
                Text(Strings.appName, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
                if (sessionExpired) {
                    Text(Strings.sessionExpired, style = MaterialTheme.typography.bodyMedium)
                }
                OutlinedTextField(
                    value = state.email,
                    onValueChange = onEmailChange,
                    label = { Text(Strings.email) },
                    singleLine = true,
                    enabled = !state.busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedSecureTextField(
                    state = password,
                    label = { Text(Strings.password) },
                    enabled = !state.busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    onKeyboardAction = { onSubmit() },
                    modifier = Modifier.fillMaxWidth(),
                )
                state.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                Button(onClick = onSubmit, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                    if (state.busy) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    } else {
                        Text(if (state.registering) Strings.register else Strings.signIn)
                    }
                }
                TextButton(onClick = onToggleMode, enabled = !state.busy) {
                    Text(if (state.registering) Strings.switchToSignIn else Strings.switchToRegister)
                }
            }
        }
    }
}
