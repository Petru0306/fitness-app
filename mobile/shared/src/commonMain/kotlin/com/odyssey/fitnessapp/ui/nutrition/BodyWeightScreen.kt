package com.odyssey.fitnessapp.ui.nutrition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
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
import com.odyssey.fitnessapp.domain.formatSignedHundredths
import com.odyssey.fitnessapp.domain.parseHundredths
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.ConfirmDialog
import com.odyssey.fitnessapp.ui.components.DayStepper
import com.odyssey.fitnessapp.ui.components.EditDialogButtons
import com.odyssey.fitnessapp.ui.components.EmptyState
import com.odyssey.fitnessapp.ui.components.FieldCaption
import com.odyssey.fitnessapp.ui.components.GroupedRow
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.OdysseySegmented
import com.odyssey.fitnessapp.ui.components.PrimaryButton
import com.odyssey.fitnessapp.ui.components.SectionHeader
import com.odyssey.fitnessapp.ui.components.TrendChart
import com.odyssey.fitnessapp.ui.components.TrendPoint
import com.odyssey.fitnessapp.ui.components.dayLabel
import com.odyssey.fitnessapp.ui.theme.Space
import com.odyssey.fitnessapp.ui.theme.TabularNumbers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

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

/**
 * The scale over time: the period, its chart, the one action (weigh in), then every entry with its
 * change from the one before.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BodyWeightScreen(viewModel: BodyWeightViewModel, onBack: () -> Unit) {
    val points by viewModel.points.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    var range by remember { mutableStateOf(WeightRange.QUARTER) }
    var editing by remember { mutableStateOf<WeightEdit?>(null) }
    val today = viewModel.today()
    val logToday = {
        val latest = points?.lastOrNull()
        editing = WeightEdit(today, latest?.weightMilli, existing = latest?.day == today)
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(Strings.bodyWeight) }, navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        val all = points
        if (all == null) {
            Loading(Modifier.padding(padding))
            return@Scaffold
        }
        // No spacedBy: the entries touch, drawn as one card; the other items carry their own space.
        LazyColumn(
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.xs, bottom = Space.section),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            if (all.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        Strings.noBodyWeight,
                        title = Strings.noBodyWeightTitle,
                        actionLabel = Strings.logWeight,
                        onAction = logToday,
                        art = AppIcons.TrendingUp,
                    )
                }
                return@LazyColumn
            }
            item(key = "range") {
                OdysseySegmented(WeightRange.entries.map { it.label() }, range.ordinal, { range = WeightRange.entries[it] })
            }
            item(key = "chart") {
                val start = range.days?.let { today.minus(DatePeriod(days = it - 1)) }
                val visible = if (start == null) all else all.filter { it.day >= start }
                OdysseyCard(Modifier.fillMaxWidth().padding(top = Space.sm)) {
                    WeightChart(visible, start ?: all.first().day, today, unit)
                }
            }
            item(key = "log") {
                PrimaryButton(
                    Strings.logWeight,
                    logToday,
                    modifier = Modifier.fillMaxWidth().padding(top = Space.sm),
                    icon = AppIcons.Add,
                )
            }
            item(key = "entries") { SectionHeader(Strings.entries, Modifier.padding(top = Space.md, bottom = Space.xs)) }
            itemsIndexed(all.asReversed(), key = { _, it -> it.day.toString() }) { index, point ->
                val previous = all.getOrNull(all.lastIndex - index - 1)
                GroupedRow(
                    first = index == 0,
                    last = index == all.lastIndex,
                    onClick = { editing = WeightEdit(point.day, point.weightMilli, existing = true) },
                ) {
                    Text(point.day.dayLabel(today), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(unit.format(point.weightMilli), style = MaterialTheme.typography.titleSmall.merge(TabularNumbers))
                        if (previous != null) {
                            Text(
                                // Between the values as shown, so the list always adds up.
                                formatSignedHundredths(unit.fromMilli(point.weightMilli) - unit.fromMilli(previous.weightMilli)),
                                style = MaterialTheme.typography.bodySmall.merge(TabularNumbers),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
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
private fun WeightChart(points: List<BodyWeightPoint>, start: LocalDate, end: LocalDate, unit: WeightUnit) {
    TrendChart(
        points = points.map { TrendPoint(it.day, unit.fromMilli(it.weightMilli)) },
        start = start,
        end = end,
        unitLabel = unit.label,
        title = Strings.bodyWeight,
        emptyText = Strings.noEntriesInRange,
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
    val wrong = text.isNotEmpty() && !valid

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (edit.existing) Strings.editBodyWeight else Strings.logWeight) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                if (edit.existing) {
                    Text(day.dayLabel(today), style = MaterialTheme.typography.bodyLarge)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FieldCaption(Strings.day, Modifier.weight(1f))
                        DayStepper(day, today, onChange = { day = it })
                    }
                }
                Column {
                    FieldCaption(Strings.weightIn(unit.label), Modifier.padding(bottom = Space.xxs))
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        isError = wrong,
                        supportingText = if (wrong) ({ Text(Strings.bodyWeightInvalid) }) else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = Strings.weightField(unit.label) },
                    )
                }
            }
        },
        confirmButton = {
            EditDialogButtons(
                onSave = { milli?.let { onSave(day, it) } },
                onDismiss = onDismiss,
                saveEnabled = valid,
                onDelete = if (edit.existing) ({ confirmDelete = true }) else null,
            )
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
