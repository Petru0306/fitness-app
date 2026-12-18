package com.odyssey.fitnessapp.ui.progress

import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Space
import com.odyssey.fitnessapp.ui.theme.TabularNumbers
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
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
import com.odyssey.fitnessapp.ui.components.EditDialogButtons
import com.odyssey.fitnessapp.ui.components.EmptyState
import com.odyssey.fitnessapp.ui.components.FieldCaption
import com.odyssey.fitnessapp.ui.components.GroupedRow
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.OdysseySegmented
import com.odyssey.fitnessapp.ui.components.PrimaryButton
import com.odyssey.fitnessapp.ui.components.SecondaryButton
import com.odyssey.fitnessapp.ui.components.SectionHeader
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
    ) { padding ->
        val all = series
        if (all == null) {
            Loading(Modifier.padding(padding))
            return@Scaffold
        }
        val (measured, toMeasure) = all.partition { it.points.isNotEmpty() }
        LazyColumn(
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.xs, bottom = Space.section),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            item(key = "log") {
                if (measured.isEmpty()) {
                    EmptyState(
                        Strings.noMeasurements,
                        title = Strings.noMeasurementsTitle,
                        actionLabel = Strings.logMeasurements,
                        onAction = onLog,
                        art = AppIcons.Ruler,
                    )
                } else {
                    PrimaryButton(
                        Strings.logMeasurements,
                        onLog,
                        modifier = Modifier.fillMaxWidth(),
                        icon = AppIcons.Add,
                    )
                }
            }
            if (measured.isNotEmpty()) {
                item(key = "measured-header") {
                    SectionHeader(Strings.measured, Modifier.padding(top = Space.md, bottom = Space.xs))
                }
                itemsIndexed(measured, key = { _, s -> s.type.id }) { index, s ->
                    SeriesRow(s, MeasurementDisplay.of(s.type.unit, unit), today, index == 0, index == measured.lastIndex) {
                        onOpenType(s.type.id)
                    }
                }
            }
            if (toMeasure.isNotEmpty()) {
                item(key = "to-measure") {
                    Column {
                        SectionHeader(Strings.toMeasure, Modifier.padding(top = Space.md))
                        TypeChips(toMeasure.map { it.type }, onOpenType)
                    }
                }
            }
            item(key = "custom-add") {
                SecondaryButton(
                    Strings.newMeasurementType,
                    { creating = true },
                    Modifier.fillMaxWidth().padding(top = Space.md),
                    icon = AppIcons.Add,
                )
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

/**
 * The types without a value yet, as chips that wrap: just the names, under a header that says what
 * they have in common. A tap opens the type's page, where the first value is added. The chips'
 * 48dp touch areas already space the lines, so no vertical gap is added.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TypeChips(types: List<MeasurementTypeItem>, onOpen: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), modifier = Modifier.fillMaxWidth()) {
        types.forEach { type ->
            AssistChip(
                onClick = { onOpen(type.id) },
                label = { Text(type.label()) },
                border = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = Palette.Stone),
                colors = AssistChipDefaults.assistChipColors(labelColor = Palette.Mist),
            )
        }
    }
}

/** A measured type: its name over the day, the latest value over the change. */
@Composable
private fun SeriesRow(
    series: MeasurementSeries,
    display: MeasurementDisplay,
    today: LocalDate,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
) {
    val latest = series.points.last()
    GroupedRow(first, last, onClick = onClick) {
        Column(Modifier.weight(1f)) {
            Text(series.type.label(), style = MaterialTheme.typography.bodyLarge)
            Text(
                latest.day.dayLabel(today),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ValueAndChange(latest, series.points.getOrNull(series.points.lastIndex - 1), display)
        Icon(
            AppIcons.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = Space.xs),
        )
    }
}

/** At the end of a row: the value, with its change from the one before under it. */
@Composable
private fun ValueAndChange(point: MeasurementPoint, previous: MeasurementPoint?, display: MeasurementDisplay) {
    Column(horizontalAlignment = Alignment.End) {
        Text(display.format(point.valueE4), style = MaterialTheme.typography.titleSmall.merge(TabularNumbers))
        if (previous != null) {
            Text(
                display.formatChange(point.valueE4 - previous.valueE4),
                style = MaterialTheme.typography.bodySmall.merge(TabularNumbers),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.xs, bottom = Space.section),
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
        ) {
            item(key = "day") {
                Column(Modifier.padding(bottom = Space.sm)) {
                    OdysseyCard(
                        Modifier.fillMaxWidth(),
                        // The stepper's buttons bring their own inset on the right.
                        contentPadding = PaddingValues(start = Space.md, end = Space.xxs, top = Space.xxs, bottom = Space.xxs),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(Strings.day, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            DayStepper(day, today, onChange = { day = it })
                        }
                    }
                    Text(
                        Strings.measurementsHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Space.sm),
                    )
                }
            }
            itemsIndexed(all, key = { _, s -> s.type.id }) { index, s ->
                val display = MeasurementDisplay.of(s.type.unit, unit)
                EntryRow(
                    type = s.type,
                    display = display,
                    text = textOf(s, display),
                    onTextChange = { texts[s.type.id] = it.take(9) },
                    invalid = parsed[s.type.id] == Parsed.Invalid,
                    before = s.points.lastOrNull { it.day < day },
                    first = index == 0,
                    last = index == all.lastIndex,
                )
            }
        }
    }
}

/**
 * One line of the form: the name on the left — with the value from last time under it, or what is
 * wrong with the one typed — and a short field on the right. The keyboard's "next" walks down the list.
 */
@Composable
private fun EntryRow(
    type: MeasurementTypeItem,
    display: MeasurementDisplay,
    text: String,
    onTextChange: (String) -> Unit,
    invalid: Boolean,
    before: MeasurementPoint?,
    first: Boolean,
    last: Boolean,
) {
    GroupedRow(first, last) {
        Column(Modifier.weight(1f).padding(end = Space.sm)) {
            Text(type.label(), style = MaterialTheme.typography.bodyLarge)
            val note = if (invalid) rangeError(type, display) else before?.let { "${Strings.lastTime}: ${display.format(it.valueE4)}" }
            if (note != null) {
                Text(
                    note,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (invalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            suffix = { Text(display.label) },
            isError = invalid,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.merge(TabularNumbers),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = if (last) ImeAction.Done else ImeAction.Next,
            ),
            modifier = Modifier.width(EntryFieldWidth).semantics { contentDescription = "${type.label()}, ${display.label}" },
        )
    }
}

/** Room for "123.45 cm". */
private val EntryFieldWidth = 136.dp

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
    var adding by remember { mutableStateOf(false) }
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
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.xs, bottom = Space.section),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            if (series.points.isEmpty()) {
                item {
                    EmptyState(
                        Strings.noMeasurements,
                        title = Strings.noMeasurementsTitle,
                        actionLabel = Strings.logFirstValue,
                        onAction = { adding = true },
                        art = AppIcons.Ruler,
                    )
                }
            } else {
                item {
                    OdysseyCard(Modifier.fillMaxWidth()) {
                        TrendChart(
                            points = series.points.map { TrendPoint(it.day, display.fromE4(it.valueE4)) },
                            unitLabel = display.label,
                            title = series.type.label(),
                            emptyText = Strings.noMeasurements,
                        )
                    }
                }
                item { SectionHeader(Strings.entries, Modifier.padding(top = Space.md, bottom = Space.xs)) }
                val points = series.points
                itemsIndexed(points.asReversed(), key = { _, it -> it.day.toString() }) { index, point ->
                    GroupedRow(first = index == 0, last = index == points.lastIndex, onClick = { editing = point }) {
                        Text(point.day.dayLabel(today), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        ValueAndChange(point, points.getOrNull(points.lastIndex - index - 1), display)
                    }
                }
            }
        }
    }

    if (adding) {
        ValueDialog(
            type = series.type,
            display = display,
            title = today.dayLabel(today),
            initialE4 = null,
            onSave = { e4 ->
                viewModel.saveDay(today, mapOf(typeId to e4))
                adding = false
            },
            onDelete = null,
            onDismiss = { adding = false },
        )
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

/** One day's value: a new one ([initialE4] and [onDelete] null) or an existing one. */
@Composable
private fun ValueDialog(
    type: MeasurementTypeItem,
    display: MeasurementDisplay,
    title: String,
    initialE4: Long?,
    onSave: (Long) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initialE4?.let { formatHundredths(display.fromE4(it)) }.orEmpty()) }
    var confirmingDelete by remember { mutableStateOf(false) }
    val parsed = parse(text, type, display)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                FieldCaption(type.label(), Modifier.padding(bottom = Space.xxs))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(9) },
                    suffix = { Text(display.label) },
                    // An empty field is being typed, not wrong: saving just waits.
                    isError = parsed == Parsed.Invalid,
                    supportingText = if (parsed == Parsed.Invalid) ({ Text(rangeError(type, display)) }) else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = type.label() },
                )
            }
        },
        confirmButton = {
            EditDialogButtons(
                onSave = { (parsed as? Parsed.Value)?.let { onSave(it.e4) } },
                onDismiss = onDismiss,
                saveEnabled = parsed is Parsed.Value,
                onDelete = if (onDelete != null) ({ confirmingDelete = true }) else null,
            )
        },
    )
    if (confirmingDelete && initialE4 != null && onDelete != null) {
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
                FieldCaption(Strings.measurementName, Modifier.padding(bottom = Space.xxs))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(MAX_NAME_INPUT) },
                    isError = name.isNotEmpty() && !valid,
                    supportingText = if (name.isNotEmpty() && !valid) ({ Text(Strings.measurementNameInvalid) }) else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = Strings.measurementName },
                )
                if (initial == null) {
                    OdysseySegmented(
                        options = MeasurementUnit.entries.map {
                            if (it == MeasurementUnit.LENGTH) Strings.measurementUnitLength else Strings.measurementUnitPercent
                        },
                        selectedIndex = unit.ordinal,
                        onSelect = { unit = MeasurementUnit.entries[it] },
                        modifier = Modifier.padding(top = Space.sm),
                    )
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
        confirmButton = { EditDialogButtons(onSave = { onSave(name, unit) }, onDismiss = onDismiss, saveEnabled = valid) },
    )
}

private const val MAX_NAME_INPUT = 100
