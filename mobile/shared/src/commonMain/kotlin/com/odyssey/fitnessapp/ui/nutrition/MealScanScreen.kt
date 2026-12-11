package com.odyssey.fitnessapp.ui.nutrition

import com.odyssey.fitnessapp.ui.components.OdysseyCard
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.auth.AuthRepository
import com.odyssey.fitnessapp.data.remote.ApiException
import com.odyssey.fitnessapp.data.repository.MealScanAvailability
import com.odyssey.fitnessapp.data.repository.MealScanRepository
import com.odyssey.fitnessapp.data.repository.NutritionRepository
import com.odyssey.fitnessapp.data.repository.ScanOutcome
import com.odyssey.fitnessapp.data.repository.ScannedFood
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.domain.Meal
import com.odyssey.fitnessapp.domain.Nutrients
import com.odyssey.fitnessapp.domain.NutritionRules
import com.odyssey.fitnessapp.domain.formatHundredths
import com.odyssey.fitnessapp.domain.formatWhole
import com.odyssey.fitnessapp.domain.parseHundredths
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.delete
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberCameraPickerLauncher
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.readBytes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** One estimate on the review list. */
data class ScanItem(val food: ScannedFood, val selected: Boolean = true)

sealed interface ScanScreenState {
    data object Ready : ScanScreenState
    data object Analyzing : ScanScreenState
    data class Review(val items: List<ScanItem>, val note: String?) : ScanScreenState
    /** [message] explains why there's nothing to review. */
    data class Failed(val message: String) : ScanScreenState
}

