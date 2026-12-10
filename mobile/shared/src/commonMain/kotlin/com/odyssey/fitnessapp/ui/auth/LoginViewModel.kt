package com.odyssey.fitnessapp.ui.auth

import androidx.compose.foundation.text.input.TextFieldState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.auth.AuthRepository
import com.odyssey.fitnessapp.data.remote.ApiException
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.ui.Strings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val email: String = "",
    val registering: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
)

class LoginViewModel(
    private val auth: AuthRepository,
    private val sync: SyncCoordinator,
) : ViewModel() {

    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    /** Held as editor state (not in [LoginUiState]) because secure text fields edit it in place. */
    val password = TextFieldState()

    fun onEmailChange(value: String) = _state.update { it.copy(email = value, error = null) }

    fun onPasswordEdited() = _state.update { it.copy(error = null) }

    fun toggleMode() = _state.update { it.copy(registering = !it.registering, error = null) }

    fun submit() {
        val current = _state.value
        if (current.busy) return
        val password = password.text.toString()
        val error = when {
            current.email.isBlank() -> Strings.errorEmailRequired
            current.registering && password.length < MIN_PASSWORD_LENGTH -> Strings.errorPasswordTooShort
            password.isEmpty() -> Strings.errorPasswordTooShort
            else -> null
        }
        if (error != null) {
            _state.update { it.copy(error = error) }
            return
        }

        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                if (current.registering) auth.register(current.email, password)
                else auth.login(current.email, password)
                sync.requestSync()
            } catch (e: ApiException) {
                _state.update { it.copy(error = messageFor(e)) }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private fun messageFor(e: ApiException): String = when (e) {
        is ApiException.InvalidCredentials, is ApiException.Unauthorized -> Strings.errorInvalidCredentials
        is ApiException.EmailTaken -> Strings.errorEmailTaken
        is ApiException.RegistrationClosed -> Strings.errorRegistrationClosed
        is ApiException.TooManyAttempts -> Strings.errorTooManyAttempts(e.retryAfterSeconds)
        is ApiException.Validation -> Strings.errorInvalidInput
        is ApiException.Network -> Strings.errorOffline
        is ApiException.Server -> Strings.errorServer
    }

    private companion object {
        /** Mirrors the backend's RegisterRequest constraint. */
        const val MIN_PASSWORD_LENGTH = 8
    }
}
