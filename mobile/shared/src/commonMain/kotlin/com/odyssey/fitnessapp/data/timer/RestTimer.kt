package com.odyssey.fitnessapp.data.timer

import com.odyssey.fitnessapp.core.instantFromEpochMicros
import com.odyssey.fitnessapp.core.toEpochMicros
import com.odyssey.fitnessapp.data.local.LocalDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

data class RestTimerState(val endsAt: Instant, val totalSeconds: Int, val exerciseName: String)

/**
 * The rest countdown between sets. Its end time is persisted, so the countdown survives the app
 * being killed mid-workout; the end alert is delegated to the platform [RestAlarm].
 */
class RestTimer(
    private val database: LocalDatabase,
    private val alarm: RestAlarm,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.System,
) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow<RestTimerState?>(null)
    val state: StateFlow<RestTimerState?> = _state.asStateFlow()
    private var expiry: Job? = null

    val canAlertOnTime: Boolean get() = alarm.canAlertOnTime

    fun requestOnTimePermission() = alarm.requestOnTimePermission()

    suspend fun restore() = mutex.withLock {
        val stored = withContext(database.io) { database.db.localStateQueries.selectValue(KEY).executeAsOneOrNull() }
        val parsed = stored?.let(::decode)
        if (parsed != null && parsed.endsAt > clock.now()) set(parsed) else clearLocked()
    }

    suspend fun start(seconds: Int, exerciseName: String) = mutex.withLock {
        if (seconds <= 0) {
            clearLocked()
            return@withLock
        }
        set(RestTimerState(clock.now() + seconds.seconds, seconds, exerciseName))
    }

    /** +/- some seconds on the running countdown (e.g. +15 s); ending it if it drops to zero. */
    suspend fun adjust(deltaSeconds: Int) = mutex.withLock {
        val current = _state.value ?: return@withLock
        val endsAt = current.endsAt + deltaSeconds.seconds
        if (endsAt <= clock.now()) clearLocked()
        else set(current.copy(endsAt = endsAt, totalSeconds = (current.totalSeconds + deltaSeconds).coerceAtLeast(1)))
    }

    suspend fun skip() = mutex.withLock { clearLocked() }

    private suspend fun set(value: RestTimerState) {
        withContext(database.io) { database.db.localStateQueries.putValue(KEY, encode(value)) }
        alarm.schedule(value.endsAt, value.exerciseName)
        _state.value = value
        expiry?.cancel()
        expiry = scope.launch {
            delay(value.endsAt - clock.now())
            mutex.withLock {
                if (_state.value == value) {
                    expiry = null // this job: clearLocked must not cancel it before the state is saved
                    clearLocked(cancelAlarm = false)
                }
            }
        }
    }

    /** [cancelAlarm] is false when the countdown simply ran out: the alert must still go off. */
    private suspend fun clearLocked(cancelAlarm: Boolean = true) {
        expiry?.cancel()
        expiry = null
        if (cancelAlarm) alarm.cancel()
        _state.value = null
        withContext(database.io) { database.db.localStateQueries.putValue(KEY, "") }
    }

    private fun encode(s: RestTimerState) = "${s.endsAt.toEpochMicros()}|${s.totalSeconds}|${s.exerciseName}"

    private fun decode(value: String): RestTimerState? {
        val parts = value.split('|', limit = 3)
        if (parts.size != 3) return null
        val endsAt = parts[0].toLongOrNull() ?: return null
        val total = parts[1].toIntOrNull() ?: return null
        return RestTimerState(instantFromEpochMicros(endsAt), total, parts[2])
    }

    private companion object {
        const val KEY = "rest_timer"
    }
}