class MealScanViewModel(
    val day: LocalDate,
    initialMeal: Meal,
    private val scans: MealScanRepository,
    private val nutrition: NutritionRepository,
    private val auth: AuthRepository,
    private val sync: SyncCoordinator,
) : ViewModel() {
    private val _state = MutableStateFlow<ScanScreenState>(ScanScreenState.Ready)
    val state: StateFlow<ScanScreenState> = _state.asStateFlow()

    /** Null until known (or when offline). */
    private val _availability = MutableStateFlow<MealScanAvailability?>(null)
    val availability: StateFlow<MealScanAvailability?> = _availability.asStateFlow()

    private val _meal = MutableStateFlow(initialMeal)
    val meal: StateFlow<Meal> = _meal.asStateFlow()

    init {
        refreshAvailability()
    }

    private fun refreshAvailability() {
        viewModelScope.launch {
            try {
                _availability.value = scans.availability()
            } catch (e: ApiException.Unauthorized) {
                auth.onUnauthorized()
            }
        }
    }

    fun setMeal(meal: Meal) {
        _meal.value = meal
    }

    fun analyze(picture: ByteArray) {
        if (_state.value == ScanScreenState.Analyzing) return
        _state.value = ScanScreenState.Analyzing
        viewModelScope.launch {
            val outcome = try {
                scans.scan(picture)
            } catch (e: ApiException.Unauthorized) {
                auth.onUnauthorized()
                return@launch
            }
            _state.value = when (outcome) {
                is ScanOutcome.Estimated -> {
                    _availability.update { it?.copy(remainingToday = outcome.remainingToday) }
                    if (outcome.foods.isEmpty()) ScanScreenState.Failed(outcome.note ?: Strings.scanNothing)
                    else ScanScreenState.Review(outcome.foods.map { ScanItem(it) }, outcome.note)
                }
                ScanOutcome.LimitReached -> {
                    _availability.update { it?.copy(remainingToday = 0) }
                    ScanScreenState.Failed(Strings.scanLimitReached)
                }
                ScanOutcome.Unavailable -> ScanScreenState.Failed(Strings.scanUnavailable)
                ScanOutcome.Offline -> ScanScreenState.Failed(Strings.scanOffline)
                ScanOutcome.Rejected -> ScanScreenState.Failed(Strings.scanRejected)
            }
        }
    }

    fun reset() {
        _state.value = ScanScreenState.Ready
    }

    fun toggle(index: Int) = updateItems { items -> items.mapIndexed { i, it -> if (i == index) it.copy(selected = !it.selected) else it } }

    fun edit(index: Int, food: ScannedFood) = updateItems { items -> items.mapIndexed { i, it -> if (i == index) it.copy(food = food) else it } }

    fun isLoggable(food: ScannedFood) = scans.isLoggable(food)

    fun logSelected(onDone: () -> Unit) {
        val review = _state.value as? ScanScreenState.Review ?: return
        val chosen = review.items.filter { it.selected }.map { it.food }
        if (chosen.isEmpty() || !chosen.all(scans::isLoggable)) return
        viewModelScope.launch {
            nutrition.logScanned(day, _meal.value, chosen)
            sync.requestSync()
            onDone()
        }
    }

    private fun updateItems(change: (List<ScanItem>) -> List<ScanItem>) {
        _state.update { s -> if (s is ScanScreenState.Review) s.copy(items = change(s.items)) else s }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MealScanScreen(viewModel: MealScanViewModel, onDone: () -> Unit, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val availability by viewModel.availability.collectAsStateWithLifecycle()
    val meal by viewModel.meal.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()

    fun receive(file: PlatformFile?, temporary: Boolean) {
        if (file == null) return
        scope.launch {
            val bytes = runCatching { file.readBytes() }.getOrNull()
            // The camera writes a full-size copy to the cache; the meal photo is never kept.
            if (temporary) runCatching { file.delete(mustExist = false) }
            if (bytes != null) viewModel.analyze(bytes)
        }
    }
    val camera = rememberCameraPickerLauncher { receive(it, temporary = true) }
    val gallery = rememberFilePickerLauncher(type = FileKitType.Image) { receive(it, temporary = false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(Strings.scanMeal) },
                navigationIcon = { BackButton(onBack) },
                actions = { MealPicker(meal, viewModel::setMeal) },
            )
        },
        bottomBar = {
            val review = state as? ScanScreenState.Review
            if (review != null) {
                val chosen = review.items.filter { it.selected }
                Button(
                    onClick = { viewModel.logSelected(onDone) },
                    enabled = chosen.isNotEmpty() && chosen.all { viewModel.isLoggable(it.food) },
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                ) { Text(Strings.addScanned(chosen.size)) }
            }
        },
    ) { padding ->
        when (val s = state) {
            ScanScreenState.Ready, is ScanScreenState.Failed -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(24.dp),
            ) {
                Text(
                    if (s is ScanScreenState.Failed) s.message else Strings.scanIntro,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
                val a = availability
                when {
                    a == null -> Unit
                    !a.enabled -> Text(Strings.scanDisabled, color = MaterialTheme.colorScheme.error)
                    else -> Text(
                        Strings.scansLeft(a.remainingToday, a.dailyLimit),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // Unknown availability (offline at open) still lets the user try; the scan reports why it fails.
                val canScan = a == null || (a.enabled && a.remainingToday > 0)
                Button(onClick = { camera.launch() }, enabled = canScan, modifier = Modifier.fillMaxWidth()) {
                    Icon(AppIcons.PhotoCamera, contentDescription = null)
                    Spacer(Modifier.padding(4.dp))
                    Text(Strings.takePhoto)
                }
                OutlinedButton(onClick = { gallery.launch() }, enabled = canScan, modifier = Modifier.fillMaxWidth()) {
                    Icon(AppIcons.Image, contentDescription = null)
                    Spacer(Modifier.padding(4.dp))
                    Text(Strings.pickPhoto)
                }
            }
            ScanScreenState.Analyzing -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text(Strings.scanAnalyzing)
            }
            is ScanScreenState.Review -> LazyColumn(
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                item {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(Strings.scanReview, style = MaterialTheme.typography.bodyMedium)
                        s.note?.let {
                            OdysseyCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues()) {
                                Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                            }
                        }
                    }
                }
                itemsIndexed(s.items) { index, item ->
                    ScanRow(item, onToggle = { viewModel.toggle(index) }, onEdit = { editing = index })
                }
                item {
                    TextButton(onClick = viewModel::reset, modifier = Modifier.padding(horizontal = 8.dp)) { Text(Strings.scanAgain) }
                }
            }
        }
    }

    val review = state as? ScanScreenState.Review
    val index = editing
    if (review != null && index != null && index in review.items.indices) {
        EstimateDialog(
            food = review.items[index].food,
            isValid = viewModel::isLoggable,
            onSave = { viewModel.edit(index, it); editing = null },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun MealPicker(meal: Meal, onPick: (Meal) -> Unit) {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text(Strings.mealName(meal)) }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        Meal.entries.forEach { m ->
            DropdownMenuItem(text = { Text(Strings.mealName(m)) }, onClick = { onPick(m); open = false })
        }
    }
}

