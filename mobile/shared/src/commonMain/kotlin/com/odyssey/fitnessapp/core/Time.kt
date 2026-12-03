package com.odyssey.fitnessapp.core

import kotlin.time.Clock
import kotlin.time.Instant

/**
 * All stored timestamps are epoch microseconds: the server keeps microsecond precision, so a
 * finer local value would never compare equal to the server's copy of the same change.
 */
fun Instant.toEpochMicros(): Long = epochSeconds * 1_000_000L + nanosecondsOfSecond / 1_000

fun instantFromEpochMicros(micros: Long): Instant =
    Instant.fromEpochSeconds(micros.floorDiv(1_000_000L), micros.mod(1_000_000L) * 1_000L)

fun Clock.nowMicros(): Long = now().toEpochMicros()
