package com.odyssey.fitnessapp.ui.nutrition

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.width
import androidx.compose.material3.TextButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.OdysseyFilterChip
import com.odyssey.fitnessapp.ui.components.StatusStrip
import com.odyssey.fitnessapp.ui.components.searchFieldColors
import com.odyssey.fitnessapp.ui.components.SectionLabel
import com.odyssey.fitnessapp.ui.theme.TabularNumbers
import com.odyssey.fitnessapp.ui.components.rememberHaptics
import com.odyssey.fitnessapp.ui.nutrition.capture.CaptureStart
import com.odyssey.fitnessapp.ui.nutrition.capture.ViewfinderCorners
import com.odyssey.fitnessapp.ui.nutrition.capture.scanSweep
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Radius
import com.odyssey.fitnessapp.ui.theme.Space
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.auth.AuthRepository
import com.odyssey.fitnessapp.data.remote.ApiException
import com.odyssey.fitnessapp.data.repository.FoodItem
import com.odyssey.fitnessapp.data.repository.FoodRepository
import com.odyssey.fitnessapp.data.repository.FoodSearchResult
import com.odyssey.fitnessapp.data.repository.NutritionRepository
import com.odyssey.fitnessapp.data.repository.RecentFood
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.domain.Meal
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.EmptyState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

sealed interface SearchState {
    /** Fewer than 2 letters typed: recent and own foods are shown instead. */
    data object Idle : SearchState
    data object Searching : SearchState
    data class Done(val result: FoodSearchResult) : SearchState
}

