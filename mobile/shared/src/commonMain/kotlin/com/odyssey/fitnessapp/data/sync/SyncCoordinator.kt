package com.odyssey.fitnessapp.data.sync

import com.odyssey.fitnessapp.data.auth.AuthRepository
import com.odyssey.fitnessapp.data.remote.ApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SyncStatus {
    data object Idle : SyncStatus
    data object Running : SyncStatus

    /** Last sync succeeded; [rejected] lists local changes the server refused. */
    data class UpToDate(val rejected: List<RejectedChange>) : SyncStatus

    /** No connection: local data is shown and changes stay queued. */
    data object Offline : SyncStatus

    data class Failed(val message: String) : SyncStatus
}

/**
 * Serialises sync requests from anywhere in the app (start-up, pull-to-refresh, after a local
 * edit). Requests made while a sync runs collapse into one follow-up sync.
 */
class SyncCoordinator(
    scope: CoroutineScope,
    private val engine: SyncEngine,
    private val auth: AuthRepository,
) {
    private val requests = Channel<Unit>(Channel.CONFLATED)
    private val _status = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    init {
        scope.launch {
            for (request in requests) runOnce()
        }
    }

    fun requestSync() {
        requests.trySend(Unit)
    }

    private suspend fun runOnce() {
        _status.value = SyncStatus.Running
        _status.value = try {
            SyncStatus.UpToDate(engine.sync().rejected)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException.Unauthorized) {
            auth.onUnauthorized()
            SyncStatus.Idle
        } catch (e: ApiException.Network) {
            SyncStatus.Offline
        } catch (e: ApiException) {
            SyncStatus.Failed(e.message ?: "Sync failed")
        }
    }
}
