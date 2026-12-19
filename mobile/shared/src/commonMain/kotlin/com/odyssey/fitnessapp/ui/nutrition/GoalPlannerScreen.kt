package com.odyssey.fitnessapp.ui.nutrition

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.auth.AuthRepository
import com.odyssey.fitnessapp.data.remote.ApiException
import com.odyssey.fitnessapp.data.remote.GoalPlanDto
import com.odyssey.fitnessapp.data.repository.BodyWeightRepository
import com.odyssey.fitnessapp.data.repository.GoalCoachAvailability
import com.odyssey.fitnessapp.data.repository.GoalPlanOutcome
import com.odyssey.fitnessapp.data.repository.GoalPlanRepository
import com.odyssey.fitnessapp.data.repository.NutritionRepository
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.repository.TrainingProfileRepository
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.domain.BodyGoal
import com.odyssey.fitnessapp.domain.CarbPreference
import com.odyssey.fitnessapp.domain.GoalAnswers
import com.odyssey.fitnessapp.domain.GoalQuestionnaireRules
import com.odyssey.fitnessapp.domain.GoalStep
import com.odyssey.fitnessapp.domain.Occupation
import com.odyssey.fitnessapp.domain.Pace
import com.odyssey.fitnessapp.domain.Sex
import com.odyssey.fitnessapp.domain.TrainingProfileRules
import com.odyssey.fitnessapp.domain.WeightUnit
import com.odyssey.fitnessapp.domain.formatHundredths
import com.odyssey.fitnessapp.domain.parseHundredths
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.BirthDateField
import com.odyssey.fitnessapp.ui.components.ChoiceCard
import com.odyssey.fitnessapp.ui.components.ChoiceChips
import com.odyssey.fitnessapp.ui.components.Note
import com.odyssey.fitnessapp.ui.components.NumberField
import com.odyssey.fitnessapp.ui.components.Question
import com.odyssey.fitnessapp.ui.components.FieldCaption
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.theme.TabularNumbers
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.odyssey.fitnessapp.ui.components.SectionLabel
import com.odyssey.fitnessapp.ui.components.PrimaryButton
import com.odyssey.fitnessapp.ui.components.SecondaryButton
import com.odyssey.fitnessapp.ui.components.SectionHeader
import com.odyssey.fitnessapp.ui.components.StatTile
import com.odyssey.fitnessapp.ui.theme.Motion
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Space
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.time.Clock

/** Typed text of the number fields, kept apart from the parsed answers so half-typed values survive. */
data class PlannerFields(val birth: String = "", val height: String = "", val weight: String = "", val target: String = "")

data class PlannerState(
    val loaded: Boolean = false,
    val answers: GoalAnswers = GoalAnswers(),
    val fields: PlannerFields = PlannerFields(),
    val unit: WeightUnit = WeightUnit.KG,
    val step: Int = 0,
    val coach: GoalCoachAvailability? = null,
    val weightFromLog: Boolean = false,
    val trainingFromHistory: Boolean = false,
    val planning: Boolean = false,
    val plan: GoalPlanDto? = null,
    val applying: Boolean = false,
    val error: String? = null,
    /** Right after the setup questions: how much they train was just answered. */
    val onboarding: Boolean = false,
) {
    val steps: List<GoalStep> get() = GoalQuestionnaireRules.steps(answers, trainingKnown = onboarding)
    val currentStep: GoalStep get() = steps[step.coerceIn(0, steps.lastIndex)]
    val canContinue: Boolean get() = GoalQuestionnaireRules.canContinue(currentStep, answers)
    val isLastStep: Boolean get() = step >= steps.lastIndex
}

