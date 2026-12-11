package com.odyssey.fitnessapp.ui.components

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration
import kotlin.time.Instant

private val months = listOf("ian", "feb", "mar", "apr", "mai", "iun", "iul", "aug", "sep", "oct", "noi", "dec")
private val weekdays = listOf("Luni", "Marți", "Miercuri", "Joi", "Vineri", "Sâmbătă", "Duminică")

private fun Instant.local(): LocalDateTime = toLocalDateTime(TimeZone.currentSystemDefault())

/** "12 nov" */
fun Instant.shortDate(): String = local().let { "${it.day} ${months[it.month.ordinal]}" }

/** "Joi, 12 nov 2026 · 18:05" */
fun Instant.longDateTime(): String = local().let {
    "${weekdays[it.dayOfWeek.ordinal]}, ${it.day} ${months[it.month.ordinal]} ${it.year} · " +
        "${it.hour.toString().padStart(2, '0')}:${it.minute.toString().padStart(2, '0')}"
}

/** "1:05:09" / "42:10" */
fun Duration.clock(): String {
    val total = inWholeSeconds.coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    val mm = m.toString().padStart(2, '0')
    val ss = s.toString().padStart(2, '0')
    return if (h > 0) "$h:$mm:$ss" else "$m:$ss"
}

/** "12 450": whole numbers with a thin space between thousands (Romanian style). */
fun groupThousands(value: Long): String {
    val digits = kotlin.math.abs(value).toString()
    val grouped = digits.reversed().chunked(3).joinToString("\u202F").reversed()
    return if (value < 0) "-$grouped" else grouped
}

/** "1 h 5 min" / "42 min" */
fun Duration.humanize(): String {
    val minutes = inWholeMinutes.coerceAtLeast(0)
    return if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
}

/** "dec" */
fun LocalDate.monthShort(): String = months[month.ordinal]

/** "12 nov" */
fun LocalDate.shortDate(): String = "$day ${months[month.ordinal]}"

/** "Joi, 12 nov" (with the year when it isn't [currentYear]). */
fun LocalDate.weekdayDate(currentYear: Int): String =
    "${weekdays[dayOfWeek.ordinal]}, ${shortDate()}" + if (year != currentYear) " $year" else ""

/** "Azi" / "Ieri" / "Mâine" / "Joi, 12 nov" (with the year when it isn't this year). */
fun LocalDate.dayLabel(today: LocalDate): String = when (daysUntil(today)) {
    0 -> com.odyssey.fitnessapp.ui.Strings.today
    1 -> com.odyssey.fitnessapp.ui.Strings.yesterday
    -1 -> com.odyssey.fitnessapp.ui.Strings.tomorrow
    else -> "${weekdays[dayOfWeek.ordinal]}, ${shortDate()}" + if (year != today.year) " $year" else ""
}
