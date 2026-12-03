package com.odyssey.fitnessapp.data.repository

import com.odyssey.fitnessapp.core.nowMicros
import kotlin.time.Clock

/**
 * The modifiedAt for a new local change: "now", but always later than the previous one. Two edits
 * in the same microsecond would otherwise carry equal stamps, and the server treats an equal
 * stamp as a re-send of a change it already has — silently dropping the second edit.
 */
internal fun Clock.nextStamp(previous: Long?): Long {
    val now = nowMicros()
    return if (previous != null && now <= previous) previous + 1 else now
}
