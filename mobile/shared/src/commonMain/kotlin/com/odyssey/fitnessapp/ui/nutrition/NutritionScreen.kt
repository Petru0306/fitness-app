package com.odyssey.fitnessapp.ui.nutrition

import com.odyssey.fitnessapp.domain.WorkoutEnergy
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.combine
import com.odyssey.fitnessapp.data.health.HealthRepository
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import com.odyssey.fitnessapp.ui.components.Amphora
import com.odyssey.fitnessapp.ui.components.WaveBand
import com.odyssey.fitnessapp.ui.theme.Motion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ButtonDefaults
import com.odyssey.fitnessapp.ui.components.PrimaryButton
import com.odyssey.fitnessapp.ui.theme.OdysseyType
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Space
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.odyssey.fitnessapp.ui.components.UndoSnackbar
import com.odyssey.fitnessapp.ui.components.UndoState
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
    private val bodyWeight: BodyWeightRepository,
    profile: ProfileRepository,
    private val sync: SyncCoordinator,
    health: HealthRepository,
    workouts: WorkoutRepository,
) : ViewModel() {
    private val _day = MutableStateFlow(nutrition.today())
    val day: StateFlow<LocalDate> = _day.asStateFlow()

    /** Active calories burned on the shown day, from the health store (kcal x100); null when not connected. */
    val burned: StateFlow<Pair<LocalDate, Long>?> = combine(_day, health.accessChanges) { d, _ -> d }
        .mapLatest { d -> health.activeCaloriesX100(d)?.let { d to it } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** What the shown day's workouts burned, estimated (low to high, summed); only used without a watch. */
    val workoutEnergy: StateFlow<Pair<LocalDate, IntRange>?> =
        combine(_day, workouts.observeHistory(), bodyWeight.observeDaily()) { d, history, _ -> d to history }
            .mapLatest { (d, history) ->
                val weight = bodyWeight.weightOn(d) ?: return@mapLatest null
                val ranges = history.filter { workouts.dayOf(it.startedAt) == d }
                    .mapNotNull { WorkoutEnergy.estimate(weight, it.endedAt - it.startedAt, it.workingSets.toInt()) }
                if (ranges.isEmpty()) null else d to ranges.sumOf { it.first }..ranges.sumOf { it.last }
            }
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

    val undo = UndoState(viewModelScope)

    /** Deletes at once; the undo bar can bring the entry back, on its own day. */
    fun delete(entry: LoggedFood) {
        viewModelScope.launch {
            val deleted = nutrition.delete(entry.id) ?: return@launch
            undo.offer(Strings.undoDeleted(displayFoodName(entry.name))) {
                nutrition.restore(deleted)
                sync.requestSync()
            }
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
    val workoutEnergy by viewModel.workoutEnergy.collectAsStateWithLifecycle()
    val burned by viewModel.burned.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<LoggedFood?>(null) }
    val today = viewModel.today()
    val listState = rememberLazyListState()

    Scaffold(
        topBar = {
            TopAppBar(
                // The day sits on the screen keyline like the other tabs' titles; the day arrows go
                // to the actions, as in a calendar (in the title they pushed the text off the keyline).
                title = { Text(day.dayLabel(today), modifier = Modifier.clickable(onClick = viewModel::goToToday)) },
                actions = {
                    IconButton(onClick = viewModel::previousDay) {
                        Icon(AppIcons.ChevronLeft, contentDescription = Strings.previousDay)
                    }
                    // The journal ends today: no stepping into days that haven't happened.
                    IconButton(onClick = viewModel::nextDay, enabled = day < today) {
                        Icon(AppIcons.ChevronRight, contentDescription = Strings.nextDay)
                    }
                },
            )
        },
        snackbarHost = { UndoSnackbar(viewModel.undo) },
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
                // Nothing floats over the list any more, so the end needs only the usual breathing room.
                contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.md, bottom = Space.section),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
                modifier = Modifier.fillMaxSize(),
            ) {
                item { SummaryCard(current, onEditGoals) }
                val measured = burned?.takeIf { it.first == day }?.second
                val estimated = workoutEnergy?.takeIf { it.first == day }?.second
                if (measured != null) {
                    item(key = "activity") { ActivityCard(current.total.kcalX100, measured) }
                } else if (estimated != null) {
                    item(key = "activity") { WorkoutEnergyCard(estimated, Modifier.animateItem()) }
                }
                // The quickest way to log a meal — straight to the camera, into the meal of this hour —
                // as the screen's one primary action, in the flow under the day's total. (A floating
                // button covered the meals' own add/scan actions and repeated their camera.)
                item {
                    val suggested = viewModel.suggestedMeal()
                    PrimaryButton(
                        text = Strings.scanMealNamed(suggested),
                        onClick = { onScan(day, suggested) },
                        icon = AppIcons.PhotoCamera,
                    )
                }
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
                // After the meals: the journal is what this screen is for, the scale is a side road.
                item { BodyWeightCard(latestWeight, unit, today, onOpenBodyWeight) }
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

/** Without a watch: what the day's workouts burned, as a range that doesn't touch the target. */
@Composable
private fun WorkoutEnergyCard(kcal: IntRange, modifier: Modifier = Modifier) {
    OdysseyCard(modifier.fillMaxWidth()) {
        Row {
            Text(Strings.workoutOfDayEnergy, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(Strings.energyRange(kcal), style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            Strings.workoutOfDayEnergyNote,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Space.xxs),
        )
    }
}

@Composable
private fun ActivityCard(eatenX100: Long, burnedX100: Long) {
    OdysseyCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues()) {
        Column(Modifier.padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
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
        if (goal == null) {
            Column(Modifier.padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(formatWhole(log.total.kcalX100), style = MaterialTheme.typography.headlineMedium)
                    Text(
                        " ${Strings.kcal}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = Space.xxs, bottom = Space.xxs),
                    )
                }
                Text(Strings.noGoal, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onEditGoals, contentPadding = PaddingValues(0.dp)) { Text(Strings.setGoal) }
                Text(
                    Strings.macroLine(formatWhole(log.total.proteinX100), formatWhole(log.total.carbsX100), formatWhole(log.total.fatX100)),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            return@OdysseyCard
        }
        Column(Modifier.padding(start = Space.md, end = Space.md, top = Space.md, bottom = Space.sm)) {
            SunArc(log.total.kcalX100, goal.kcal, Modifier.fillMaxWidth())
            Spacer(Modifier.height(Space.md))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                MacroAmphora(Strings.protein, log.total.proteinX100, goal.proteinG, Palette.Bronze, Modifier.weight(1f))
                MacroAmphora(Strings.carbs, log.total.carbsX100, goal.carbsG, Palette.Aegean, Modifier.weight(1f))
                MacroAmphora(Strings.fat, log.total.fatX100, goal.fatG, Palette.Laurel, Modifier.weight(1f))
            }
        }
        WaveBand(color = Palette.Rope, height = 12.dp, modifier = Modifier.padding(bottom = Space.xs))
    }
}

/**
 * The line under "din X kcal": what is left, or how far over. Nothing while the day is still empty
 * (0 kcal shown): "mai ai 2800" right under "din 2800 kcal" would say the same thing twice.
 */
internal fun sunArcRemark(eatenX100: Long, goalKcal: Int): String? {
    if (formatWhole(eatenX100) == "0") return null
    val left = goalKcal * 100L - eatenX100
    return if (left >= 0) Strings.caloriesLeft(formatWhole(left)) else Strings.caloriesOver(formatWhole(-left))
}

/**
 * How visible the course behind the sun is, for an arc of [length] px. While it is no longer than
 * the sun's [halo] (plus its round [cap]) only a stub would stick out under the sun, like the stick
 * of a pin: hidden. Then it fades in over another halo's length, and is whole by about a tenth of
 * the target.
 */
internal fun sunTrailAlpha(length: Float, halo: Float, cap: Float): Float =
    if (halo <= 0f) 0f else ((length - halo - cap) / halo).coerceIn(0f, 1f)

/**
 * The day's calories as the sun's course: it rises on the left and sets at the right end of the arc
 * when you reach the target. It never leaves the arc: past the target it stays set, and the course
 * and the sun turn red, with a soft glow around the sun. The numbers sit under it.
 */
@Composable
internal fun SunArc(eatenX100: Long, goalKcal: Int, modifier: Modifier = Modifier) {
    val target = if (goalKcal <= 0) 0f else (eatenX100 / (goalKcal * 100f))
    val settle = tween<Float>(Motion.SLOW * 3, easing = Motion.Settle)
    val fraction by animateFloatAsState(target.coerceIn(0f, 1f), settle, label = "sun")
    val over = eatenX100 > goalKcal * 100L
    // 0 → 1 as the day goes over the target, on the same timing as the sun, so the red arrives with it.
    val overness by animateFloatAsState(if (over) 1f else 0f, settle, label = "sunOver")
    // Rope, like every other progress track: Plank is the card's own colour, so the course was invisible.
    val track = Palette.Rope
    val path = lerp(Palette.Bronze, Palette.Blood, overness)
    val sun = lerp(Palette.BronzeLight, Palette.Blood, overness)
    Box(modifier.aspectRatio(2.1f), contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 8.dp.toPx()
            val r = min(size.width / 2f, size.height) - 14.dp.toPx()
            val c = Offset(size.width / 2f, size.height - 6.dp.toPx())
            val box = Size(r * 2, r * 2)
            val topLeft = Offset(c.x - r, c.y - r)
            // Full course: 180° over the top. The target is the whole arc; the sun stops at its end.
            drawArc(track, 180f, 180f, false, topLeft, box, style = Stroke(stroke, cap = StrokeCap.Round))
            val halo = 16.dp.toPx()
            // The course travelled, from the very start of the track to under the sun's centre.
            val trail = sunTrailAlpha(PI.toFloat() * r * fraction, halo, cap = stroke / 2f)
            if (trail > 0f) {
                drawArc(
                    path.copy(alpha = trail), 180f, 180f * fraction, false, topLeft, box,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
            val angle = (180f + 180f * fraction) * (PI.toFloat() / 180f)
            val at = Offset(c.x + r * cos(angle), c.y + r * sin(angle))
            if (overness > 0f) {
                // Over the target: a soft red glow, fading to nothing, a little wider than the halo.
                val glow = halo * (1f + 0.5f * overness)
                drawCircle(
                    Brush.radialGradient(
                        0f to sun.copy(alpha = 0.35f * overness),
                        0.6f to sun.copy(alpha = 0.12f * overness),
                        1f to sun.copy(alpha = 0f),
                        center = at,
                        radius = glow,
                    ),
                    glow,
                    at,
                )
            }
            drawCircle(sun.copy(alpha = 0.25f), halo, at)
            drawCircle(sun, 9.dp.toPx(), at)
        }
        // Three lines stacked into the bowl of the arc — the number large, the target, then what is
        // left (or how far over, in red) — so the inside of the arc is filled, not empty sky.
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = Space.xs)) {
            Text(
                formatWhole(eatenX100),
                style = MaterialTheme.typography.displaySmall.merge(
                    TextStyle(
                        fontSize = OdysseyType.gaugeNumberSize,
                        lineHeight = OdysseyType.gaugeNumberLine,
                        fontFeatureSettings = "tnum",
                    ),
                ),
            )
            Text(
                Strings.ofGoalKcal(goalKcal),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            sunArcRemark(eatenX100, goalKcal)?.let { remark ->
                Spacer(Modifier.height(Space.xxs))
                Text(
                    remark,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** One macro as an amphora filling towards its target; overfilled, the rim turns red. */
@Composable
internal fun MacroAmphora(label: String, eatenX100: Long, goalGrams: Int, color: Color, modifier: Modifier = Modifier) {
    val fraction = if (goalGrams <= 0) 0f else eatenX100 / (goalGrams * 100f)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Amphora(
            fraction = fraction,
            liquid = color,
            description = "$label ${formatWhole(eatenX100)} / $goalGrams g",
            modifier = Modifier.size(width = 56.dp, height = 66.dp),
        )
        Spacer(Modifier.height(Space.xs))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(formatWhole(eatenX100), style = MaterialTheme.typography.titleSmall.merge(TextStyle(fontFeatureSettings = "tnum")))
            Text(
                "/$goalGrams g",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun BodyWeightCard(latest: BodyWeightPoint?, unit: WeightUnit, today: LocalDate, onOpen: () -> Unit) {
    OdysseyCard(Modifier.fillMaxWidth(), onClick = onOpen, contentPadding = PaddingValues()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(Space.md),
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
    if (entries.isEmpty()) {
        EmptyMealRow(meal, onAdd, onScan)
        return
    }
    // Everything in the card starts on one keyline, Space.md from its edge: the title, the foods and
    // the macros. Rows that are tappable keep the full card width, with the keyline as their inner padding.
    OdysseyCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues()) {
        Column(Modifier.padding(top = Space.md, bottom = Space.xxs)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Space.md),
            ) {
                Text(Strings.mealName(meal), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("${formatWhole(totals.kcalX100)} ${Strings.kcal}", style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(Space.xxs))
            entries.forEach { entry ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { onEdit(entry) }.padding(horizontal = Space.md, vertical = Space.xs),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(displayFoodName(entry.name), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            HorizontalDivider(Modifier.padding(horizontal = Space.md))
            // The footer is the same pattern as an empty meal's row: what the meal holds on the left
            // (here its macros), the camera and "+" on the right — one row, no separate "add" line.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = Space.md, end = Space.xxs),
            ) {
                Text(
                    Strings.macroLine(formatWhole(totals.proteinX100), formatWhole(totals.carbsX100), formatWhole(totals.fatX100)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                MealActions(meal, onAdd, onScan)
            }
        }
    }
}

/**
 * A meal's two actions, the same everywhere: the camera as the quiet second choice (the screen's
 * big scan button is already the bronze one), "+" in bronze as the meal's own main action.
 * End the row with these and an end padding of Space.xxs: the "+" glyph then sits on the keyline.
 */
@Composable
private fun MealActions(meal: Meal, onAdd: () -> Unit, onScan: () -> Unit) {
    IconButton(onClick = onScan) {
        Icon(AppIcons.PhotoCamera, contentDescription = Strings.scanMeal, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    IconButton(onClick = onAdd) {
        Icon(AppIcons.Add, contentDescription = Strings.addTo(meal), tint = Palette.Bronze)
    }
}

/**
 * A meal with nothing in it yet: one slim row — its name, the camera and "+" — on a slightly
 * darker surface than the filled meals, so an empty day reads as four places waiting, not four
 * cards repeating "nothing logged". The whole row adds a food (the hub, which also has the camera).
 */
@Composable
private fun EmptyMealRow(meal: Meal, onAdd: () -> Unit, onScan: () -> Unit) {
    OdysseyCard(Modifier.fillMaxWidth(), onClick = onAdd, color = Palette.HullHigh, contentPadding = PaddingValues()) {
        // End padding Space.xxs: the "+"'s 48dp touch target has its own inset, so the glyph lands
        // on the right keyline; the vertical padding is the same, which makes the row 56dp tall.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = Space.md, end = Space.xxs, top = Space.xxs, bottom = Space.xxs),
        ) {
            Text(Strings.mealName(meal), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            MealActions(meal, onAdd, onScan)
        }
    }
}