@OptIn(ExperimentalCoroutinesApi::class)
class FoodSearchViewModel(
    val day: LocalDate,
    initialMeal: Meal,
    private val foods: FoodRepository,
    private val nutrition: NutritionRepository,
    private val auth: AuthRepository,
    private val sync: SyncCoordinator,
) : ViewModel() {
    private val _meal = MutableStateFlow(initialMeal)
    /** The meal new foods go to; the capture flow opens on it too. */
    val meal: StateFlow<Meal> = _meal.asStateFlow()

    fun setMeal(meal: Meal) {
        _meal.value = meal
    }

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val recent: StateFlow<List<RecentFood>> = nutrition.observeRecentFoods()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myFoods: StateFlow<List<FoodItem>> = foods.observeCustomFoods()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val state: StateFlow<SearchState> = _query.flatMapLatest { raw ->
        flow {
            val query = raw.trim()
            if (query.length < MIN_QUERY) {
                emit(SearchState.Idle)
                return@flow
            }
            emit(SearchState.Searching)
            delay(DEBOUNCE_MS) // typing continues -> this flow is cancelled before any request
            try {
                emit(SearchState.Done(foods.search(query)))
            } catch (e: ApiException.Unauthorized) {
                auth.onUnauthorized()
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchState.Idle)

    fun setQuery(value: String) {
        _query.value = value.take(MAX_QUERY)
    }

    fun log(food: FoodItem, meal: Meal, gramsX100: Long, onDone: () -> Unit) {
        viewModelScope.launch {
            foods.remember(food)
            nutrition.log(day, meal, food, gramsX100)
            sync.requestSync()
            onDone()
        }
    }

    private companion object {
        const val MIN_QUERY = 2
        const val MAX_QUERY = 100
        const val DEBOUNCE_MS = 400L
    }
}

private data class Picked(val food: FoodItem, val gramsX100: Long)

/**
 * Adding food to a meal. The camera comes first — a photo of the meal, read by the AI — then a
 * description in words, a barcode, and last the classic search (with recent and own foods). As
 * soon as the search field is used, the capture options fold away to make room for results.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FoodSearchScreen(
    viewModel: FoodSearchViewModel,
    onCapture: (CaptureStart, Meal) -> Unit,
    onNewFood: () -> Unit,
    onEditFood: (String) -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    val myFoods by viewModel.myFoods.collectAsStateWithLifecycle()
    val meal by viewModel.meal.collectAsStateWithLifecycle()
    var picked by remember { mutableStateOf<Picked?>(null) }
    var searchFocused by remember { mutableStateOf(false) }
    val searching = searchFocused || query.isNotEmpty()
    val focus = LocalFocusManager.current

    Scaffold(
        topBar = {
            TopAppBar(
                // The meal is not in the title: the chips under it are where it is seen and changed,
                // and "Adaugă la mic dejun" right above a selected "Mic dejun" said it twice.
                title = { Text(Strings.addFood, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    // Named, not a bare "+": next to "Adaugă aliment" a lone plus read as "add this meal".
                    // The app bar's 4dp action inset + the button's 12dp padding put the label on the keyline.
                    TextButton(onClick = onNewFood) {
                        Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(Space.xxs))
                        Text(Strings.newFood)
                    }
                },
            )
        },
    ) { padding ->
        // One list for the whole screen: the capture options scroll away with the foods, and the
        // search field pins under the app bar. (Before, only the part under the field scrolled — a
        // window a third of the screen tall — so a small scroll hid "RECENTE" while the rest of the
        // screen stood still, and it looked as if the label was never there.)
        val listState = rememberLazyListState()
        // Opening or closing the search starts from the top: the field (searching) or the options.
        LaunchedEffect(searching) { listState.scrollToItem(0) }
        // The recents arrive after the first frame and may reorder; the list keeps its first visible
        // item, which could leave the screen opened mid-list. While the user hasn't scrolled away
        // from the top, keep it at the top.
        val recentKeys = recent.map { it.food.id }
        LaunchedEffect(recentKeys, myFoods.size) {
            if (!searching && listState.firstVisibleItemIndex <= 1) listState.scrollToItem(0)
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = Space.md),
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
        ) {
            if (!searching) item(key = "capture") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(Space.sm),
                    modifier = Modifier.animateItem().padding(horizontal = Space.md).padding(bottom = Space.xs),
                ) {
                    MealChipRow(meal, viewModel::setMeal)
                    CaptureHeroCard(onClick = { onCapture(CaptureStart.CAMERA, meal) })
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        CaptureTile(
                            icon = AppIcons.Notes,
                            title = Strings.describeTitle,
                            text = Strings.describeText,
                            onClick = { onCapture(CaptureStart.DESCRIBE, meal) },
                            modifier = Modifier.weight(1f),
                        )
                        CaptureTile(
                            icon = AppIcons.Barcode,
                            title = Strings.barcodeTitle,
                            text = Strings.barcodeText,
                            onClick = { onCapture(CaptureStart.BARCODE, meal) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    SectionLabel(Strings.orSearch, Modifier.padding(top = Space.xs))
                }
            }
            stickyHeader(key = "search") {
                // The screen's own background behind it, so the foods scroll under the field, not through it.
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = viewModel::setQuery,
                        placeholder = { Text(Strings.searchFood) },
                        leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searching) {
                                IconButton(onClick = { viewModel.setQuery(""); focus.clearFocus() }) {
                                    Icon(AppIcons.Close, contentDescription = Strings.close)
                                }
                            }
                        },
                        singleLine = true,
                        // The same search box as in Exercises: Hull fill, hairline edge, bronze while typing.
                        shape = RoundedCornerShape(Radius.md),
                        colors = searchFieldColors(),
                        // As for exercises: results come while typing, the search key only hides the keyboard.
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.xs)
                            .onFocusChanged { searchFocused = it.isFocused },
                    )
                    when (val s = state) {
                        SearchState.Searching -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        // The same strip as the sync banner: offline is calm Aegean, a silent server ochre.
                        is SearchState.Done -> when {
                            s.result.offline -> StatusStrip(Strings.searchOffline, AppIcons.CloudOff)
                            !s.result.complete -> StatusStrip(Strings.searchPartial, AppIcons.Warning, warning = true)
                            else -> Unit
                        }
                        SearchState.Idle -> Unit
                    }
                }
            }
            when (val s = state) {
                is SearchState.Done -> {
                    if (s.result.foods.isEmpty()) {
                        // Why, and the way on: creating it (the capture card, the screen's other
                        // bronze action, is folded away while searching).
                        item(key = "no-results") {
                            EmptyState(
                                Strings.noFoodResultsFor(query),
                                title = Strings.noFoodResultsTitle,
                                actionLabel = Strings.newFood,
                                onAction = onNewFood,
                                art = AppIcons.Search,
                            )
                        }
                    }
                    items(s.result.foods, key = { "r-" + it.id }) { food ->
                        FoodRow(food, onClick = { picked = Picked(food, food.servingGramsX100 ?: DEFAULT_GRAMS) })
                    }
                }
                SearchState.Searching -> Unit
                SearchState.Idle -> {
                    if (recent.isEmpty() && myFoods.isEmpty() && searching) item(key = "hint") { EmptyState(Strings.searchHint) }
                    section(Strings.recentFoods, recent.isNotEmpty())
                    items(recent, key = { "recent-" + it.food.id }) { r ->
                        FoodRow(r.food, grams = r.lastGramsX100, onClick = { picked = Picked(r.food, r.lastGramsX100) })
                    }
                    section(Strings.myFoods, myFoods.isNotEmpty())
                    items(myFoods, key = { "mine-" + it.id }) { food ->
                        FoodRow(
                            food,
                            onClick = { picked = Picked(food, food.servingGramsX100 ?: DEFAULT_GRAMS) },
                            onEdit = { onEditFood(food.id) },
                        )
                    }
                }
            }
        }
    }

    picked?.let { (food, grams) ->
        QuantityDialog(
            title = food.name,
            subtitle = food.brand,
            nutrients = food.nutrients,
            servingGramsX100 = food.servingGramsX100,
            servingLabel = food.servingLabel,
            initialGramsX100 = grams,
            initialMeal = meal,
            confirmLabel = Strings.add,
            onConfirm = { m, g ->
                picked = null
                viewModel.log(food, m, g, onDone)
            },
            onDismiss = { picked = null },
        )
    }
}

@Composable
private fun MealChipRow(meal: Meal, onPick: (Meal) -> Unit) {
    val haptics = rememberHaptics()
    Row(horizontalArrangement = Arrangement.spacedBy(Space.xs), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        Meal.entries.forEach { m ->
            OdysseyFilterChip(
                selected = m == meal,
                onClick = { if (m != meal) haptics.tick(); onPick(m) },
                label = Strings.mealName(m),
            )
        }
    }
}

/** The main way in: a hero card with a live little viewfinder sweeping over a plate. */
@Composable
private fun CaptureHeroCard(onClick: () -> Unit) {
    OdysseyCard(Modifier.fillMaxWidth(), onClick = onClick, hero = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Palette.BronzeShadow)
                        .padding(horizontal = Space.xs, vertical = 2.dp),
                ) {
                    Icon(AppIcons.Sparkle, contentDescription = null, tint = Palette.BronzeLight, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.size(Space.xxs))
                    Text(Strings.aiBadge, style = MaterialTheme.typography.labelSmall, color = Palette.BronzeLight)
                }
                Spacer(Modifier.height(Space.sm))
                Text(Strings.capturePhotoTitle, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(Space.xxs))
                Text(Strings.capturePhotoText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.size(Space.md))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(96.dp).clip(RoundedCornerShape(Radius.lg)).background(Palette.Deep)
                    .scanSweep(periodMs = 2_600, gridStep = 12.dp),
            ) {
                Icon(AppIcons.PhotoCamera, contentDescription = null, tint = Palette.Bronze, modifier = Modifier.size(36.dp))
                ViewfinderCorners(Modifier.fillMaxSize().padding(Space.xs), stroke = 2.dp, length = 16.dp, radius = 8.dp)
            }
        }
    }
}

