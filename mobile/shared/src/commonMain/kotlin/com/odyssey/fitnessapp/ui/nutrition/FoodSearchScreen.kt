package com.odyssey.fitnessapp.ui.nutrition

import androidx.compose.foundation.clickable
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
import com.odyssey.fitnessapp.domain.formatWhole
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
    val meal: Meal,
    private val foods: FoodRepository,
    private val nutrition: NutritionRepository,
    private val auth: AuthRepository,
    private val sync: SyncCoordinator,
) : ViewModel() {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodSearchScreen(
    viewModel: FoodSearchViewModel,
    onNewFood: () -> Unit,
    onScan: () -> Unit,
    onEditFood: (String) -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    val myFoods by viewModel.myFoods.collectAsStateWithLifecycle()
    var picked by remember { mutableStateOf<Picked?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(Strings.mealName(viewModel.meal)) },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    IconButton(onClick = onScan) { Icon(AppIcons.PhotoCamera, contentDescription = Strings.scanMeal) }
                    IconButton(onClick = onNewFood) { Icon(AppIcons.Add, contentDescription = Strings.newFood) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::setQuery,
                placeholder = { Text(Strings.searchFood) },
                leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            when (val s = state) {
                SearchState.Searching -> LinearProgressIndicator(Modifier.fillMaxWidth())
                is SearchState.Done -> if (s.result.offline || !s.result.complete) {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            if (s.result.offline) Strings.searchOffline else Strings.searchPartial,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
                SearchState.Idle -> Unit
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), modifier = Modifier.fillMaxSize()) {
                when (val s = state) {
                    is SearchState.Done -> {
                        if (s.result.foods.isEmpty()) item { EmptyState(Strings.noFoodResults) }
                        items(s.result.foods, key = { "r-" + it.id }) { food ->
                            FoodRow(food, onClick = { picked = Picked(food, food.servingGramsX100 ?: DEFAULT_GRAMS) })
                        }
                    }
                    SearchState.Searching -> Unit
                    SearchState.Idle -> {
                        if (recent.isEmpty() && myFoods.isEmpty()) item { EmptyState(Strings.searchHint) }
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
    }

    picked?.let { (food, grams) ->
        QuantityDialog(
            title = food.name,
            subtitle = food.brand,
            nutrients = food.nutrients,
            servingGramsX100 = food.servingGramsX100,
            servingLabel = food.servingLabel,
            initialGramsX100 = grams,
            initialMeal = viewModel.meal,
            confirmLabel = Strings.add,
            onConfirm = { meal, g ->
                picked = null
                viewModel.log(food, meal, g, onDone)
            },
            onDismiss = { picked = null },
        )
    }
}

private const val DEFAULT_GRAMS = 100_00L

private fun LazyListScope.section(title: String, visible: Boolean) {
    if (!visible) return
    item(key = "section-$title") {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
        )
    }
}

@Composable
private fun FoodRow(food: FoodItem, grams: Long? = null, onClick: () -> Unit, onEdit: (() -> Unit)? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(food.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val details = listOfNotNull(
                food.brand,
                grams?.let { "${formatGrams(it)} g" },
                Strings.per100(formatWhole(food.nutrients.kcalX100)),
            )
            Text(
                details.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onEdit != null) {
            IconButton(onClick = onEdit) { Icon(AppIcons.Edit, contentDescription = Strings.editFood) }
        }
    }
}
