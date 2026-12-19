package com.odyssey.fitnessapp.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.repository.TrainingProfileRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.domain.BodyArea
import com.odyssey.fitnessapp.domain.GoalQuestionnaireRules
import com.odyssey.fitnessapp.domain.Sex
import com.odyssey.fitnessapp.domain.SetupStep
import com.odyssey.fitnessapp.domain.TrainingProfile
import com.odyssey.fitnessapp.domain.TrainingProfileRules
import com.odyssey.fitnessapp.domain.WeightUnit
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.BirthDateField
import com.odyssey.fitnessapp.ui.components.ChoiceChips
import com.odyssey.fitnessapp.ui.components.FieldCaption
import com.odyssey.fitnessapp.ui.components.MultiChoiceChips
import com.odyssey.fitnessapp.ui.components.Note
import com.odyssey.fitnessapp.ui.components.NumberField
import com.odyssey.fitnessapp.ui.components.SectionHeader
import com.odyssey.fitnessapp.ui.nutrition.HeightInput
import com.odyssey.fitnessapp.ui.setup.EditProfile
import com.odyssey.fitnessapp.ui.setup.EquipmentChoices
import com.odyssey.fitnessapp.ui.setup.ExperienceChoices
import com.odyssey.fitnessapp.ui.setup.FocusChoices
import com.odyssey.fitnessapp.ui.setup.GuidanceChoices
import com.odyssey.fitnessapp.ui.setup.ScheduleChoices
import com.odyssey.fitnessapp.ui.theme.Space
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ProfileFormState(
    val loaded: Boolean = false,
    val profile: TrainingProfile = TrainingProfile(),
    val areas: Set<BodyArea> = emptySet(),
    val unit: WeightUnit = WeightUnit.KG,
    /** As typed; the profile only takes complete, valid values. */
    val birthDigits: String = "",
    val height: String = "",
    val birthInvalid: Boolean = false,
)

/** The whole profile on one page. Every change is saved as it is made; it syncs when the page closes. */
class TrainingProfileViewModel(
    private val profiles: TrainingProfileRepository,
    private val account: ProfileRepository,
    private val sync: SyncCoordinator,
) : ViewModel() {
    private val _state = MutableStateFlow(ProfileFormState())
    val state: StateFlow<ProfileFormState> = _state.asStateFlow()

    /** Quick taps are written in the order they were made. */
    private val writes = Mutex()

    init {
        viewModelScope.launch {
            val unit = account.observeWeightUnit().first()
            val profile = profiles.current() ?: TrainingProfile()
            val areas = profiles.observeAreasToAvoid().first()
            _state.value = ProfileFormState(
                loaded = true,
                profile = profile,
                areas = areas,
                unit = unit,
                birthDigits = profile.birthDate?.let(TrainingProfileRules::birthDateDigits) ?: "",
                height = profile.heightCm?.let { HeightInput.text(it, unit) } ?: "",
            )
        }
    }

    fun edit(change: (TrainingProfile) -> TrainingProfile) {
        _state.update { it.copy(profile = change(it.profile)) }
        viewModelScope.launch { writes.withLock { profiles.update { _state.value.profile } } }
    }

    fun editBirthDate(digits: String) {
        val date = TrainingProfileRules.parseBirthDate(digits, profiles.today())
        _state.update { it.copy(birthDigits = digits, birthInvalid = digits.length == 8 && date == null) }
        if (date != null || digits.isEmpty()) edit { it.copy(birthDate = date) }
    }

    fun editHeight(text: String) {
        val clean = HeightInput.clean(text)
        val cm = HeightInput.parseCm(clean, _state.value.unit)
        _state.update { it.copy(height = clean) }
        if (clean.isEmpty() || (cm != null && cm in GoalQuestionnaireRules.HEIGHT_CM)) edit { it.copy(heightCm = cm) }
    }

    fun toggleArea(area: BodyArea) {
        _state.update { it.copy(areas = if (area in it.areas) it.areas - area else it.areas + area) }
        viewModelScope.launch { writes.withLock { profiles.setAreasToAvoid(_state.value.areas) } }
    }

    override fun onCleared() = sync.requestSync()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrainingProfileScreen(viewModel: TrainingProfileViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { TopAppBar(title = { Text(Strings.trainingProfile) }, navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        if (!state.loaded) return@Scaffold
        val profile = state.profile
        val edit: EditProfile = viewModel::edit
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = Space.screen, end = Space.screen, bottom = Space.section),
        ) {
            Note(Strings.trainingProfileNote)
            FormSection(Strings.setupSection(SetupStep.FOCUS)) { FocusChoices(profile, edit) }
            FormSection(Strings.setupSection(SetupStep.EXPERIENCE)) { ExperienceChoices(profile, edit) }
            FormSection(Strings.setupSection(SetupStep.SCHEDULE)) { ScheduleChoices(profile, edit) }
            FormSection(Strings.setupSection(SetupStep.EQUIPMENT)) { EquipmentChoices(profile, edit) }
            FormSection(Strings.setupSection(SetupStep.GUIDANCE)) { GuidanceChoices(profile, edit) }
            FormSection(Strings.priorityMuscles) {
                Note(Strings.priorityMusclesNote(TrainingProfileRules.MAX_PRIORITY_MUSCLES))
                MultiChoiceChips(Strings.trainableMuscles.map { it to Strings.muscle(it) }, profile.priorityMuscles) { key ->
                    edit { TrainingProfileRules.togglePriority(it, key) }
                }
            }
            FormSection(Strings.areasToAvoid) {
                Note(Strings.areasToAvoidNote)
                MultiChoiceChips(BodyArea.entries.map { it to Strings.bodyArea(it) }, state.areas, viewModel::toggleArea)
            }
            FormSection(Strings.qBody) {
                Column {
                    FieldCaption(Strings.sexCaption, Modifier.padding(bottom = Space.xxs))
                    ChoiceChips(listOf(Sex.MALE to Strings.sexMale, Sex.FEMALE to Strings.sexFemale), profile.sex) { sex ->
                        edit { it.copy(sex = sex) }
                    }
                }
                BirthDateField(state.birthDigits, viewModel::editBirthDate, state.birthInvalid)
                NumberField(
                    if (state.unit == WeightUnit.LBS) Strings.heightIn else Strings.heightCm,
                    state.height, viewModel::editHeight,
                )
                Note(Strings.bodyNote)
            }
        }
    }
}

@Composable
private fun FormSection(title: String, content: @Composable () -> Unit) {
    SectionHeader(title, Modifier.padding(top = Space.section, bottom = Space.xs))
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) { content() }
}
