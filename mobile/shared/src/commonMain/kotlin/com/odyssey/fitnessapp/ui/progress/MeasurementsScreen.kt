package com.odyssey.fitnessapp.ui.progress

import com.odyssey.fitnessapp.ui.theme.Space
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.heightIn
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.MeasurementPoint
import com.odyssey.fitnessapp.data.repository.MeasurementRepository
import com.odyssey.fitnessapp.data.repository.MeasurementTypeItem
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.domain.MeasurementDisplay
import com.odyssey.fitnessapp.domain.MeasurementUnit
import com.odyssey.fitnessapp.domain.WeightUnit
import com.odyssey.fitnessapp.domain.formatHundredths
import com.odyssey.fitnessapp.domain.parseHundredths
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.ConfirmDialog
import com.odyssey.fitnessapp.ui.components.DayStepper
import com.odyssey.fitnessapp.ui.components.EmptyState
import com.odyssey.fitnessapp.ui.components.TrendChart
import com.odyssey.fitnessapp.ui.components.TrendPoint
import com.odyssey.fitnessapp.ui.components.dayLabel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** A type with its values (one per day, oldest first). */
data class MeasurementSeries(val type: MeasurementTypeItem, val points: List<MeasurementPoint>)

class MeasurementsViewModel(
    private val measurements: MeasurementRepository,
    profile: ProfileRepository,
    private val sync: SyncCoordinator,
    val today: () -> LocalDate,
) : ViewModel() {
    val series: StateFlow<List<MeasurementSeries>?> =
        combine(measurements.observeTypes(), measurements.observeDaily()) { types, values ->
            types.map { MeasurementSeries(it, values[it.id].orEmpty()) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val unit: StateFlow<WeightUnit> = profile.observeWeightUnit()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.KG)

    fun isValidName(name: String) = measurements.validateTypeName(name)

    fun saveDay(day: LocalDate, values: Map<String, Long?>, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            measurements.saveDay(day, values)
            sync.requestSync()
            onDone()
        }
    }

    fun delete(typeId: String, day: LocalDate) {
        viewModelScope.launch {
            measurements.delete(typeId, day)
            sync.requestSync()
        }
    }

    fun saveType(id: String?, name: String, unit: MeasurementUnit) {
        viewModelScope.launch {
            measurements.saveType(id, name, unit)
            sync.requestSync()
        }
    }

    fun deleteType(id: String, onDone: () -> Unit) {
        viewModelScope.launch {
            measurements.deleteType(id)
            sync.requestSync()
            onDone()
        }
    }
}

private fun MeasurementTypeItem.label() = Strings.measurementType(name, custom)

/** What a typed value means for [type]: null text = cleared, a value in range, or invalid. */
private sealed interface Parsed {
    data object Cleared : Parsed
    data class Value(val e4: Long) : Parsed
    data object Invalid : Parsed
}

private fun parse(text: String, type: MeasurementTypeItem, display: MeasurementDisplay): Parsed {
    if (text.isBlank()) return Parsed.Cleared
    val e4 = parseHundredths(text)?.let(display::toE4) ?: return Parsed.Invalid
    return if (type.unit.accepts(e4)) Parsed.Value(e4) else Parsed.Invalid
}

private fun rangeError(type: MeasurementTypeItem, display: MeasurementDisplay) =
    Strings.measurementInvalid(display.format(type.unit.minE4), display.format(type.unit.maxE4))

// ------------------------------------------------------------------ list

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeasurementsScreen(
    viewModel: MeasurementsViewModel,
    onLog: () -> Unit,
    onOpenType: (String) -> Unit,
    onBack: () -> Unit,
) {
    val series by viewModel.series.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    val today = viewModel.today()

    Scaffold(
        topBar = { TopAppBar(title = { Text(Strings.measurements) }, navigationIcon = { BackButton(onBack) }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onLog) { Icon(AppIcons.Add, contentDescription = Strings.logMeasurements) }
        },
    ) { padding ->
        val all = series.orEmpty()
        LazyColumn(contentPadding = PaddingValues(bottom = 88.dp), modifier = Modifier.fillMaxSize().padding(padding)) {
            if (series != null && all.none { it.points.isNotEmpty() }) {
                item { EmptyState(Strings.noMeasurements, title = Strings.noMeasurementsTitle, art = AppIcons.Ruler) }
            }
            items(all.filter { !it.type.custom }, key = { it.type.id }) { s ->
                SeriesRow(s, MeasurementDisplay.of(s.type.unit, unit), today) { onOpenType(s.type.id) }
            }
            item(key = "custom-header") {
                Text(
                    Strings.myMeasurements,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = Space.md, end = Space.md, top = Space.md, bottom = Space.xxs),
                )
            }
            items(all.filter { it.type.custom }, key = { it.type.id }) { s ->
                SeriesRow(s, MeasurementDisplay.of(s.type.unit, unit), today) { onOpenType(s.type.id) }
            }
            item(key = "custom-add") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { creating = true }.padding(Space.md),
                ) {
                    Icon(AppIcons.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(Strings.newMeasurementType, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = Space.md))
                }
            }
        }
    }

    if (creating) {
        TypeDialog(
            initial = null,
            isValid = viewModel::isValidName,
            onSave = { name, measurementUnit ->
                viewModel.saveType(null, name, measurementUnit)
                creating = false
            },
            onDismiss = { creating = false },
        )
    }
}

