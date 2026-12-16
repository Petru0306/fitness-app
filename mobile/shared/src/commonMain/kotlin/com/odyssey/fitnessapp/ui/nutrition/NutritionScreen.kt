package com.odyssey.fitnessapp.ui.nutrition

import com.odyssey.fitnessapp.ui.components.OdysseyCard
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.combine
import com.odyssey.fitnessapp.data.health.HealthRepository
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExtendedFloatingActionButton
import com.odyssey.fitnessapp.ui.components.rememberHaptics
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Space
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.BodyWeightPoint
import com.odyssey.fitnessapp.data.repository.BodyWeightRepository
import com.odyssey.fitnessapp.data.repository.DayLog
import com.odyssey.fitnessapp.data.repository.LoggedFood
import com.odyssey.fitnessapp.data.repository.NutritionRepository
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.data.sync.SyncStatus
import com.odyssey.fitnessapp.domain.Meal
import com.odyssey.fitnessapp.domain.NutritionTotals
import com.odyssey.fitnessapp.domain.WeightUnit
import com.odyssey.fitnessapp.domain.formatWhole
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.SyncBanner
import com.odyssey.fitnessapp.ui.components.dayLabel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

@OptIn(ExperimentalCoroutinesApi::class)
class NutritionViewModel(
    private val nutrition: NutritionRepository,
    bodyWeight: BodyWeightRepository,
    profile: ProfileRepository,
    private val sync: SyncCoordinator,
    health: HealthRepository,
) : ViewModel() {
    private val _day = MutableStateFlow(nutrition.today())
    val day: StateFlow<LocalDate> = _day.asStateFlow()

    /** Active calories burned on the shown day, from the health store (kcal x100); null when not connected. */
    val burned: StateFlow<Pair<LocalDate, Long>?> = combine(_day, health.accessChanges) { d, _ -> d }
        .mapLatest { d -> health.activeCaloriesX100(d)?.let { d to it } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val log: StateFlow<DayLog?> = _day.flatMapLatest { nutrition.observeDay(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val latestWeight: StateFlow<BodyWeightPoint?> = bodyWeight.observeDaily().map { it.lastOrNull() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val unit: StateFlow<WeightUnit> = profile.observeWeightUnit()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.KG)

    val syncStatus: StateFlow<SyncStatus> = sync.status

    fun today(): LocalDate = nutrition.today()

    fun previousDay() {
        _day.value = _day.value.minus(DatePeriod(days = 1))
    }

    fun nextDay() {
        _day.value = _day.value.plus(DatePeriod(days = 1))
    }

    fun goToToday() {
        _day.value = nutrition.today()
    }

    fun update(entry: LoggedFood, meal: Meal, gramsX100: Long) {
        viewModelScope.launch {
            nutrition.update(entry.id, meal, gramsX100)
            sync.requestSync()
        }
    }

    fun delete(entry: LoggedFood) {
        viewModelScope.launch {
            nutrition.delete(entry.id)
            sync.requestSync()
        }
    }

    fun refresh() = sync.requestSync()

    /** The meal a quick scan goes to: by the time of day now. */
    fun suggestedMeal(): Meal {
        val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        return Meal.suggestedAt(now.hour, now.minute)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NutritionScreen(
    viewModel: NutritionViewModel,
    onAddFood: (day: LocalDate, meal: Meal) -> Unit,
    onScan: (day: LocalDate, meal: Meal) -> Unit,
    onEditGoals: () -> Unit,
    onOpenBodyWeight: () -> Unit,
) {
    val day by viewModel.day.collectAsStateWithLifecycle()
    val log by viewModel.log.collectAsStateWithLifecycle()
    val latestWeight by viewModel.latestWeight.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val burned by viewModel.burned.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<LoggedFood?>(null) }
    val today = viewModel.today()
    val listState = rememberLazyListState()
    val haptics = rememberHaptics()

    Scaffold(
        floatingActionButton = {
            // The quickest way to log a meal: straight to the camera, into the meal of this hour.
            ExtendedFloatingActionButton(
                onClick = { haptics.confirm(); onScan(day, viewModel.suggestedMeal()) },
                expanded = !listState.canScrollBackward,
                icon = { Icon(AppIcons.PhotoCamera, contentDescription = null) },
                text = { Text(Strings.scanMeal) },
                containerColor = Palette.Bronze,
                contentColor = Palette.BronzeInk,
                shape = RoundedCornerShape(50),
            )
        },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = viewModel::previousDay) {
                            Icon(AppIcons.ChevronLeft, contentDescription = Strings.previousDay)
                        }
                        Text(
                            day.dayLabel(today),
                            modifier = Modifier.clickable(onClick = viewModel::goToToday).padding(horizontal = 4.dp),
                        )
                        IconButton(onClick = viewModel::nextDay) {
                            Icon(AppIcons.ChevronRight, contentDescription = Strings.nextDay)
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SyncBanner(syncStatus, onRetry = viewModel::refresh)
            val current = log
            if (current == null || current.day != day) {
                Loading()
                return@Column
            }
            LazyColumn(
                state = listState,
                // Room at the end for the scan button floating over the last card.
                contentPadding = PaddingValues(start = Space.md, end = Space.md, top = Space.md, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
                modifier = Modifier.fillMaxSize(),
            ) {
                item { SummaryCard(current, onEditGoals) }
                burned?.takeIf { it.first == day }?.let { (_, kcalX100) ->
                    item { ActivityCard(current.total.kcalX100, kcalX100) }
                }
                item { BodyWeightCard(latestWeight, unit, today, onOpenBodyWeight) }
                Meal.entries.forEach { meal ->
                    item(key = meal.wire) {
                        MealCard(
                            meal = meal,
                            entries = current.meals[meal].orEmpty(),
                            totals = current.mealTotals[meal] ?: NutritionTotals.ZERO,
                            onAdd = { onAddFood(day, meal) },
                            onScan = { onScan(day, meal) },
                            onEdit = { editing = it },
                        )
                    }
                }
            }
        }
    }

    editing?.let { entry ->
        QuantityDialog(
            title = entry.name,
            subtitle = entry.brand,
            nutrients = entry.nutrients,
            servingGramsX100 = null,
            servingLabel = null,
            initialGramsX100 = entry.gramsX100,
            initialMeal = entry.meal,
            confirmLabel = Strings.save,
            onConfirm = { meal, grams ->
                viewModel.update(entry, meal, grams)
                editing = null
            },
            onDelete = {
                viewModel.delete(entry)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun ActivityCard(eatenX100: Long, burnedX100: Long) {
    OdysseyCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row {
                Text(Strings.burnedActive, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text("${formatWhole(burnedX100)} ${Strings.kcal}", style = MaterialTheme.typography.bodyMedium)
            }
            Row {
                Text(Strings.netCalories, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                val net = eatenX100 - burnedX100
                Text(
                    (if (net < 0) "−" else "") + "${formatWhole(kotlin.math.abs(net))} ${Strings.kcal}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun SummaryCard(log: DayLog, onEditGoals: () -> Unit) {
    val goal = log.goal
    OdysseyCard(Modifier.fillMaxWidth(), onClick = onEditGoals, contentPadding = PaddingValues()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(formatWhole(log.total.kcalX100), style = MaterialTheme.typography.headlineMedium)
                Text(
                    if (goal == null) " ${Strings.kcal}" else " / ${goal.kcal} ${Strings.kcal}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                )
            }
            if (goal == null) {
                Text(Strings.noGoal, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onEditGoals, contentPadding = PaddingValues(0.dp)) { Text(Strings.setGoal) }
                Text(
                    Strings.macroLine(formatWhole(log.total.proteinX100), formatWhole(log.total.carbsX100), formatWhole(log.total.fatX100)),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                val left = goal.kcal * 100L - log.total.kcalX100
                Text(
                    if (left >= 0) "${Strings.remaining}: ${formatWhole(left)} ${Strings.kcal}"
                    else "${Strings.over}: ${formatWhole(-left)} ${Strings.kcal}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (left >= 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                )
                Progress(log.total.kcalX100, goal.kcal)
                MacroRow(Strings.protein, log.total.proteinX100, goal.proteinG)
                MacroRow(Strings.carbs, log.total.carbsX100, goal.carbsG)
                MacroRow(Strings.fat, log.total.fatX100, goal.fatG)
            }
        }
    }
}

@Composable
private fun MacroRow(label: String, eatenX100: Long, goalGrams: Int) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text("${formatWhole(eatenX100)} / $goalGrams g", style = MaterialTheme.typography.bodyMedium)
        }
        Progress(eatenX100, goalGrams)
    }
}

/** A plain fill towards the target; past it the bar is full and the text above says by how much. */
@Composable
private fun Progress(eatenX100: Long, goal: Int) {
    val fraction = if (goal <= 0) (if (eatenX100 > 0) 1f else 0f) else (eatenX100 / (goal * 100f)).coerceIn(0f, 1f)
    val over = goal > 0 && eatenX100 > goal * 100L
    LinearProgressIndicator(
        progress = { fraction },
        color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        trackColor = Palette.Rope,
        // No end dot and no gap: at 0 g the dot sat right under the "g" of the value above.
        drawStopIndicator = {},
        gapSize = 0.dp,
        strokeCap = StrokeCap.Round,
        modifier = Modifier.fillMaxWidth().padding(top = Space.xs).height(6.dp),
    )
}

@Composable
private fun BodyWeightCard(latest: BodyWeightPoint?, unit: WeightUnit, today: LocalDate, onOpen: () -> Unit) {
    OdysseyCard(Modifier.fillMaxWidth(), onClick = onOpen, contentPadding = PaddingValues()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(Strings.bodyWeight, style = MaterialTheme.typography.titleMedium)
                Text(
                    latest?.let { "${unit.format(it.weightMilli)} · ${it.day.dayLabel(today)}" } ?: Strings.noBodyWeight,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(AppIcons.ChevronRight, contentDescription = null)
        }
    }
}

@Composable
private fun MealCard(
    meal: Meal,
    entries: List<LoggedFood>,
    totals: NutritionTotals,
    onAdd: () -> Unit,
    onScan: () -> Unit,
    onEdit: (LoggedFood) -> Unit,
) {
    OdysseyCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            ) {
                Text(Strings.mealName(meal), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (entries.isNotEmpty()) {
                    Text("${formatWhole(totals.kcalX100)} ${Strings.kcal}", style = MaterialTheme.typography.titleSmall)
                }
            }
            if (entries.isEmpty()) {
                Text(
                    Strings.nothingLogged,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            entries.forEach { entry ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { onEdit(entry) }.padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(entry.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(entry.brand, "${formatGrams(entry.gramsX100)} g").joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(formatWhole(entry.totals.kcalX100), style = MaterialTheme.typography.bodyLarge)
                }
            }
            if (entries.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                Text(
                    Strings.macroLine(formatWhole(totals.proteinX100), formatWhole(totals.carbsX100), formatWhole(totals.fatX100)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
                // No weight here: sharing the row with the spacer split "Adaugă aliment" on two lines.
                TextButton(onClick = onAdd) {
                    Icon(AppIcons.Add, contentDescription = null)
                    Text(Strings.addFood, Modifier.padding(start = 4.dp))
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onScan) {
                    Icon(AppIcons.PhotoCamera, contentDescription = Strings.scanMeal, tint = Palette.Bronze)
                }
            }
        }
    }
}
