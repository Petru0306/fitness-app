package com.odyssey.fitnessapp.data.auth

import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.remote.ApiException
import com.odyssey.fitnessapp.data.remote.AuthResponseDto
import com.odyssey.fitnessapp.data.remote.FitnessApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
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

/**
 * What the token store holds: the short-lived access token and the refresh token that renews it.
 * Stored as JSON; a bare token is what versions before refresh tokens stored.
 */
@Serializable
internal data class StoredSession(val access: String, val refresh: String? = null) {
    fun encode(): String = Json.encodeToString(this)

    companion object {
        fun decode(stored: String): StoredSession =
            if (stored.trimStart().startsWith("{")) runCatching { Json.decodeFromString<StoredSession>(stored) }.getOrElse { StoredSession(stored) }
            else StoredSession(stored)
    }
}

class AuthRepository(
    private val tokenStore: TokenStore,
    private val database: LocalDatabase,
    /** Outlives the screen that signs out, so telling the server isn't cancelled with it. */
    private val backgroundScope: CoroutineScope? = null,
) {
    private val mutex = Mutex()
    /** Serializes refreshes: requests rejected together share one refresh. */
    private val refreshMutex = Mutex()
    private var cached: StoredSession? = null
    private val _state = MutableStateFlow<AuthState>(AuthState.Unknown)
    val state: StateFlow<AuthState> = _state.asStateFlow()

    /** Set after construction: the API itself needs [currentToken], so the two can't be built in one step. */
    lateinit var api: FitnessApi

    suspend fun restore() = mutex.withLock {
        cached = tokenStore.read()?.let(StoredSession::decode)
        val profile = database.profile()
        _state.value = when {
            cached != null && profile != null -> AuthState.SignedIn(profile.email)
            profile != null -> AuthState.SessionExpired
            else -> AuthState.SignedOut
        }
    }

    suspend fun currentToken(): String? = mutex.withLock { cached?.access }

    suspend fun login(email: String, password: String) = signIn(api.login(email.trim(), password))

    suspend fun register(email: String, password: String) = signIn(api.register(email.trim(), password))

    /**
     * Called by the API when the server rejected [rejected] (normally: the access token expired).
     * Returns true when a newer access token is available to retry with. False means the session
     * can't be renewed and the user must sign in again. Network failures propagate as
     * [com.odyssey.fitnessapp.data.remote.ApiException], so being offline doesn't sign anyone out.
     */
    suspend fun refreshAfterRejection(rejected: String): Boolean = refreshMutex.withLock {
        val session = mutex.withLock { cached } ?: return false
        if (session.access != rejected) return true // another request refreshed meanwhile
        val refresh = session.refresh ?: return false
        val renewed = try {
            api.refresh(refresh)
        } catch (e: ApiException.Unauthorized) {
            return false
        }
        mutex.withLock {
            // Signed out (or into another account) while the request was in flight: drop the answer.
            if (cached?.refresh != refresh) return cached != null
            val next = StoredSession(renewed.token, renewed.refreshToken ?: refresh)
            tokenStore.write(next.encode())
            cached = next
        }
        true
    }

    /** Called when the server rejects the session mid-use and it can't be renewed. */
    suspend fun onUnauthorized() = mutex.withLock {
        cached = null
        tokenStore.clear()
        _state.value = AuthState.SessionExpired
    }

    /**
     * Signs out and, when [discardLocalData] is set, wipes this device's copy of the account.
     * Unsynced changes would be lost, so the UI must warn before passing true with pending changes.
     * The server is told (best effort) so this device's refresh token stops working.
     */
    suspend fun signOut(discardLocalData: Boolean) {
        val refresh = mutex.withLock {
            val refresh = cached?.refresh
            cached = null
            tokenStore.clear()
            if (discardLocalData) database.wipe()
            _state.value = AuthState.SignedOut
            refresh
        } ?: return
        val tellServer: suspend () -> Unit = {
            try {
                api.logout(refresh)
            } catch (e: ApiException) {
                // Offline or server down: the token simply expires unused.
            }
        }
        backgroundScope?.launch { tellServer() } ?: tellServer()
    }

    private suspend fun signIn(response: AuthResponseDto) = mutex.withLock {
        // The token is passed explicitly: going through the API's token provider would call
        // currentToken(), which waits on this mutex (not reentrant) — a deadlock.
        val user = api.currentUser(response.token)
        // Another account's data (and its unsynced changes) must never leak into this one.
        val previous = database.profile()
        if (previous != null && previous.id != user.id) database.wipe()
        database.saveProfile(user.id, user.email, user.weightUnit)
        val session = StoredSession(response.token, response.refreshToken)
        tokenStore.write(session.encode())
        // Published last, so a sync can never run with this token against the previous account's data.
        cached = session
        _state.value = AuthState.SignedIn(user.email)
    }
}
