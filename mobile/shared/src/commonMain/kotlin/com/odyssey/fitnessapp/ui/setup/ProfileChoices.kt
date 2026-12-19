package com.odyssey.fitnessapp.ui.setup

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.odyssey.fitnessapp.domain.Experience
import com.odyssey.fitnessapp.domain.GymType
import com.odyssey.fitnessapp.domain.TrainingFocus
import com.odyssey.fitnessapp.domain.TrainingProfile
import com.odyssey.fitnessapp.domain.TrainingProfileRules
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.ChoiceCard
import com.odyssey.fitnessapp.ui.components.ChoiceChips
import com.odyssey.fitnessapp.ui.components.FieldCaption
import com.odyssey.fitnessapp.ui.components.MultiChoiceChips
import com.odyssey.fitnessapp.ui.components.Note
import com.odyssey.fitnessapp.ui.theme.Space

// The answers about training, shared by the setup (one question per page) and the profile form.

typealias EditProfile = ((TrainingProfile) -> TrainingProfile) -> Unit

@Composable
internal fun FocusChoices(profile: TrainingProfile, edit: EditProfile) = TrainingFocus.entries.forEach { focus ->
    ChoiceCard(Strings.focus(focus), Strings.focusHint(focus), selected = profile.focus == focus) { edit { it.copy(focus = focus) } }
}

@Composable
internal fun ExperienceChoices(profile: TrainingProfile, edit: EditProfile) = Experience.entries.forEach { level ->
    ChoiceCard(Strings.experience(level), Strings.experienceHint(level), selected = profile.experience == level) {
        edit { it.copy(experience = level) }
    }
}

@Composable
internal fun ScheduleChoices(profile: TrainingProfile, edit: EditProfile) {
    Column {
        FieldCaption(Strings.sessionsPerWeek, Modifier.padding(bottom = Space.xxs))
        ChoiceChips(TrainingProfileRules.DAYS.map { it to it.toString() }, profile.daysPerWeek) { n -> edit { it.copy(daysPerWeek = n) } }
    }
    Column(Modifier.padding(top = Space.xs)) {
        FieldCaption(Strings.minutesPerSession, Modifier.padding(bottom = Space.xxs))
        ChoiceChips(TrainingProfileRules.MINUTE_CHOICES.map { it to it.toString() }, profile.sessionMinutes) { m ->
            edit { it.copy(sessionMinutes = m) }
        }
    }
}

@Composable
internal fun EquipmentChoices(profile: TrainingProfile, edit: EditProfile) {
    Column {
        FieldCaption(Strings.gymTypeCaption, Modifier.padding(bottom = Space.xxs))
        ChoiceChips(GymType.entries.map { it to Strings.gymType(it) }, profile.gymType) { gym ->
            edit { TrainingProfileRules.withGym(it, gym) }
        }
    }
    if (profile.gymType != null) {
        Column(Modifier.padding(top = Space.xs)) {
            FieldCaption(Strings.equipmentCaption, Modifier.padding(bottom = Space.xxs))
            MultiChoiceChips(
                Strings.equipmentOrder.filter { it != "other" }.map { it to Strings.equipment(it) } +
                    (TrainingProfileRules.PULL_UP_BAR to Strings.pullUpBar),
                profile.equipment,
            ) { key -> edit { TrainingProfileRules.toggleEquipment(it, key) } }
        }
        Note(Strings.equipmentNote)
    }
}

@Composable
internal fun GuidanceChoices(profile: TrainingProfile, edit: EditProfile) {
    ChoiceCard(Strings.guidedYes, Strings.guidedYesHint, selected = profile.guided == true) { edit { it.copy(guided = true) } }
    ChoiceCard(Strings.guidedNo, Strings.guidedNoHint, selected = profile.guided == false) { edit { it.copy(guided = false) } }
}
