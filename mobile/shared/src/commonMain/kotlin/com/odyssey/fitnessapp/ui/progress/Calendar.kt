package com.odyssey.fitnessapp.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.HistoryEntry
import com.odyssey.fitnessapp.data.repository.NutritionRepository
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.domain.CalendarDay
import com.odyssey.fitnessapp.domain.CalendarMonth
import com.odyssey.fitnessapp.domain.DayVerdict
import com.odyssey.fitnessapp.domain.NutritionTotals
import com.odyssey.fitnessapp.domain.NutritionVerdict
import com.odyssey.fitnessapp.domain.WeightUnit
import com.odyssey.fitnessapp.domain.calendarStart
import com.odyssey.fitnessapp.domain.formatWhole
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.SectionHeader
import com.odyssey.fitnessapp.ui.components.dayLabel
import com.odyssey.fitnessapp.ui.components.weekdayDate
import com.odyssey.fitnessapp.ui.components.groupThousands
import com.odyssey.fitnessapp.ui.components.humanize
import com.odyssey.fitnessapp.ui.components.rememberHaptics
import com.odyssey.fitnessapp.ui.theme.Odyssey
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Space
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number

/** The calendar's data: every day with a workout or a logged meal, plus the workouts themselves. */
data class CalendarState(
    val today: LocalDate,
    /** Oldest first; the last one is the current month. */
    val months: List<CalendarMonth>,
    val days: Map<LocalDate, CalendarDay>,
    val sessions: Map<LocalDate, List<HistoryEntry>>,
    val unit: WeightUnit,
) {
    /** Workouts in [month], and its days judged / on target (today isn't judged until it's over). */
    fun summary(month: CalendarMonth): String {
        val inMonth = days.values.filter { it.day in month }
        val judged = inMonth.filter { it.day != today && it.verdict in JUDGED }
        return Strings.monthSummary(
            workouts = inMonth.sumOf { it.workouts.size },
            onTarget = judged.count { it.verdict == DayVerdict.ON_TARGET },
            judged = judged.size,
        )
    }

    private companion object {
        val JUDGED = setOf(DayVerdict.ON_TARGET, DayVerdict.CLOSE, DayVerdict.OFF)
    }
}

/** Workouts and nutrition, merged per local day; shared by the progress card and the full calendar. */
fun calendarState(workouts: WorkoutRepository, nutrition: NutritionRepository, profile: ProfileRepository): Flow<CalendarState> =
    combine(workouts.observeHistory(), nutrition.observeDailyTotals(), profile.observeWeightUnit()) { history, eaten, unit ->
        val today = workouts.today()
        // History is newest first; a day lists its workouts in the order they were done.
        val sessions = history.groupBy { workouts.dayOf(it.startedAt) }.mapValues { (_, list) -> list.reversed() }
        val days = (sessions.keys + eaten.keys).associateWith { day ->
            CalendarDay(
                day = day,
                workouts = sessions[day].orEmpty().map { it.routineName },
                nutrition = eaten[day]?.first,
                goal = eaten[day]?.second,
            )
        }
        CalendarState(
            today = today,
            months = CalendarMonth.range(calendarStart(days.keys.minOrNull(), today), CalendarMonth.of(today)),
            days = days,
            sessions = sessions,
            unit = unit,
        )
    }

