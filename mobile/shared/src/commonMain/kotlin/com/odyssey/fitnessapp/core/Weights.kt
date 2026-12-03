package com.odyssey.fitnessapp.core

import kotlin.math.roundToLong

/** The API carries kg with up to 3 decimals; locally they are stored exactly as grams (kg x 1000). */
fun kgToMilli(kg: Double): Long = (kg * 1000.0).roundToLong()

fun milliToKg(milli: Long): Double = milli / 1000.0
