package com.odyssey.fitnessapp.core

import kotlin.math.roundToLong

/** The API carries kg with up to 3 decimals; locally they are stored exactly as grams (kg x 1000). */
fun kgToMilli(kg: Double): Long = (kg * 1000.0).roundToLong()

fun milliToKg(milli: Long): Double = milli / 1000.0

/** Nutrition values travel with 2 decimals; locally they are stored exactly as x100 longs. */
fun toX100(value: Double): Long = (value * 100.0).roundToLong()

fun fromX100(x100: Long): Double = x100 / 100.0

/** Body measurements: 4 decimals on the wire (cm or %), e4 longs locally. */
fun toE4(value: Double): Long = (value * 10_000.0).roundToLong()

fun fromE4(e4: Long): Double = e4 / 10_000.0
