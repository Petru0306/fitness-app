package com.odyssey.fitnessapp.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.ExerciseList
import com.odyssey.fitnessapp.ui.components.LibraryFilters
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.NewExerciseDialog
import com.odyssey.fitnessapp.ui.components.NoExerciseResults
import com.odyssey.fitnessapp.ui.components.ResultCount
import com.odyssey.fitnessapp.ui.components.SearchField
import com.odyssey.fitnessapp.ui.theme.Space

/**
 * Picks one exercise (or creates a custom one) and hands its id back through [onPicked]. Opened by
 * "Adaugă exercițiu" in the routine editor and in the workout in progress. Same search, filters and
 * list as the Exercises tab; here a tap on a row picks it and the ⓘ checks it first. When nothing
 * matches the search, the exercise can be created under the searched name right there.
 */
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
    val groupChips by viewModel.muscleGroupChips.collectAsStateWithLifecycle()
    val group by viewModel.muscleGroup.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val muscleGroups by viewModel.muscleGroups.collectAsStateWithLifecycle()
    // The name the "new exercise" dialog opens with: the search, or what "Creează „x”" carried.
    var creating by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    // A new search or filter starts at the top of its results, not mid-list where the last one was.
    LaunchedEffect(query, group, equipment) { listState.scrollToItem(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(Strings.chooseExercise) },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (muscleGroups.isNotEmpty()) TextButton(onClick = { creating = query }) { Text(Strings.newExercise) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            SearchField(query, viewModel::onQueryChange)
            LibraryFilters(groupChips, group, viewModel::onMuscleGroupChange, equipmentKeys, equipment, viewModel::onEquipmentChange)
            val filtered = group != null || equipment != null
            val s = sections
            when {
                s == null -> Loading()
                s.isEmpty() -> NoExerciseResults(
                    query = query,
                    filtered = filtered,
                    onClearFilters = viewModel::clearFilters,
                    onCreate = if (muscleGroups.isNotEmpty()) { name -> creating = name } else null,
                )
                else -> {
                    if (filtered || query.isNotBlank()) ResultCount(s, onClearFilters = viewModel::clearFilters)
                    // A tap picks; the info button opens the exercise's page to check it first.
                    ExerciseList(
                        s,
                        onExerciseClick = { onPicked(it.id) },
                        onInfoClick = { onInfo(it.id) },
                        contentPadding = PaddingValues(bottom = Space.lg),
                        state = listState,
                        clickLabel = Strings.pickExerciseAction,
                        showGroupHeaders = group == null,
                        equipmentFiltered = equipment != null,
                    )
                }
            }
        }
    }
    creating?.let { initialName ->
        NewExerciseDialog(
            muscleGroups = muscleGroups,
            initialName = initialName,
            onCreate = { name, muscleGroup ->
                creating = null
                viewModel.createExercise(name, muscleGroup, onCreated = onPicked)
            },
            onDismiss = { creating = null },
        )
    }
}
