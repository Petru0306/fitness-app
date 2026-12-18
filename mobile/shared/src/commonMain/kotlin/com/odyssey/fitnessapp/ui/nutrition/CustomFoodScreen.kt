package com.odyssey.fitnessapp.ui.nutrition

import com.odyssey.fitnessapp.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.CustomFoodDraft
import com.odyssey.fitnessapp.data.repository.FoodProblem
import com.odyssey.fitnessapp.data.repository.FoodRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.domain.Nutrients
import com.odyssey.fitnessapp.domain.formatHundredths
import com.odyssey.fitnessapp.domain.parseHundredths
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.ConfirmDialog
import com.odyssey.fitnessapp.ui.components.FieldCaption
import com.odyssey.fitnessapp.ui.components.PrimaryButton
import com.odyssey.fitnessapp.ui.components.SectionHeader
import com.odyssey.fitnessapp.ui.theme.TabularNumbers
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The form as typed; numbers stay text until saved, so half-typed values ("12,") are not lost. */
data class CustomFoodForm(
    val name: String = "",
    val brand: String = "",
    val kcal: String = "",
    val protein: String = "",
    val carbs: String = "",
    val fat: String = "",
    val servingGrams: String = "",
    val servingLabel: String = "",
)

class CustomFoodViewModel(
    private val foodId: String?,
    private val foods: FoodRepository,
    private val sync: SyncCoordinator,
    /** A new food can start with a name and brand already known (a product scanned by barcode). */
    prefillName: String? = null,
    prefillBrand: String? = null,
) : ViewModel() {
    private val _form = MutableStateFlow(CustomFoodForm(name = prefillName.orEmpty(), brand = prefillBrand.orEmpty()))
    val form: StateFlow<CustomFoodForm> = _form.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    val isEdit: Boolean get() = foodId != null

    init {
        if (foodId != null) {
            viewModelScope.launch {
                foods.food(foodId)?.let { f ->
                    _form.value = CustomFoodForm(
                        name = f.name,
                        brand = f.brand.orEmpty(),
                        kcal = formatHundredths(f.nutrients.kcalX100),
                        protein = formatHundredths(f.nutrients.proteinX100),
                        carbs = formatHundredths(f.nutrients.carbsX100),
                        fat = formatHundredths(f.nutrients.fatX100),
                        servingGrams = f.servingGramsX100?.let(::formatHundredths).orEmpty(),
                        servingLabel = f.servingLabel.orEmpty(),
                    )
                }
            }
        }
    }

    fun edit(change: (CustomFoodForm) -> CustomFoodForm) {
        _form.value = change(_form.value)
        _error.value = null
    }

    fun save(onSaved: () -> Unit) {
        val f = _form.value
        val numbers = listOf(f.kcal, f.protein, f.carbs, f.fat).map { parseHundredths(it.ifBlank { "0" }) }
        val serving = if (f.servingGrams.isBlank()) null else parseHundredths(f.servingGrams)
        if (numbers.any { it == null } || (f.servingGrams.isNotBlank() && serving == null)) {
            _error.value = Strings.errorNumber
            return
        }
        val draft = CustomFoodDraft(
            id = foodId,
            name = f.name,
            brand = f.brand,
            nutrients = Nutrients(numbers[0]!!, numbers[1]!!, numbers[2]!!, numbers[3]!!),
            servingGramsX100 = serving,
            servingLabel = f.servingLabel,
        )
        foods.validate(draft)?.let {
            _error.value = message(it)
            return
        }
        viewModelScope.launch {
            foods.saveCustom(draft)
            sync.requestSync()
            onSaved()
        }
    }

    fun delete(onDeleted: () -> Unit) {
        val id = foodId ?: return
        viewModelScope.launch {
            foods.deleteCustom(id)
            sync.requestSync()
            onDeleted()
        }
    }

    private fun message(problem: FoodProblem) = when (problem) {
        FoodProblem.NAME_MISSING, FoodProblem.NAME_TOO_LONG -> Strings.errorFoodName
        FoodProblem.KCAL_OUT_OF_RANGE -> Strings.errorFoodKcal
        FoodProblem.MACRO_OUT_OF_RANGE -> Strings.errorFoodMacro
        FoodProblem.SERVING_OUT_OF_RANGE -> Strings.errorFoodServing
        FoodProblem.LABEL_TOO_LONG -> Strings.errorFoodLabel
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomFoodScreen(viewModel: CustomFoodViewModel, onDone: () -> Unit) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (viewModel.isEdit) Strings.editFood else Strings.newFood) },
                navigationIcon = { BackButton(onDone) },
                actions = {
                    if (viewModel.isEdit) {
                        IconButton(onClick = { confirmDelete = true }) { Icon(AppIcons.Delete, contentDescription = Strings.delete) }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(Space.sm),
            modifier = Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(Space.md),
        ) {
            // Every field with its caption above; the groups (values per 100 g, serving) under section labels.
            CaptionedField(Strings.foodName) { name ->
                OutlinedTextField(
                    value = form.name,
                    onValueChange = { v -> viewModel.edit { it.copy(name = v) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = name },
                )
            }
            CaptionedField(Strings.brand) { name ->
                OutlinedTextField(
                    value = form.brand,
                    onValueChange = { v -> viewModel.edit { it.copy(brand = v) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = name },
                )
            }
            SectionHeader(Strings.per100g, Modifier.padding(top = Space.sm))
            NumberField(Strings.goalKcal, form.kcal) { v -> viewModel.edit { it.copy(kcal = v) } }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                NumberField(Strings.protein, form.protein, Modifier.weight(1f)) { v -> viewModel.edit { it.copy(protein = v) } }
                NumberField(Strings.carbs, form.carbs, Modifier.weight(1f)) { v -> viewModel.edit { it.copy(carbs = v) } }
                NumberField(Strings.fat, form.fat, Modifier.weight(1f)) { v -> viewModel.edit { it.copy(fat = v) } }
            }
            SectionHeader(Strings.serving, Modifier.padding(top = Space.sm))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                NumberField(Strings.servingGramsShort, form.servingGrams, Modifier.weight(1f)) { v -> viewModel.edit { it.copy(servingGrams = v) } }
                CaptionedField(Strings.servingLabelCaption, Modifier.weight(1.4f)) { name ->
                    OutlinedTextField(
                        value = form.servingLabel,
                        onValueChange = { v -> viewModel.edit { it.copy(servingLabel = v) } },
                        placeholder = { Text(Strings.servingLabelPlaceholder) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = name },
                    )
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            PrimaryButton(Strings.save, { viewModel.save(onDone) }, modifier = Modifier.fillMaxWidth().padding(top = Space.sm))
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = Strings.deleteFoodTitle,
            text = Strings.deleteFoodText,
            confirmLabel = Strings.delete,
            onConfirm = {
                confirmDelete = false
                viewModel.delete(onDone)
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

/** A caption above its field (no floating labels); the field gets the caption as its spoken name. */
@Composable
internal fun CaptionedField(caption: String, modifier: Modifier = Modifier.fillMaxWidth(), field: @Composable (String) -> Unit) {
    Column(modifier) {
        FieldCaption(caption, Modifier.padding(bottom = Space.xxs))
        field(caption)
    }
}

/** A decimal number with its caption above, tabular figures. */
@Composable
internal fun NumberField(label: String, value: String, modifier: Modifier = Modifier.fillMaxWidth(), onChange: (String) -> Unit) {
    CaptionedField(label, modifier) { name ->
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            textStyle = MaterialTheme.typography.bodyLarge.merge(TabularNumbers),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = name },
        )
    }
}