@Composable
private fun CaptureTile(
    icon: ImageVector,
    title: String,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OdysseyCard(modifier, onClick = onClick) {
        // The same tile as the exercises' letter tiles: Hull, a fine bronze edge, a bronze glyph —
        // a second-rank way in that still clearly belongs with the AI card above it.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(Radius.sm))
                .background(Palette.Hull)
                .border(1.dp, Palette.BronzeDeep.copy(alpha = 0.6f), RoundedCornerShape(Radius.sm)),
        ) {
            Icon(icon, contentDescription = null, tint = Palette.Bronze, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(Space.sm))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private const val DEFAULT_GRAMS = 100_00L

/** "RECENTE", "ALIMENTELE MELE": the same label as "SAU CAUTĂ" above the field, on the screen's edge. */
private fun LazyListScope.section(title: String, visible: Boolean) {
    if (!visible) return
    item(key = "section-$title") {
        SectionLabel(title, Modifier.padding(horizontal = Space.screen).padding(top = Space.md, bottom = Space.xxs))
    }
}

@Composable
private fun FoodRow(food: FoodItem, grams: Long? = null, onClick: () -> Unit, onEdit: (() -> Unit)? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = Strings.add, onClick = onClick).padding(start = Space.md, end = Space.xxs, top = Space.xs, bottom = Space.xs),
    ) {
        Column(Modifier.weight(1f).padding(end = Space.xs)) {
            Text(displayFoodName(food.name), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                foodRowDetails(food.brand, food.nutrients, grams),
                style = MaterialTheme.typography.bodySmall.merge(TabularNumbers),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // The same action pair as a meal in Nutrition: the secondary action grey (edit, for your own
        // foods), "+" in bronze as the row's main one. The "+" does what tapping the row does —
        // it just makes "add" visible.
        if (onEdit != null) {
            IconButton(onClick = onEdit) {
                Icon(AppIcons.Edit, contentDescription = Strings.editFood, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        IconButton(onClick = onClick) {
            Icon(AppIcons.Add, contentDescription = Strings.add + " " + displayFoodName(food.name), tint = Palette.Bronze)
        }
    }
}
