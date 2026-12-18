package com.odyssey.fitnessapp.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.FieldCaption
import com.odyssey.fitnessapp.ui.components.GhostButton
import com.odyssey.fitnessapp.ui.components.PrimaryButton
import com.odyssey.fitnessapp.ui.components.Wordmark
import com.odyssey.fitnessapp.ui.theme.LocalReducedMotion
import com.odyssey.fitnessapp.ui.theme.Motion
import com.odyssey.fitnessapp.ui.theme.Space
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
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = Space.lg, vertical = Space.xl),
            ) {
                // The helmet rises into place once, on arrival (already in place under reduced motion).
                val reducedMotion = LocalReducedMotion.current
                val appear = remember { Animatable(if (reducedMotion) 1f else 0f) }
                LaunchedEffect(Unit) { appear.animateTo(1f, tween(Motion.SLOW * 2, easing = Motion.Settle)) }
                Wordmark(
                    helmetSize = 88.dp,
                    modifier = Modifier.graphicsLayer {
                        alpha = appear.value
                        translationY = (1f - appear.value) * 24.dp.toPx()
                    },
                )
                Spacer(Modifier.height(Space.xs))
                Text(
                    Strings.tagline,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(Space.xl))
                if (sessionExpired) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth().padding(bottom = Space.md),
                    ) {
                        Text(
                            Strings.sessionExpired,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(Space.sm),
                        )
                    }
                }
                Text(
                    if (state.registering) Strings.register else Strings.signIn,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth().padding(bottom = Space.sm),
                )
                // Captions above the fields, as in every form of the app.
                FieldCaption(Strings.email, Modifier.fillMaxWidth().padding(bottom = Space.xxs))
                OutlinedTextField(
                    value = state.email,
                    onValueChange = onEmailChange,
                    singleLine = true,
                    enabled = !state.busy,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next,
                        autoCorrectEnabled = false,
                    ),
                    // Password managers fill these (autofill hints), so nobody has to type them.
                    modifier = Modifier.fillMaxWidth().semantics {
                        contentType = ContentType.EmailAddress
                        contentDescription = Strings.email
                    },
                )
                Spacer(Modifier.height(Space.sm))
                var showPassword by remember { mutableStateOf(false) }
                FieldCaption(Strings.password, Modifier.fillMaxWidth().padding(bottom = Space.xxs))
                OutlinedSecureTextField(
                    state = password,
                    enabled = !state.busy,
                    textObfuscationMode = if (showPassword) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                if (showPassword) AppIcons.VisibilityOff else AppIcons.Visibility,
                                contentDescription = if (showPassword) Strings.hidePassword else Strings.showPassword,
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    onKeyboardAction = { onSubmit() },
                    modifier = Modifier.fillMaxWidth().semantics {
                        contentType = if (state.registering) ContentType.NewPassword else ContentType.Password
                        contentDescription = Strings.password
                    },
                )
                AnimatedVisibility(state.error != null) {
                    Text(
                        state.error.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        // Read out when it appears, without moving focus off the field.
                        modifier = Modifier.fillMaxWidth().padding(top = Space.sm).semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                Spacer(Modifier.height(Space.lg))
                PrimaryButton(
                    text = if (state.registering) Strings.register else Strings.signIn,
                    onClick = onSubmit,
                    loading = state.busy,
                )
                Spacer(Modifier.height(Space.xs))
                GhostButton(
                    if (state.registering) Strings.switchToSignIn else Strings.switchToRegister,
                    onToggleMode,
                    enabled = !state.busy,
                )
            }
        }
    }
}
