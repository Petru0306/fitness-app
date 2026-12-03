package com.odyssey.fitnessapp.data.auth

import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.remote.FitnessApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface AuthState {
    /** Startup: the stored token has not been read yet. */
    data object Unknown : AuthState

    data object SignedOut : AuthState

    /**
     * The token expired or was rejected. Local data (including unsynced changes) is kept, so
     * signing back in with the same account loses nothing.
     */
    data object SessionExpired : AuthState

    data class SignedIn(val email: String) : AuthState
}

class AuthRepository(
    private val tokenStore: TokenStore,
    private val database: LocalDatabase,
) {
    private val mutex = Mutex()
    private var cachedToken: String? = null
    private val _state = MutableStateFlow<AuthState>(AuthState.Unknown)
    val state: StateFlow<AuthState> = _state.asStateFlow()

    /** Set after construction: the API itself needs [currentToken], so the two can't be built in one step. */
    lateinit var api: FitnessApi

    suspend fun restore() = mutex.withLock {
        cachedToken = tokenStore.read()
        val profile = database.profile()
        _state.value = when {
            cachedToken != null && profile != null -> AuthState.SignedIn(profile.email)
            profile != null -> AuthState.SessionExpired
            else -> AuthState.SignedOut
        }
    }

    suspend fun currentToken(): String? = mutex.withLock { cachedToken }

    suspend fun login(email: String, password: String) = signIn(api.login(email.trim(), password))

    suspend fun register(email: String, password: String) = signIn(api.register(email.trim(), password))

    /** Called when the server rejects the token mid-session (e.g. it expired). */
    suspend fun onUnauthorized() = mutex.withLock {
        cachedToken = null
        tokenStore.clear()
        _state.value = AuthState.SessionExpired
    }

    /**
     * Signs out and, when [discardLocalData] is set, wipes this device's copy of the account.
     * Unsynced changes would be lost, so the UI must warn before passing true with pending changes.
     */
    suspend fun signOut(discardLocalData: Boolean) = mutex.withLock {
        cachedToken = null
        tokenStore.clear()
        if (discardLocalData) database.wipe()
        _state.value = AuthState.SignedOut
    }

    private suspend fun signIn(token: String) = mutex.withLock {
        // The token is passed explicitly: going through the API's token provider would call
        // currentToken(), which waits on this mutex (not reentrant) — a deadlock.
        val user = api.currentUser(token)
        // Another account's data (and its unsynced changes) must never leak into this one.
        val previous = database.profile()
        if (previous != null && previous.id != user.id) database.wipe()
        database.saveProfile(user.id, user.email, user.weightUnit)
        tokenStore.write(token)
        // Published last, so a sync can never run with this token against the previous account's data.
        cachedToken = token
        _state.value = AuthState.SignedIn(user.email)
    }
}