class GoalPlannerViewModel(
    private val goalPlan: GoalPlanRepository,
    private val nutrition: NutritionRepository,
    private val bodyWeight: BodyWeightRepository,
    private val workouts: WorkoutRepository,
    private val profile: ProfileRepository,
    private val auth: AuthRepository,
    private val trainingProfiles: TrainingProfileRepository,
    private val sync: SyncCoordinator,
    private val onboarding: Boolean = false,
) : ViewModel() {
    private val _state = MutableStateFlow(PlannerState(onboarding = onboarding))
    val state: StateFlow<PlannerState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val unit = profile.observeWeightUnit().first()
            val latest = bodyWeight.observeDaily().first().maxByOrNull { it.day }
            val history = workouts.observeHistory().first().map { it.startedAt to it.endedAt }
            // Just asked in the setup: the answer given there counts, not the (hidden) history.
            val training = if (onboarding) null else GoalQuestionnaireRules.trainingFromHistory(history, Clock.System.now())
            val answers = GoalQuestionnaireRules.prefill(goalPlan.savedAnswers(), latest?.let { it.weightMilli / 1000.0 }, training,
                trainingProfiles.current(), trainingProfiles.today())
            _state.update {
                it.copy(
                    loaded = true,
                    answers = answers,
                    unit = unit,
                    fields = PlannerFields(
                        birth = answers.birthDate?.let { TrainingProfileRules.birthDateDigits(LocalDate.parse(it)) } ?: "",
                        height = answers.heightCm?.let { cm -> HeightInput.text(cm, unit) } ?: "",
                        weight = answers.weightKg?.let { kg -> weightText(kg, unit) } ?: "",
                    ),
                    weightFromLog = latest != null,
                    trainingFromHistory = training != null,
                )
            }
        }
        viewModelScope.launch {
            try {
                val coach = goalPlan.availability()
                _state.update { it.copy(coach = coach) }
            } catch (e: ApiException.Unauthorized) {
                auth.onUnauthorized()
            }
        }
    }

    fun answer(change: (GoalAnswers) -> GoalAnswers) = _state.update { it.copy(answers = change(it.answers), error = null) }

    fun editBirthDate(digits: String) = _state.update {
        val today = trainingProfiles.today()
        val date = TrainingProfileRules.parseBirthDate(digits, today)
        it.copy(
            fields = it.fields.copy(birth = digits),
            answers = it.answers.copy(birthDate = date?.toString(), age = date?.let { d -> TrainingProfileRules.ageOn(d, today) }),
        )
    }

    fun editHeight(text: String) = _state.update {
        val clean = HeightInput.clean(text)
        it.copy(fields = it.fields.copy(height = clean), answers = it.answers.copy(heightCm = HeightInput.parseCm(clean, it.unit)))
    }

    fun editWeight(text: String) = _state.update {
        val clean = decimalInput(text)
        it.copy(fields = it.fields.copy(weight = clean), answers = it.answers.copy(weightKg = parseWeight(clean, it.unit)))
    }

    fun editTarget(text: String) = _state.update {
        val clean = decimalInput(text)
        it.copy(fields = it.fields.copy(target = clean), answers = it.answers.copy(targetWeightKg = parseWeight(clean, it.unit)))
    }

    fun next() {
        val current = _state.value
        if (!current.canContinue || current.planning) return
        if (!current.isLastStep) {
            _state.update { it.copy(step = it.step + 1) }
            return
        }
        _state.update { it.copy(planning = true, error = null) }
        viewModelScope.launch {
            try {
                goalPlan.saveAnswers(current.answers)
                keepBodyData(current)
                when (val outcome = goalPlan.plan(current.answers)) {
                    is GoalPlanOutcome.Planned -> _state.update {
                        it.copy(plan = outcome.plan, coach = it.coach?.copy(remainingToday = outcome.plan.coachRemainingToday))
                    }
                    GoalPlanOutcome.Offline -> _state.update { it.copy(error = Strings.plannerOffline) }
                    GoalPlanOutcome.Failed -> _state.update { it.copy(error = Strings.plannerFailed) }
                }
            } catch (e: ApiException.Unauthorized) {
                auth.onUnauthorized()
            } finally {
                _state.update { it.copy(planning = false) }
            }
        }
    }

    /**
     * What was told here belongs to the profile too, and a first weight to the weight log: it would
     * otherwise be asked again. An existing log is left alone — it has its own screen.
     */
    private suspend fun keepBodyData(state: PlannerState) {
        val a = state.answers
        trainingProfiles.update {
            it.copy(sex = a.sex, birthDate = a.birthDate?.let(LocalDate::parse), heightCm = a.heightCm)
        }
        val grams = a.weightKg?.let { (it * 1000).roundToLong() }
        // Corrected and calculated again: the same day's entry follows.
        if (!state.weightFromLog && grams != null && bodyWeight.isValid(grams)) bodyWeight.log(trainingProfiles.today(), grams)
        sync.requestSync()
    }

    /** False when there is no earlier step: the screen closes. */
    fun previous(): Boolean {
        val current = _state.value
        return when {
            current.plan != null -> { _state.update { it.copy(plan = null, step = 0) }; true }
            current.step > 0 -> { _state.update { it.copy(step = it.step - 1, error = null) }; true }
            else -> false
        }
    }

    fun apply(onApplied: () -> Unit) {
        val plan = _state.value.plan ?: return
        if (_state.value.applying) return
        _state.update { it.copy(applying = true, error = null) }
        viewModelScope.launch {
            try {
                nutrition.setGoal(plan.kcal, plan.proteinG, plan.carbsG, plan.fatG)
                onApplied()
            } catch (e: ApiException.Unauthorized) {
                auth.onUnauthorized()
            } catch (e: ApiException) {
                _state.update { it.copy(error = Strings.goalsNeedConnection) }
            } finally {
                _state.update { it.copy(applying = false) }
            }
        }
    }

    private companion object {
        fun decimalInput(text: String): String = text.filter { it.isDigit() || it == '.' || it == ',' }.take(6)

        fun parseWeight(text: String, unit: WeightUnit): Double? =
            parseHundredths(text)?.takeIf { it > 0 }?.let { unit.toMilli(it) / 1000.0 }

        fun weightText(kg: Double, unit: WeightUnit): String = formatHundredths(unit.fromMilli((kg * 1000).roundToLong()))
    }
}