class CalendarViewModel(workouts: WorkoutRepository, nutrition: NutritionRepository, profile: ProfileRepository) : ViewModel() {
    val state: StateFlow<CalendarState?> = calendarState(workouts, nutrition, profile)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

// ---------------------------------------------------------------------------------------- pieces

/** 184050 (x100) -> "1 841". */
private fun wholeGrouped(x100: Long): String = groupThousands(formatWhole(x100).toLong())

private val CaptionStyle = TextStyle(fontSize = 10.sp, lineHeight = 12.sp, fontFeatureSettings = "tnum")

@Composable
private fun DayVerdict.color(): Color = when (this) {
    DayVerdict.ON_TARGET -> Palette.Laurel
    DayVerdict.CLOSE -> Palette.Ochre
    DayVerdict.OFF -> Palette.Blood
    DayVerdict.INCOMPLETE -> Palette.Fog
}

private fun DayVerdict.label(): String = when (this) {
    DayVerdict.ON_TARGET -> Strings.verdictOnTarget
    DayVerdict.CLOSE -> Strings.verdictClose
    DayVerdict.OFF -> Strings.verdictOff
    DayVerdict.INCOMPLETE -> Strings.verdictIncomplete
}

/**
 * The traffic light: a filled dot for a finished day, a ring for today (still going) and for a
 * day logged too little to judge.
 */
@Composable
private fun VerdictDot(verdict: DayVerdict, hollow: Boolean, size: Int = 6) {
    val color = verdict.color()
    val modifier = Modifier.size(size.dp)
    if (hollow || verdict == DayVerdict.INCOMPLETE) {
        Box(modifier.border(1.dp, color, CircleShape))
    } else {
        Box(modifier.background(color, CircleShape))
    }
}

/** "L M M J V S D" above the grid. */
@Composable
fun WeekdayHeader(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth()) {
        Strings.weekdayInitials.forEachIndexed { index, initial ->
            Text(
                initial,
                style = MaterialTheme.typography.labelMedium,
                // The weekend a shade quieter, as in a paper calendar.
                color = if (index >= 5) Palette.Fog else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * One month, Apple-calendar style: a hairline above each week, the day number on top, and under
 * it what happened — the routine done (bronze) and the calories eaten with the day's light.
 */
@Composable
fun MonthGrid(
    month: CalendarMonth,
    state: CalendarState,
    onDayClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    selected: LocalDate? = null,
    minRows: Int = 0,
) {
    Column(modifier.fillMaxWidth()) {
        month.weeks(minRows).forEach { week ->
            HorizontalDivider(color = Odyssey.hairline)
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    Box(Modifier.weight(1f)) {
                        if (day != null) {
                            DayCell(
                                day = day,
                                info = state.days[day],
                                today = day == state.today,
                                future = day > state.today,
                                selected = day == selected,
                                onClick = { onDayClick(day) },
                            )
                        } else {
                            Spacer(Modifier.height(CELL_HEIGHT.dp))
                        }
                    }
                }
            }
        }
    }
}

private const val CELL_HEIGHT = 62

@Composable
private fun DayCell(
    day: LocalDate,
    info: CalendarDay?,
    today: Boolean,
    future: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val routine = info?.workouts?.let { names ->
        if (names.isEmpty()) null
        else (names.first() ?: Strings.freeWorkoutShort) + if (names.size > 1) " " + Strings.moreWorkouts(names.size - 1) else ""
    }
    val kcal = info?.nutrition?.takeIf { it.kcalX100 > 0 }?.let { wholeGrouped(it.kcalX100) }
    val verdict = info?.verdict
    val description = listOfNotNull(
        "${day.day} ${Strings.monthName(day.month.number)}",
        routine,
        kcal?.let { "$it kcal" },
        verdict?.let { if (today) Strings.verdictInProgress else it.label() },
    ).joinToString(", ")

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .height(CELL_HEIGHT.dp)
            .clickable(enabled = !future, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(top = Space.xxs),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(26.dp)
                .then(
                    when {
                        today -> Modifier.background(Palette.Bronze, CircleShape)
                        selected -> Modifier.background(Palette.Rope, CircleShape)
                        else -> Modifier
                    },
                ),
        ) {
            Text(
                day.day.toString(),
                style = MaterialTheme.typography.labelLarge.merge(TextStyle(fontFeatureSettings = "tnum")),
                fontWeight = if (today || routine != null) FontWeight.SemiBold else FontWeight.Normal,
                color = when {
                    today -> Palette.BronzeInk
                    future -> Palette.Stone
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
        }
        Text(
            routine ?: "",
            style = CaptionStyle,
            fontWeight = FontWeight.Medium,
            color = Palette.Bronze,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 1.dp),
        )
        if (kcal != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (verdict != null) {
                    VerdictDot(verdict, hollow = today, size = 5)
                    Spacer(Modifier.width(3.dp))
                }
                Text(kcal, style = CaptionStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/** What the dots mean, in one row. */
@Composable
fun VerdictLegend(modifier: Modifier = Modifier) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        listOf(
            DayVerdict.ON_TARGET to Strings.verdictOnTarget,
            DayVerdict.CLOSE to Strings.verdictClose,
            DayVerdict.OFF to Strings.verdictOff,
            DayVerdict.INCOMPLETE to Strings.verdictLegendIncomplete,
        ).forEach { (verdict, label) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                VerdictDot(verdict, hollow = false)
                Spacer(Modifier.width(Space.xxs))
                Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// --------------------------------------------------------------------------- progress-tab card

/**
 * The calendar on the progress screen: one month at a time, swiped (or stepped with the arrows)
 * to earlier months; a tap on a day opens its details; the whole calendar is one tap away.
 */
@Composable
fun CalendarMonthCard(
    state: CalendarState,
    onOpenCalendar: () -> Unit,
    onOpenSession: (String) -> Unit,
    header: @Composable () -> Unit = {},
) {
    val pager = rememberPagerState(initialPage = state.months.lastIndex) { state.months.size }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    var openDay by rememberSaveable { mutableStateOf<String?>(null) }
    val month = state.months[pager.currentPage.coerceIn(0, state.months.lastIndex)]

    OdysseyCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = Space.md, end = Space.md, top = Space.md, bottom = Space.xs)) {
        header()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    Strings.monthTitle(month.year, month.month, state.today.year),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (state.today in month) Palette.Bronze else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    state.summary(month),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // Shifted by the touch target's own inset, so the last arrow ends on the card's right keyline.
            Row(Modifier.offset(x = Space.sm)) {
                IconButton(
                    onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } },
                    enabled = pager.currentPage > 0,
                ) { Icon(AppIcons.ChevronLeft, contentDescription = null) }
                IconButton(
                    onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                    enabled = pager.currentPage < state.months.lastIndex,
                ) { Icon(AppIcons.ChevronRight, contentDescription = null) }
            }
        }
        Spacer(Modifier.height(Space.sm))
        WeekdayHeader(Modifier.padding(bottom = Space.xxs))
        HorizontalPager(state = pager, beyondViewportPageCount = 1) { page ->
            MonthGrid(
                month = state.months[page],
                state = state,
                onDayClick = { haptics.tick(); openDay = it.toString() },
                selected = openDay?.let(LocalDate::parse),
                minRows = 6,
            )
        }
        HorizontalDivider(color = Odyssey.hairline)
        VerdictLegend(Modifier.padding(top = Space.sm))
        TextButton(onClick = onOpenCalendar, modifier = Modifier.align(Alignment.End).offset(x = Space.sm)) {
            Text(Strings.wholeCalendar)
            Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }

    openDay?.let { day ->
        DaySheet(LocalDate.parse(day), state, onOpenSession = { openDay = null; onOpenSession(it) }) { openDay = null }
    }
}

// --------------------------------------------------------------------------- full calendar

/**
 * The whole calendar, scrolled like the phone's own: months stacked, the current one at the
 * bottom where it opens, the past above. "Azi" jumps back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(viewModel: CalendarViewModel, onBack: () -> Unit, onOpenSession: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var openDay by rememberSaveable { mutableStateOf<String?>(null) }
    val haptics = rememberHaptics()
    val s = state
    // Created with the data, so the list opens on the current month (the last item).
    val list = s?.let { rememberLazyListState(initialFirstVisibleItemIndex = it.months.lastIndex) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { BackButton(onBack) },
                title = { Text(Strings.calendar) },
                actions = {
                    if (s != null && list != null) {
                        TextButton(onClick = { scope.launch { list.animateScrollToItem(s.months.lastIndex) } }) {
                            Text(Strings.today)
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (s == null || list == null) {
            Loading(Modifier.padding(padding))
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.padding(horizontal = Space.screen)) {
                WeekdayHeader(Modifier.padding(vertical = Space.xs))
                VerdictLegend(Modifier.padding(bottom = Space.xs))
            }
            HorizontalDivider(color = Odyssey.hairline)
            LazyColumn(
                state = list,
                contentPadding = PaddingValues(start = Space.screen, end = Space.screen, bottom = Space.xl),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(s.months, key = { _, m -> "${m.year}-${m.month}" }) { _, month ->
                    Column(Modifier.padding(top = Space.lg)) {
                        Text(
                            Strings.monthTitle(month.year, month.month, s.today.year),
                            style = MaterialTheme.typography.titleLarge,
                            color = if (s.today in month) Palette.Bronze else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            s.summary(month),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = Space.sm),
                        )
                        MonthGrid(
                            month = month,
                            state = s,
                            onDayClick = { haptics.tick(); openDay = it.toString() },
                            selected = openDay?.let(LocalDate::parse),
                        )
                    }
                }
            }
        }
        openDay?.let { day ->
            DaySheet(LocalDate.parse(day), s, onOpenSession = { openDay = null; onOpenSession(it) }) { openDay = null }
        }
    }
}

// --------------------------------------------------------------------------- one day

/** A day in full: its workouts (each opens its details) and how the eating went, macro by macro. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DaySheet(day: LocalDate, state: CalendarState, onOpenSession: (String) -> Unit, onDismiss: () -> Unit) {
    val info = state.days[day]
    val sessions = state.sessions[day].orEmpty()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Palette.Hull,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Space.screen).padding(bottom = Space.lg).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Column {
                val label = day.dayLabel(state.today)
                Text(label, style = MaterialTheme.typography.titleLarge)
                // "Ieri" alone doesn't say which day it was once the sheet is reopened later.
                val full = day.weekdayDate(state.today.year)
                if (label != full) {
                    Text(full, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (sessions.isEmpty() && info?.nutrition == null) {
                Text(Strings.restDay, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }

            if (sessions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    SectionHeader(Strings.workoutsOfDay)
                    sessions.forEach { entry ->
                        OdysseyCard(Modifier.fillMaxWidth(), onClick = { onOpenSession(entry.id) }, color = Palette.Plank) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(entry.routineName ?: Strings.freeWorkout, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        listOf(
                                            (entry.endedAt - entry.startedAt).humanize(),
                                            Strings.workingSets(entry.workingSets),
                                            state.unit.format(entry.volumeMilli),
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(AppIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                SectionHeader(Strings.nutritionOfDay)
                val total = info?.nutrition
                if (total == null) {
                    Text(Strings.noMealsLogged, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    NutritionVerdictCard(total, info, today = day == state.today)
                }
            }
        }
    }
}

@Composable
private fun NutritionVerdictCard(total: NutritionTotals, info: CalendarDay, today: Boolean) {
    val goal = info.goal
    val verdict = info.verdict
    OdysseyCard(Modifier.fillMaxWidth(), color = Palette.Plank) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (verdict != null) {
                VerdictDot(verdict, hollow = today, size = 10)
                Spacer(Modifier.width(Space.xs))
                Text(
                    if (today) Strings.verdictInProgress else verdict.label(),
                    style = MaterialTheme.typography.titleSmall,
                    color = verdict.color(),
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            Text(
                if (goal != null) Strings.kcalOf(wholeGrouped(total.kcalX100), groupThousands(goal.kcal.toLong()))
                else "${wholeGrouped(total.kcalX100)} kcal",
                style = MaterialTheme.typography.titleSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
            )
        }
        Text(
            when {
                goal == null -> Strings.noGoalForDay
                verdict == DayVerdict.INCOMPLETE -> Strings.incompleteExplain
                else -> Strings.verdictExplain(
                    NutritionVerdict.kcalDeltaPercent(total, goal),
                    // grams x100 / target grams = percent of the target.
                    goal.proteinG.takeIf { it > 0 }?.let { kotlin.math.round(total.proteinX100 / it.toDouble()).toInt() },
                )
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Space.xxs, bottom = Space.sm),
        )
        MacroBar(Strings.protein, total.proteinX100, goal?.proteinG)
        MacroBar(Strings.carbs, total.carbsX100, goal?.carbsG)
        MacroBar(Strings.fat, total.fatX100, goal?.fatG)
    }
}

@Composable
private fun MacroBar(label: String, eatenX100: Long, goalGrams: Int?) {
    Column(Modifier.padding(vertical = Space.xxs)) {
        Row {
            Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Text(
                if (goalGrams != null && goalGrams > 0) "${formatWhole(eatenX100)} / $goalGrams g" else "${formatWhole(eatenX100)} g",
                style = MaterialTheme.typography.bodySmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (goalGrams != null && goalGrams > 0) {
            val fraction = (eatenX100 / 100f / goalGrams).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { fraction },
                color = Palette.Aegean,
                trackColor = Palette.Rope,
                drawStopIndicator = {},
                gapSize = 0.dp,
                strokeCap = StrokeCap.Round,
                modifier = Modifier.fillMaxWidth().padding(top = 3.dp).height(4.dp),
            )
        }
    }
}
