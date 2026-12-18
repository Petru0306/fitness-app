package com.odyssey.fitnessapp.ui.nutrition

import com.odyssey.fitnessapp.ui.theme.Space
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.OdysseyFilterChip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.BodyWeightPoint
import com.odyssey.fitnessapp.data.repository.BodyWeightRepository
import com.odyssey.fitnessapp.data.repository.NutritionRepository
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.domain.WeightUnit
import com.odyssey.fitnessapp.domain.formatHundredths
import com.odyssey.fitnessapp.domain.parseHundredths
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.ConfirmDialog
import com.odyssey.fitnessapp.ui.components.EmptyState
import com.odyssey.fitnessapp.ui.components.TrendChart
import com.odyssey.fitnessapp.ui.components.TrendPoint
import com.odyssey.fitnessapp.ui.components.dayLabel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

enum class WeightRange(val days: Int?) { MONTH(30), QUARTER(91), YEAR(365), ALL(null) }

class BodyWeightViewModel(
    private val bodyWeight: BodyWeightRepository,
    private val nutrition: NutritionRepository,
    profile: ProfileRepository,
    private val sync: SyncCoordinator,
) : ViewModel() {
    val points: StateFlow<List<BodyWeightPoint>?> = bodyWeight.observeDaily()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val unit: StateFlow<WeightUnit> = profile.observeWeightUnit()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.KG)

    fun today(): LocalDate = nutrition.today()

    fun isValid(weightMilli: Long) = bodyWeight.isValid(weightMilli)

    fun log(day: LocalDate, weightMilli: Long) {
        viewModelScope.launch {
            bodyWeight.log(day, weightMilli)
            sync.requestSync()
        }
    }

    fun delete(day: LocalDate) {
        viewModelScope.launch {
            bodyWeight.delete(day)
            sync.requestSync()
        }
    }
}

/** The dialog's subject: a new weight (day can be changed) or an existing day's weight. */
private data class WeightEdit(val day: LocalDate, val weightMilli: Long?, val existing: Boolean)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BodyWeightScreen(viewModel: BodyWeightViewModel, onBack: () -> Unit) {
    val points by viewModel.points.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    var range by remember { mutableStateOf(WeightRange.QUARTER) }
    var editing by remember { mutableStateOf<WeightEdit?>(null) }
    val today = viewModel.today()

    Scaffold(
        topBar = { TopAppBar(title = { Text(Strings.bodyWeight) }, navigationIcon = { BackButton(onBack) }) },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                val todays = points?.lastOrNull()?.takeIf { it.day == today }
                editing = WeightEdit(today, todays?.weightMilli ?: points?.lastOrNull()?.weightMilli, existing = todays != null)
            }) { Icon(AppIcons.Add, contentDescription = Strings.logWeight) }
        },
    ) { padding ->
        val all = points.orEmpty()
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            if (points != null && all.isEmpty()) {
                item { EmptyState(Strings.noBodyWeight, title = Strings.noBodyWeightTitle, art = AppIcons.TrendingUp) }
            }
            if (all.isNotEmpty()) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                        WeightRange.entries.forEach { r ->
                            OdysseyFilterChip(selected = range == r, onClick = { range = r }, label = r.label())
                        }
                    }
                }
                item {
                    val start = range.days?.let { today.minus(DatePeriod(days = it - 1)) }
                    val visible = if (start == null) all else all.filter { it.day >= start }
                    OdysseyCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues()) {
                        WeightChart(visible, start ?: all.first().day, today, unit, Modifier.padding(Space.md))
                    }
                }
                item {
                    Text(Strings.entries, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = Space.xs))
                }
                items(all.asReversed(), key = { it.day.toString() }) { point ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                            .clickable { editing = WeightEdit(point.day, point.weightMilli, existing = true) }
                            .padding(vertical = Space.sm),
                    ) {
                        Text(point.day.dayLabel(today), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(unit.format(point.weightMilli), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }

    editing?.let { edit ->
        WeightDialog(
            edit = edit,
            unit = unit,
            today = today,
            isValid = viewModel::isValid,
            onSave = { day, milli ->
                viewModel.log(day, milli)
                editing = null
            },
            onDelete = { day ->
                viewModel.delete(day)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
}

private fun WeightRange.label() = when (this) {
    WeightRange.MONTH -> Strings.range1m
    WeightRange.QUARTER -> Strings.range3m
    WeightRange.YEAR -> Strings.range1y
    WeightRange.ALL -> Strings.rangeAll
}

@Composable
private fun WeightChart(points: List<BodyWeightPoint>, start: LocalDate, end: LocalDate, unit: WeightUnit, modifier: Modifier) {
    TrendChart(
        points = points.map { TrendPoint(it.day, unit.fromMilli(it.weightMilli)) },
        start = start,
        end = end,
        unitLabel = unit.label,
        title = Strings.bodyWeight,
        emptyText = Strings.noBodyWeight,
        modifier = modifier,
    )
}

@Composable
private fun WeightDialog(
    edit: WeightEdit,
    unit: WeightUnit,
    today: LocalDate,
    isValid: (Long) -> Boolean,
    onSave: (LocalDate, Long) -> Unit,
    onDelete: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    var day by remember { mutableStateOf(edit.day) }
    var text by remember { mutableStateOf(edit.weightMilli?.let { formatHundredths(unit.fromMilli(it)) }.orEmpty()) }
    var confirmDelete by remember { mutableStateOf(false) }
    val milli = parseHundredths(text)?.let(unit::toMilli)
    val valid = milli != null && isValid(milli)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Strings.logWeight) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Strings.day, modifier = Modifier.weight(1f))
                    if (!edit.existing) {
                        IconButton(onClick = { day = day.minus(DatePeriod(days = 1)) }) {
                            Icon(AppIcons.ChevronLeft, contentDescription = Strings.previousDay)
                        }
                    }
                    Text(day.dayLabel(today))
                    if (!edit.existing) {
                        IconButton(onClick = { day = day.plus(DatePeriod(days = 1)) }, enabled = day < today) {
                            Icon(AppIcons.ChevronRight, contentDescription = Strings.nextDay)
                        }
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    suffix = { Text(unit.label) },
                    isError = text.isNotEmpty() && !valid,
                    supportingText = { if (text.isNotEmpty() && !valid) Text(Strings.bodyWeightInvalid) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { milli?.let { onSave(day, it) } }, enabled = valid) { Text(Strings.save) }
        },
        dismissButton = {
            Row {
                if (edit.existing) {
                    TextButton(onClick = { confirmDelete = true }) { Text(Strings.delete, color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text(Strings.cancel) }
            }
        },
    )

    if (confirmDelete) {
        ConfirmDialog(
            title = Strings.deleteWeightTitle,
            text = "${day.dayLabel(today)}: ${edit.weightMilli?.let(unit::format).orEmpty()}",
            confirmLabel = Strings.delete,
            onConfirm = { onDelete(day) },
            onDismiss = { confirmDelete = false },
        )
    }
}
