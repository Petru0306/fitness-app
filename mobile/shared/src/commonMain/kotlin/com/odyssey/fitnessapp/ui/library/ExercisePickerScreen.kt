package com.odyssey.fitnessapp.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.EquipmentFilter
import com.odyssey.fitnessapp.ui.components.ExerciseList
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.NewExerciseDialog
import com.odyssey.fitnessapp.ui.components.SearchField

/** Picks one exercise (or creates a custom one) and hands its id back through [onPicked]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisePickerScreen(
    viewModel: LibraryViewModel,
    onPicked: (String) -> Unit,
    onInfo: (String) -> Unit,
    onBack: () -> Unit,
) {
    val sections by viewModel.sections.collectAsStateWithLifecycle()
    val equipmentKeys by viewModel.equipmentKeys.collectAsStateWithLifecycle()
    val equipment by viewModel.equipment.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val muscleGroups by viewModel.muscleGroups.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(Strings.chooseExercise) },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (muscleGroups.isNotEmpty()) TextButton(onClick = { creating = true }) { Text(Strings.newExercise) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            SearchField(query, viewModel::onQueryChange)
            EquipmentFilter(equipmentKeys, equipment, viewModel::onEquipmentChange)
            when (val s = sections) {
                null -> Loading()
                // A tap picks; the info button opens the exercise's page to check it first.
                else -> ExerciseList(s, onExerciseClick = { onPicked(it.id) }, onInfoClick = { onInfo(it.id) })
            }
        }
    }
    if (creating) {
        NewExerciseDialog(
            muscleGroups = muscleGroups,
            initialName = query,
            onCreate = { name, group ->
                creating = false
                viewModel.createExercise(name, group, onCreated = onPicked)
            },
            onDismiss = { creating = false },
        )
    }
}
