package com.odyssey.fitnessapp.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.odyssey.fitnessapp.ui.Strings
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** "‹ Azi ›": moves a day back or forward, never past [today]. */
@Composable
fun DayStepper(day: LocalDate, today: LocalDate, onChange: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        IconButton(onClick = { onChange(day.minus(DatePeriod(days = 1))) }) {
            Icon(AppIcons.ChevronLeft, contentDescription = Strings.previousDay)
        }
        Text(day.dayLabel(today))
        IconButton(onClick = { onChange(day.plus(DatePeriod(days = 1))) }, enabled = day < today) {
            Icon(AppIcons.ChevronRight, contentDescription = Strings.nextDay)
        }
    }
}