/** A height typed in the user's unit (cm, or inches with lbs) and kept in cm, one decimal. */
object HeightInput {
    private const val CM_PER_INCH = 2.54

    fun clean(text: String): String = text.filter { it.isDigit() || it == '.' || it == ',' }.take(6)

    fun parseCm(text: String, unit: WeightUnit): Double? = text.replace(',', '.').toDoubleOrNull()?.let { value ->
        val cm = if (unit == WeightUnit.LBS) value * CM_PER_INCH else value
        (cm * 10).roundToLong() / 10.0
    }

    fun text(cm: Double, unit: WeightUnit): String {
        val value = if (unit == WeightUnit.LBS) cm / CM_PER_INCH else cm
        return formatHundredths((value * 10).roundToLong() * 10)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun GoalPlannerScreen(viewModel: GoalPlannerViewModel, onBack: () -> Unit, onApplied: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val goBack = { if (!viewModel.previous()) onBack() }
    BackHandler(enabled = state.step > 0 || state.plan != null) { goBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(Strings.plannerTitle) },
                navigationIcon = { BackButton(goBack) },
            )
        },
    ) { padding ->
        if (!state.loaded) return@Scaffold
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            val plan = state.plan
            if (plan == null) {
                val steps = state.steps
                LinearProgressIndicator(
                    progress = { (state.step + 1f) / steps.size },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Palette.Rope,
                    drawStopIndicator = {},
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Space.screen),
                )
            }
            AnimatedContent(
                targetState = plan?.let { -1 } ?: state.step,
                transitionSpec = {
                    val forward = targetState > initialState || targetState == -1
                    (slideInHorizontally(tween(Motion.MEDIUM)) { w -> if (forward) w / 4 else -w / 4 } + fadeIn(tween(Motion.MEDIUM)))
                        .togetherWith(fadeOut(tween(Motion.FAST)))
                },
                modifier = Modifier.weight(1f),
                label = "planner-step",
            ) { target ->
                Column(
                    verticalArrangement = Arrangement.spacedBy(Space.sm),
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Space.screen),
                ) {
                    if (target == -1 && plan != null) {
                        PlanResult(plan, state)
                    } else {
                        Text(
                            Strings.stepOf(target + 1, state.steps.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        StepContent(state.steps[target.coerceIn(0, state.steps.lastIndex)], state, viewModel)
                    }
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(Space.xs),
                modifier = Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.sm),
            ) {
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                if (plan != null) {
                    PrimaryButton(Strings.applyGoals, { viewModel.apply(onApplied) }, loading = state.applying)
                    SecondaryButton(Strings.changeAnswers, { viewModel.previous() }, modifier = Modifier.fillMaxWidth())
                } else {
                    PrimaryButton(
                        if (state.isLastStep) Strings.calculate else Strings.next,
                        viewModel::next,
                        enabled = state.canContinue,
                        loading = state.planning,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- steps

@Composable
private fun ColumnScope.StepContent(step: GoalStep, state: PlannerState, vm: GoalPlannerViewModel) {
    val a = state.answers
    when (step) {
        GoalStep.GOAL -> {
            Question(Strings.qGoal)
            val coachOn = state.coach?.enabled == true
            BodyGoal.entries.forEach { goal ->
                ChoiceCard(goalLabel(goal), goalHint(goal), selected = !a.decideForMe && a.goal == goal) {
                    vm.answer { it.copy(goal = goal, decideForMe = false) }
                }
            }
            if (coachOn) {
                ChoiceCard(Strings.decideForMe, Strings.decideForMeHint, selected = a.decideForMe) {
                    vm.answer { it.copy(decideForMe = true, goal = null) }
                }
            }
            // Caption above (required or optional said there), the example as placeholder, the
            // count of characters under it so the limit is never a surprise.
            val descriptionLabel = if (a.decideForMe) Strings.descriptionRequired else Strings.descriptionOptional
            Column(Modifier.padding(top = Space.xs)) {
                FieldCaption(descriptionLabel, Modifier.padding(bottom = Space.xxs))
                OutlinedTextField(
                    value = a.description,
                    onValueChange = { text -> vm.answer { it.copy(description = text.take(GoalQuestionnaireRules.MAX_DESCRIPTION)) } },
                    placeholder = { Text(Strings.descriptionPlaceholder) },
                    supportingText = {
                        Text(
                            Strings.descriptionCount(a.description.length, GoalQuestionnaireRules.MAX_DESCRIPTION),
                            style = MaterialTheme.typography.bodySmall.merge(TabularNumbers),
                            textAlign = TextAlign.End,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    minLines = 3,
                    maxLines = 6,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = descriptionLabel },
                )
            }
            val coach = state.coach
            Note(
                when {
                    coach == null || !coach.enabled -> Strings.coachOff
                    coach.remainingToday <= 0 -> Strings.coachLimit
                    else -> Strings.coachRemaining(coach.remainingToday)
                },
            )
        }
        GoalStep.BODY -> {
            Question(Strings.qBody)
            Column {
                FieldCaption(Strings.sexCaption, Modifier.padding(bottom = Space.xxs))
                ChoiceChips(listOf(Sex.MALE to Strings.sexMale, Sex.FEMALE to Strings.sexFemale), a.sex) { sex -> vm.answer { it.copy(sex = sex) } }
            }
            BirthDateField(state.fields.birth, vm::editBirthDate, invalid = state.fields.birth.length == 8 && a.birthDate == null)
            // Height and weight side by side: short numbers, one line of reading, same width each.
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                NumberField(
                    if (state.unit == WeightUnit.LBS) Strings.heightIn else Strings.heightCm,
                    state.fields.height, vm::editHeight, Modifier.weight(1f),
                )
                NumberField(Strings.weightIn(state.unit.label), state.fields.weight, vm::editWeight, Modifier.weight(1f))
            }
            Note(if (state.weightFromLog) Strings.weightFromLog else Strings.weightWillBeLogged)
            Note(Strings.bodyNote)
        }
        GoalStep.BODY_FAT -> {
            Question(Strings.qBodyFat)
            Note(Strings.bodyFatHint)
            val choices = GoalQuestionnaireRules.bodyFatChoices(a.sex)
            val options = listOf<Pair<Double?, String>>(null to Strings.dontKnow) +
                choices.mapIndexed { i, v -> v to Strings.bodyFatChoice(v.roundToInt(), i == choices.lastIndex) }
            ChoiceChips(options, a.bodyFatPercent.takeIf { it in choices }) { v -> vm.answer { it.copy(bodyFatPercent = v) } }
        }
        GoalStep.ACTIVITY -> {
            Question(Strings.qActivity)
            listOf(
                Triple(Occupation.SEDENTARY, Strings.occSedentary, Strings.occSedentaryHint),
                Triple(Occupation.STANDING, Strings.occStanding, Strings.occStandingHint),
                Triple(Occupation.PHYSICAL, Strings.occPhysical, Strings.occPhysicalHint),
            ).forEach { (occupation, title, hint) ->
                ChoiceCard(title, hint, selected = a.occupation == occupation) { vm.answer { it.copy(occupation = occupation) } }
            }
        }
        GoalStep.TRAINING -> {
            Question(Strings.qTraining)
            // Each question's caption sits right above its chips (the caption of a value, not a section).
            Column {
                FieldCaption(Strings.sessionsPerWeek, Modifier.padding(bottom = Space.xxs))
                ChoiceChips((0..7).map { it to it.toString() }, a.sessionsPerWeek) { n -> vm.answer { it.copy(sessionsPerWeek = n) } }
            }
            Column(Modifier.padding(top = Space.xs)) {
                FieldCaption(Strings.minutesPerSession, Modifier.padding(bottom = Space.xxs))
                ChoiceChips(GoalQuestionnaireRules.MINUTE_CHOICES.map { it to it.toString() }, a.minutesPerSession) { m ->
                    vm.answer { it.copy(minutesPerSession = m) }
                }
            }
            if (state.trainingFromHistory) Note(Strings.trainingFromHistory)
        }
        GoalStep.PACE -> {
            Question(Strings.qPace)
            val losing = a.goal == BodyGoal.LOSE_FAT
            listOf(Pace.SLOW to Strings.paceSlow, Pace.MODERATE to Strings.paceModerate, Pace.FAST to Strings.paceFast)
                .forEach { (pace, title) ->
                    val hint = if (losing) {
                        val kg = GoalQuestionnaireRules.weeklyLossKg(a.weightKg ?: 0.0, pace)
                        Strings.paceLoss(state.unit.format((kg * 1000).roundToLong()))
                    } else when (pace) {
                        Pace.SLOW -> Strings.paceGainSlow
                        Pace.MODERATE -> Strings.paceGainModerate
                        Pace.FAST -> Strings.paceGainFast
                    }
                    ChoiceCard(title, hint, selected = a.pace == pace) { vm.answer { it.copy(pace = pace) } }
                }
            NumberField(Strings.targetWeight(state.unit.label), state.fields.target, vm::editTarget)
        }
        GoalStep.EATING -> {
            Question(Strings.qEating)
            listOf(
                Triple(CarbPreference.BALANCED, Strings.carbBalanced, Strings.carbBalancedHint),
                Triple(CarbPreference.HIGHER_CARB, Strings.carbHigher, Strings.carbHigherHint),
                Triple(CarbPreference.LOWER_CARB, Strings.carbLower, Strings.carbLowerHint),
            ).forEach { (preference, title, hint) ->
                ChoiceCard(title, hint, selected = (a.carbPreference ?: CarbPreference.BALANCED) == preference) {
                    vm.answer { it.copy(carbPreference = preference) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- result

@Composable
private fun PlanResult(plan: GoalPlanDto, state: PlannerState) {
    OdysseyCard(hero = true, modifier = Modifier.fillMaxWidth()) {
        SectionLabel(Strings.yourDailyTarget)
        Text(
            "${grouped(plan.kcal)} kcal",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            goalSummary(plan),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.md))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), modifier = Modifier.fillMaxWidth()) {
            Macro(Strings.goalProtein.substringBefore(" ("), plan.proteinG, 4, plan.kcal, Modifier.weight(1f))
            Macro(Strings.goalCarbs.substringBefore(" ("), plan.carbsG, 4, plan.kcal, Modifier.weight(1f))
            Macro(Strings.goalFat.substringBefore(" ("), plan.fatG, 9, plan.kcal, Modifier.weight(1f))
        }
        weightOutlook(plan, state.unit)?.let {
            Spacer(Modifier.height(Space.sm))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }

    plan.coach?.let { coach ->
        OdysseyCard(modifier = Modifier.fillMaxWidth()) {
            SectionHeader(Strings.coachUnderstood)
            if (coach.summary.isNotBlank()) Text(coach.summary, style = MaterialTheme.typography.bodyMedium)
            coach.warning?.let {
                Spacer(Modifier.height(Space.xs))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = Palette.Ochre)
            }
            if (coach.tips.isNotEmpty()) {
                Spacer(Modifier.height(Space.xs))
                SectionHeader(Strings.coachTips)
                coach.tips.forEach { tip ->
                    Row(Modifier.padding(vertical = Space.xxs)) {
                        Text("•  ", color = MaterialTheme.colorScheme.primary)
                        Text(tip, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
    when (plan.coachStatus) {
        "UNAVAILABLE" -> Note(Strings.coachOff)
        "LIMIT_REACHED" -> Note(Strings.coachLimit)
    }

    OdysseyCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(Strings.howCalculated)
        val lines = buildList {
            add(Strings.restingLine(grouped(plan.restingKcal), plan.formula == "KATCH_MCARDLE"))
            add(Strings.maintenanceLine(grouped(plan.maintenanceKcal), grouped(plan.exerciseKcal)))
            when {
                plan.adjustmentKcal < 0 -> add(Strings.deficitLine(grouped(-plan.adjustmentKcal)))
                plan.adjustmentKcal > 0 -> add(Strings.surplusLine(grouped(plan.adjustmentKcal)))
            }
            add(Strings.proteinLine(formatHundredths((plan.proteinPerKg * 100).roundToLong())))
        }
        lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = Space.xxs)) }
        if (plan.limitedByFloor) {
            Spacer(Modifier.height(Space.xs))
            Text(Strings.floorNote, style = MaterialTheme.typography.bodySmall, color = Palette.Ochre)
        }
        Spacer(Modifier.height(Space.xs))
        Note(Strings.estimateNote)
    }
    Note(Strings.goalsApplyFromToday)
}

@Composable
private fun Macro(label: String, grams: Int, kcalPerGram: Int, kcal: Int, modifier: Modifier) {
    val share = if (kcal > 0) (grams * kcalPerGram * 100.0 / kcal).roundToInt() else 0
    Column(modifier) {
        StatTile(grams.toString(), label, unit = "g")
        Text(
            Strings.macroShare(share),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Start,
        )
    }
}

private fun goalLabel(goal: BodyGoal) = when (goal) {
    BodyGoal.LOSE_FAT -> Strings.goalLoseFat
    BodyGoal.RECOMP -> Strings.goalRecomp
    BodyGoal.MAINTAIN -> Strings.goalMaintain
    BodyGoal.BUILD_MUSCLE -> Strings.goalBuild
}

private fun goalHint(goal: BodyGoal) = when (goal) {
    BodyGoal.LOSE_FAT -> Strings.goalLoseFatHint
    BodyGoal.RECOMP -> Strings.goalRecompHint
    BodyGoal.MAINTAIN -> Strings.goalMaintainHint
    BodyGoal.BUILD_MUSCLE -> Strings.goalBuildHint
}

private fun goalSummary(plan: GoalPlanDto): String {
    val pace = when (plan.pace) {
        Pace.SLOW -> Strings.paceSlow
        Pace.MODERATE -> Strings.paceModerate
        Pace.FAST -> Strings.paceFast
    }
    val changesWeight = plan.goal == BodyGoal.LOSE_FAT || plan.goal == BodyGoal.BUILD_MUSCLE
    return goalLabel(plan.goal) + if (changesWeight) " · ${pace.lowercase()}" else ""
}

private fun weightOutlook(plan: GoalPlanDto, unit: WeightUnit): String? {
    if (plan.weeklyChangeKg == 0.0) return null
    val change = Strings.weeklyChange(unit.format((kotlin.math.abs(plan.weeklyChangeKg) * 1000).roundToLong()), plan.weeklyChangeKg > 0)
    val target = plan.targetWeightKg
    val weeks = plan.weeksToTarget
    return if (target != null && weeks != null) {
        change + " · " + Strings.weeksToTarget(unit.format((target * 1000).roundToLong()), weeks)
    } else change
}

/** 2272 -> "2 272" */
private fun grouped(value: Int): String {
    val digits = kotlin.math.abs(value).toString()
    val withSpaces = digits.reversed().chunked(3).joinToString(" ").reversed()
    return if (value < 0) "−$withSpaces" else withSpaces
}
