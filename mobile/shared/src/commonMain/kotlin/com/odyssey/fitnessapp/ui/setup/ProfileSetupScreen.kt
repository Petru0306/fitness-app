package com.odyssey.fitnessapp.ui.setup

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.NutritionRepository
import com.odyssey.fitnessapp.data.repository.TrainingProfileRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.domain.SetupStep
import com.odyssey.fitnessapp.domain.TrainingProfile
import com.odyssey.fitnessapp.domain.TrainingProfileRules
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.Amphora
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.GhostButton
import com.odyssey.fitnessapp.ui.components.Note
import com.odyssey.fitnessapp.ui.components.PrimaryButton
import com.odyssey.fitnessapp.ui.components.Question
import com.odyssey.fitnessapp.ui.components.SecondaryButton
import com.odyssey.fitnessapp.ui.theme.Motion
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Space
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where the setup stands: the training questions, then the offer of daily targets, then out. */
enum class SetupStage { QUESTIONS, TARGETS_OFFER, DONE }

data class SetupState(
    val profile: TrainingProfile = TrainingProfile(),
    val step: Int = 0,
    val stage: SetupStage = SetupStage.QUESTIONS,
    val saving: Boolean = false,
) {
    val currentStep: SetupStep get() = SetupStep.entries[step]
    val canContinue: Boolean get() = TrainingProfileRules.canContinue(currentStep, profile)
}

/**
 * The questions right after the first sign-in: five short ones about training (saved together at
 * the end, offline too), then the daily targets. "Mai târziu" leaves at any point; the profile tab
 * has everything afterwards.
 */
class ProfileSetupViewModel(
    private val profiles: TrainingProfileRepository,
    private val nutrition: NutritionRepository,
    private val sync: SyncCoordinator,
) : ViewModel() {
    private val _state = MutableStateFlow(SetupState())
    val state: StateFlow<SetupState> = _state.asStateFlow()

    fun answer(change: (TrainingProfile) -> TrainingProfile) = _state.update { it.copy(profile = change(it.profile)) }

    fun next() {
        val current = _state.value
        if (!current.canContinue || current.saving || current.stage != SetupStage.QUESTIONS) return
        if (current.step < SetupStep.entries.lastIndex) {
            _state.update { it.copy(step = it.step + 1) }
            return
        }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val a = current.profile
            // Only what was asked here: the rest of a stored profile stays.
            profiles.update {
                it.copy(focus = a.focus, experience = a.experience, daysPerWeek = a.daysPerWeek, sessionMinutes = a.sessionMinutes,
                    gymType = a.gymType, equipment = a.equipment, guided = a.guided)
            }
            profiles.markSetupHandled()
            sync.requestSync()
            // Someone who already has targets isn't asked to compute them again.
            val hasTargets = nutrition.observeGoals().first().isNotEmpty()
            _state.update { it.copy(saving = false, stage = if (hasTargets) SetupStage.DONE else SetupStage.TARGETS_OFFER) }
        }
    }

    /** Only within the questions; the first one has nowhere to go back to. */
    fun previous() = _state.update {
        if (it.stage == SetupStage.QUESTIONS && it.step > 0) it.copy(step = it.step - 1) else it
    }

    /** "Mai târziu", or the targets are set. Answers not finished are dropped: half a profile would look like a whole one. */
    fun leave() {
        viewModelScope.launch {
            profiles.markSetupHandled()
            _state.update { it.copy(stage = SetupStage.DONE) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun ProfileSetupScreen(viewModel: ProfileSetupViewModel, onOpenTargets: () -> Unit, onDone: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.stage) { if (state.stage == SetupStage.DONE) onDone() }
    val asking = state.stage == SetupStage.QUESTIONS
    BackHandler(enabled = asking && state.step > 0) { viewModel.previous() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(Strings.setupTitle) },
                navigationIcon = { if (asking && state.step > 0) BackButton(viewModel::previous) },
                actions = { if (asking) GhostButton(Strings.later, viewModel::leave) },
            )
        },
    ) { padding ->
        if (!asking) {
            TargetsOffer(Modifier.padding(padding), onOpenTargets, viewModel::leave)
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding)) {
            LinearProgressIndicator(
                progress = { (state.step + 1f) / SetupStep.entries.size },
                color = MaterialTheme.colorScheme.primary,
                trackColor = Palette.Rope,
                drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth().padding(horizontal = Space.screen),
            )
            AnimatedContent(
                targetState = state.step,
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally(tween(Motion.MEDIUM)) { w -> if (forward) w / 4 else -w / 4 } + fadeIn(tween(Motion.MEDIUM)))
                        .togetherWith(fadeOut(tween(Motion.FAST)))
                },
                modifier = Modifier.weight(1f),
                label = "setup-step",
            ) { index ->
                val step = SetupStep.entries[index]
                Column(
                    verticalArrangement = Arrangement.spacedBy(Space.sm),
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Space.screen),
                ) {
                    Text(
                        Strings.stepOf(index + 1, SetupStep.entries.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Question(Strings.setupQuestion(step))
                    when (step) {
                        SetupStep.FOCUS -> FocusChoices(state.profile, viewModel::answer)
                        SetupStep.EXPERIENCE -> ExperienceChoices(state.profile, viewModel::answer)
                        SetupStep.SCHEDULE -> ScheduleChoices(state.profile, viewModel::answer)
                        SetupStep.EQUIPMENT -> EquipmentChoices(state.profile, viewModel::answer)
                        SetupStep.GUIDANCE -> GuidanceChoices(state.profile, viewModel::answer)
                    }
                }
            }
            PrimaryButton(
                if (state.step == SetupStep.entries.lastIndex) Strings.done else Strings.next,
                viewModel::next,
                enabled = state.canContinue,
                loading = state.saving,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.sm),
            )
        }
    }
}

@Composable
private fun TargetsOffer(modifier: Modifier, onOpenTargets: () -> Unit, onLater: () -> Unit) {
    Column(modifier.fillMaxSize().padding(Space.screen), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
        ) {
            Amphora(0.6f, Palette.Bronze, Modifier.size(width = 72.dp, height = 96.dp))
            Spacer(Modifier.height(Space.lg))
            Text(Strings.targetsOfferTitle, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.height(Space.sm))
            Text(
                Strings.targetsOfferText,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Space.sm))
            Note(Strings.targetsOfferNote)
        }
        PrimaryButton(Strings.planner, onOpenTargets)
        Spacer(Modifier.height(Space.xs))
        SecondaryButton(Strings.later, onLater, Modifier.fillMaxWidth())
    }
}
