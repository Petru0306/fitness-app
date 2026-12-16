package com.odyssey.fitnessapp.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.odyssey.fitnessapp.data.repository.LibraryExercise
import com.odyssey.fitnessapp.data.repository.MuscleGroup
import com.odyssey.fitnessapp.data.repository.MuscleGroupSection
import com.odyssey.fitnessapp.data.sync.SyncStatus
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.EmptyState
import com.odyssey.fitnessapp.ui.components.EquipmentFilter
import com.odyssey.fitnessapp.ui.components.ExerciseList
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.NewExerciseDialog
import com.odyssey.fitnessapp.ui.components.SearchField
import com.odyssey.fitnessapp.ui.components.SyncBanner

@Composable
fun LibraryScreen(viewModel: LibraryViewModel, onExerciseClick: (String) -> Unit) {
    val sections by viewModel.sections.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val muscleGroups by viewModel.muscleGroups.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val equipmentKeys by viewModel.equipmentKeys.collectAsStateWithLifecycle()
    val equipment by viewModel.equipment.collectAsStateWithLifecycle()
    LibraryContent(
        sections = sections,
        query = query,
        equipmentKeys = equipmentKeys,
        equipment = equipment,
        onEquipmentChange = viewModel::onEquipmentChange,
        muscleGroups = muscleGroups,
        syncStatus = syncStatus,
        onQueryChange = viewModel::onQueryChange,
        onRefresh = viewModel::refresh,
        onExerciseClick = { onExerciseClick(it.id) },
        onCreateExercise = { name, group -> viewModel.createExercise(name, group) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryContent(
    sections: List<MuscleGroupSection>?,
    query: String,
    equipmentKeys: List<String>,
    equipment: String?,
    onEquipmentChange: (String?) -> Unit,
    muscleGroups: List<MuscleGroup>,
    syncStatus: SyncStatus,
    onQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onExerciseClick: (LibraryExercise) -> Unit,
    onCreateExercise: (String, String) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    Scaffold(
        topBar = { TopAppBar(title = { Text(Strings.exercises) }) },
        floatingActionButton = {
            if (muscleGroups.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { creating = true },
                    icon = { Icon(AppIcons.Add, contentDescription = null) },
                    text = { Text(Strings.newExercise) },
                )
            }
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = syncStatus is SyncStatus.Running,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            Column(Modifier.fillMaxSize().imePadding()) {
                SyncBanner(syncStatus, onRetry = onRefresh)
                when {
                    sections == null -> Loading()
                    sections.isEmpty() && query.isBlank() && equipment == null ->
                        // Scrollable, so pull-to-refresh also works on the empty state.
                        LazyColumn(Modifier.fillMaxSize()) { item { EmptyState(Strings.emptyLibrary) } }
                    else -> {
                        SearchField(query, onQueryChange)
                        EquipmentFilter(equipmentKeys, equipment, onEquipmentChange)
                        // Room at the end so the "Exercițiu nou" button doesn't cover the last exercise.
                        ExerciseList(sections, onExerciseClick, contentPadding = PaddingValues(bottom = 96.dp))
                    }
                }
            }
        }
    }
    if (creating) {
        NewExerciseDialog(
            muscleGroups = muscleGroups,
            initialName = query,
            onCreate = { name, group ->
                creating = false
                onCreateExercise(name, group)
            },
            onDismiss = { creating = false },
        )
    }
}