@Composable
private fun ScanRow(item: ScanItem, onToggle: () -> Unit, onEdit: () -> Unit) {
    val portion = NutritionRules.portion(item.food.gramsX100, item.food.nutrients)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onEdit).padding(end = 16.dp, top = 4.dp, bottom = 4.dp),
    ) {
        Checkbox(checked = item.selected, onCheckedChange = { onToggle() })
        Column(Modifier.weight(1f)) {
            Text(item.food.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${formatGrams(item.food.gramsX100)} g · ${formatWhole(portion.kcalX100)} ${Strings.kcal} · " +
                    "${Strings.proteinShort} ${formatWhole(portion.proteinX100)} · ${Strings.carbsShort} ${formatWhole(portion.carbsX100)} · " +
                    "${Strings.fatShort} ${formatWhole(portion.fatX100)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(AppIcons.Edit, contentDescription = Strings.editEstimate)
    }
}

@Composable
private fun EstimateDialog(
    food: ScannedFood,
    isValid: (ScannedFood) -> Boolean,
    onSave: (ScannedFood) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(food.name) }
    var grams by remember { mutableStateOf(formatHundredths(food.gramsX100)) }
    var kcal by remember { mutableStateOf(formatHundredths(food.nutrients.kcalX100)) }
    var protein by remember { mutableStateOf(formatHundredths(food.nutrients.proteinX100)) }
    var carbs by remember { mutableStateOf(formatHundredths(food.nutrients.carbsX100)) }
    var fat by remember { mutableStateOf(formatHundredths(food.nutrients.fatX100)) }

    val parsed = run {
        val g = parseHundredths(grams)
        val k = parseHundredths(kcal)
        val p = parseHundredths(protein)
        val c = parseHundredths(carbs)
        val f = parseHundredths(fat)
        if (g == null || k == null || p == null || c == null || f == null) null
        else ScannedFood(name.trim(), g, Nutrients(k, p, c, f))
    }
    val valid = parsed != null && isValid(parsed)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Strings.editEstimate) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(Strings.foodName) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                NumberField(grams, { grams = it }, Strings.quantity, Strings.grams)
                Text(Strings.per100g, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                NumberField(kcal, { kcal = it }, Strings.kcal, Strings.kcal)
                NumberField(protein, { protein = it }, Strings.protein, Strings.grams)
                NumberField(carbs, { carbs = it }, Strings.carbs, Strings.grams)
                NumberField(fat, { fat = it }, Strings.fat, Strings.grams)
                if (!valid) {
                    Text(
                        listOf(Strings.errorFoodName, Strings.quantityInvalid, Strings.errorFoodKcal, Strings.errorFoodMacro)
                            .joinToString("\n"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { parsed?.let(onSave) }, enabled = valid) { Text(Strings.save) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Strings.cancel) } },
    )
}

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String, suffix: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        suffix = { Text(suffix) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}