@Composable
private fun SeriesRow(series: MeasurementSeries, display: MeasurementDisplay, today: LocalDate, onClick: () -> Unit) {
    val latest = series.points.lastOrNull()
    val previous = series.points.getOrNull(series.points.lastIndex - 1)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = Space.md, vertical = Space.sm),
    ) {
        Column(Modifier.weight(1f)) {
            Text(series.type.label(), style = MaterialTheme.typography.bodyLarge)
            Text(
                latest?.day?.dayLabel(today) ?: Strings.notMeasuredYet,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (latest != null) {
            Column(horizontalAlignment = Alignment.End) {
                Text(display.format(latest.valueE4), style = MaterialTheme.typography.bodyLarge)
                if (previous != null) {
                    Text(
                        display.formatChange(latest.valueE4 - previous.valueE4),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ one day, all types

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeasurementEntryScreen(viewModel: MeasurementsViewModel, onDone: () -> Unit) {
    val series by viewModel.series.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    val today = viewModel.today()
    var day by remember { mutableStateOf(today) }
    // Typed text per type id; types not touched keep their stored value for the day.
    val texts = remember(day) { mutableStateMapOf<String, String>() }
    val all = series.orEmpty()

    fun stored(s: MeasurementSeries) = s.points.lastOrNull { it.day == day }?.valueE4
    fun textOf(s: MeasurementSeries, display: MeasurementDisplay) =
        texts[s.type.id] ?: stored(s)?.let { formatHundredths(display.fromE4(it)) }.orEmpty()

    val parsed = all.associate { s ->
        val display = MeasurementDisplay.of(s.type.unit, unit)
        s.type.id to parse(textOf(s, display), s.type, display)
    }
    val changes = all.mapNotNull { s ->
        if (s.type.id !in texts) return@mapNotNull null
        when (val p = parsed.getValue(s.type.id)) {
            Parsed.Cleared -> if (stored(s) != null) s.type.id to null else null
            is Parsed.Value -> if (p.e4 != stored(s)) s.type.id to p.e4 else null
            Parsed.Invalid -> null
        }
    }.toMap()
    val valid = parsed.values.none { it == Parsed.Invalid }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(Strings.logMeasurements) },
                navigationIcon = { BackButton(onDone) },
                actions = {
                    TextButton(onClick = { viewModel.saveDay(day, changes, onDone) }, enabled = valid && changes.isNotEmpty()) {
                        Text(Strings.save)
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Strings.day, modifier = Modifier.weight(1f))
                    DayStepper(day, today, onChange = { day = it })
                }
                Text(
                    Strings.measurementsHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(all, key = { it.type.id }) { s ->
                val display = MeasurementDisplay.of(s.type.unit, unit)
                val invalid = parsed[s.type.id] == Parsed.Invalid
                OutlinedTextField(
                    value = textOf(s, display),
                    onValueChange = { texts[s.type.id] = it.take(9) },
                    label = { Text(s.type.label()) },
                    suffix = { Text(display.label) },
                    isError = invalid,
                    supportingText = if (invalid) ({ Text(rangeError(s.type, display)) }) else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

// ------------------------------------------------------------------ one type

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeasurementTypeScreen(viewModel: MeasurementsViewModel, typeId: String, onBack: () -> Unit) {
    val all by viewModel.series.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    val series = all?.firstOrNull { it.type.id == typeId }
    var renaming by remember { mutableStateOf(false) }
    var deletingType by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<MeasurementPoint?>(null) }
    val today = viewModel.today()

    // Deleted (here or on another device): nothing left to show.
    LaunchedEffect(all, series) { if (all != null && series == null) onBack() }
    if (series == null) return
    val display = MeasurementDisplay.of(series.type.unit, unit)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(series.type.label()) },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (series.type.custom) {
                        IconButton(onClick = { renaming = true }) { Icon(AppIcons.Edit, contentDescription = Strings.editMeasurementType) }
                        IconButton(onClick = { deletingType = true }) { Icon(AppIcons.Delete, contentDescription = Strings.delete) }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            if (series.points.isEmpty()) {
                item { EmptyState(Strings.noMeasurements, title = Strings.noMeasurementsTitle, art = AppIcons.Ruler) }
            } else {
                item {
                    OdysseyCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues()) {
                        TrendChart(
                            points = series.points.map { TrendPoint(it.day, display.fromE4(it.valueE4)) },
                            start = series.points.first().day,
                            end = maxOf(today, series.points.last().day),
                            unitLabel = display.label,
                            title = series.type.label(),
                            emptyText = Strings.noMeasurements,
                            modifier = Modifier.padding(Space.md),
                        )
                    }
                }
                item {
                    Text(Strings.entries, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = Space.md, bottom = Space.xxs))
                }
                items(series.points.asReversed(), key = { it.day.toString() }) { point ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { editing = point }.padding(vertical = Space.sm),
                    ) {
                        Text(point.day.dayLabel(today), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(display.format(point.valueE4), style = MaterialTheme.typography.bodyLarge)
                    }
                    HorizontalDivider()
                }
            }
        }
    }

    editing?.let { point ->
        ValueDialog(
            type = series.type,
            display = display,
            title = point.day.dayLabel(today),
            initialE4 = point.valueE4,
            onSave = { e4 ->
                viewModel.saveDay(point.day, mapOf(typeId to e4))
                editing = null
            },
            onDelete = {
                viewModel.delete(typeId, point.day)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
    if (renaming) {
        TypeDialog(
            initial = series.type,
            isValid = viewModel::isValidName,
            onSave = { name, measurementUnit ->
                viewModel.saveType(typeId, name, measurementUnit)
                renaming = false
            },
            onDismiss = { renaming = false },
        )
    }
    if (deletingType) {
        ConfirmDialog(
            title = Strings.deleteMeasurementTypeTitle,
            text = Strings.deleteMeasurementTypeText,
            confirmLabel = Strings.delete,
            onConfirm = {
                deletingType = false
                viewModel.deleteType(typeId, onBack)
            },
            onDismiss = { deletingType = false },
        )
    }
}

@Composable
private fun ValueDialog(
    type: MeasurementTypeItem,
    display: MeasurementDisplay,
    title: String,
    initialE4: Long,
    onSave: (Long) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(formatHundredths(display.fromE4(initialE4))) }
    var confirmingDelete by remember { mutableStateOf(false) }
    val parsed = parse(text, type, display)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(9) },
                label = { Text(type.label()) },
                suffix = { Text(display.label) },
                isError = parsed !is Parsed.Value,
                supportingText = if (parsed !is Parsed.Value) ({ Text(rangeError(type, display)) }) else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        },
        confirmButton = {
            TextButton(onClick = { (parsed as? Parsed.Value)?.let { onSave(it.e4) } }, enabled = parsed is Parsed.Value) {
                Text(Strings.save)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { confirmingDelete = true }) { Text(Strings.delete, color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text(Strings.cancel) }
            }
        },
    )
    if (confirmingDelete) {
        ConfirmDialog(
            title = Strings.deleteMeasurementTitle,
            text = "$title: ${display.format(initialE4)}",
            confirmLabel = Strings.delete,
            onConfirm = onDelete,
            onDismiss = { confirmingDelete = false },
        )
    }
}

/** Creates ([initial] null) or renames a custom type; the unit is chosen once, at creation. */
@Composable
private fun TypeDialog(
    initial: MeasurementTypeItem?,
    isValid: (String) -> Boolean,
    onSave: (String, MeasurementUnit) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var unit by remember { mutableStateOf(initial?.unit ?: MeasurementUnit.LENGTH) }
    val valid = isValid(name)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) Strings.newMeasurementType else Strings.editMeasurementType) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(MAX_NAME_INPUT) },
                    label = { Text(Strings.measurementName) },
                    isError = name.isNotEmpty() && !valid,
                    supportingText = if (name.isNotEmpty() && !valid) ({ Text(Strings.measurementNameInvalid) }) else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (initial == null) {
                    MeasurementUnit.entries.forEach { option ->
                        // The row is the touch target, so the radio carries no padding and lines up with the field above.
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Space.sm),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .selectable(selected = unit == option, role = Role.RadioButton, onClick = { unit = option }),
                        ) {
                            RadioButton(selected = unit == option, onClick = null)
                            Text(if (option == MeasurementUnit.LENGTH) Strings.measurementUnitLength else Strings.measurementUnitPercent)
                        }
                    }
                } else {
                    Text(
                        Strings.measurementUnitFixed,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Space.xs),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name, unit) }, enabled = valid) { Text(Strings.save) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Strings.cancel) } },
    )
}

private const val MAX_NAME_INPUT = 100
