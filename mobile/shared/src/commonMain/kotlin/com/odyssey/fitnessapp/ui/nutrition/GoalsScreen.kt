package com.odyssey.fitnessapp.ui.nutrition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.auth.AuthRepository
import com.odyssey.fitnessapp.data.remote.ApiException
import com.odyssey.fitnessapp.data.repository.NutritionRepository
import com.odyssey.fitnessapp.domain.NutritionRules
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.PrimaryButton
import com.odyssey.fitnessapp.ui.components.SectionHeader
import com.odyssey.fitnessapp.ui.theme.Space
import com.odyssey.fitnessapp.ui.theme.TabularNumbers
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class GoalForm(val kcal: String = "", val protein: String = "", val carbs: String = "", val fat: String = "") {
    fun values(): List<Int?> = listOf(kcal, protein, carbs, fat).map { it.trim().toIntOrNull() }
}

class GoalsViewModel(
    private val nutrition: NutritionRepository,
    private val auth: AuthRepository,
) : ViewModel() {
    private val _form = MutableStateFlow(GoalForm())
    val form: StateFlow<GoalForm> = _form.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    init {
        viewModelScope.launch {
            NutritionRules.goalFor(nutrition.today(), nutrition.observeGoals().first())?.let {
                _form.value = GoalForm(it.kcal.toString(), it.proteinG.toString(), it.carbsG.toString(), it.fatG.toString())
            }
        }
    }

    fun edit(change: (GoalForm) -> GoalForm) {
        _form.value = change(_form.value)
        _error.value = null
    }

    fun save(onSaved: () -> Unit) {
        if (_saving.value) return
        val (kcal, protein, carbs, fat) = _form.value.values()
        if (kcal == null || protein == null || carbs == null || fat == null || !nutrition.validateGoal(kcal, protein, carbs, fat)) {
            _error.value = Strings.goalsInvalid
            return
        }
        _saving.value = true
        viewModelScope.launch {
            try {
                nutrition.setGoal(kcal, protein, carbs, fat)
                onSaved()
            } catch (e: ApiException.Unauthorized) {
                auth.onUnauthorized()
            } catch (e: ApiException) {
                _error.value = Strings.goalsNeedConnection
            } finally {
                _saving.value = false
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalsScreen(viewModel: GoalsViewModel, onDone: () -> Unit, onOpenPlanner: () -> Unit) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()

    Scaffold(topBar = { TopAppBar(title = { Text(Strings.goals) }, navigationIcon = { BackButton(onDone) }) }) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(Space.sm),
            modifier = Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(Space.screen),
        ) {
            OdysseyCard(onClick = onOpenPlanner, hero = true, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Strings.planner, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(Space.xxs))
                        Text(Strings.plannerHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(AppIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
            }
            SectionHeader(Strings.orByHand, Modifier.padding(top = Space.xs))
            IntField(Strings.goalKcal, form.kcal) { v -> viewModel.edit { it.copy(kcal = v) } }
            IntField(Strings.goalProtein, form.protein) { v -> viewModel.edit { it.copy(protein = v) } }
            IntField(Strings.goalCarbs, form.carbs) { v -> viewModel.edit { it.copy(carbs = v) } }
            IntField(Strings.goalFat, form.fat) { v -> viewModel.edit { it.copy(fat = v) } }
            val (_, p, c, f) = form.values()
            if (p != null && c != null && f != null) {
                Text(
                    Strings.macroCalories(p * 4 + c * 4 + f * 9),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(Strings.goalsApplyFromToday, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            PrimaryButton(Strings.save, { viewModel.save(onDone) }, loading = saving)
        }
    }
}

/** A whole number with its caption above (as every field of the app), tabular figures. */
@Composable
private fun IntField(label: String, value: String, onChange: (String) -> Unit) {
    CaptionedField(label) { name ->
        OutlinedTextField(
            value = value,
            onValueChange = { v -> onChange(v.filter(Char::isDigit).take(5)) },
            textStyle = MaterialTheme.typography.bodyLarge.merge(TabularNumbers),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = name },
        )
    }
}
