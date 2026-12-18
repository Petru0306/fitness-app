package com.odyssey.fitnessapp.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import com.odyssey.fitnessapp.ui.theme.Space
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.odyssey.fitnessapp.data.repository.LibraryExercise
import com.odyssey.fitnessapp.data.repository.MuscleGroup
import com.odyssey.fitnessapp.data.repository.MuscleGroupSection
import com.odyssey.fitnessapp.data.sync.SyncStatus
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.EmptyState
import com.odyssey.fitnessapp.ui.components.ExerciseList
import com.odyssey.fitnessapp.ui.components.GhostButton
import com.odyssey.fitnessapp.ui.components.LibraryFilters
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.MuscleGroupChip
import com.odyssey.fitnessapp.ui.components.NewExerciseDialog
import com.odyssey.fitnessapp.ui.components.NoExerciseResults
import com.odyssey.fitnessapp.ui.components.ResultCount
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
    val groupChips by viewModel.muscleGroupChips.collectAsStateWithLifecycle()
    val group by viewModel.muscleGroup.collectAsStateWithLifecycle()
    LibraryContent(
        sections = sections,
        query = query,
        equipmentKeys = equipmentKeys,
        equipment = equipment,
        onEquipmentChange = viewModel::onEquipmentChange,
        groupChips = groupChips,
        group = group,
        onGroupChange = viewModel::onMuscleGroupChange,
        onClearFilters = viewModel::clearFilters,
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
    groupChips: List<MuscleGroupChip>,
    group: String?,
    onGroupChange: (String?) -> Unit,
    onClearFilters: () -> Unit,
    muscleGroups: List<MuscleGroup>,
    syncStatus: SyncStatus,
    onQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onExerciseClick: (LibraryExercise) -> Unit,
    onCreateExercise: (String, String) -> Unit,
) {
    // The name the "new exercise" dialog opens with: the search, or what "Creează „x”" carried.
    var creating by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    // A new search or filter starts at the top of its results, not mid-list where the last one was.
    LaunchedEffect(query, group, equipment) { listState.scrollToItem(0) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(Strings.exercises) },
                // Where the exercise picker has it too: always in reach, never over the rows being read.
                actions = {
                    if (muscleGroups.isNotEmpty()) GhostButton(Strings.newExercise, { creating = query })
                },
            )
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
                    // Nothing synced yet (empty with nothing narrowing it): no search or filters to offer, just why.
                    sections.isEmpty() && query.isBlank() && group == null && equipment == null ->
                        // Scrollable, so pull-to-refresh also works on the empty state.
                        LazyColumn(Modifier.fillMaxSize()) { item { EmptyState(Strings.emptyLibrary) } }
                    else -> {
                        SearchField(query, onQueryChange)
                        LibraryFilters(groupChips, group, onGroupChange, equipmentKeys, equipment, onEquipmentChange)
                        val filtered = group != null || equipment != null
                        if (sections.isEmpty()) {
                            NoExerciseResults(
                                query = query,
                                filtered = filtered,
                                onClearFilters = onClearFilters,
                                onCreate = if (muscleGroups.isNotEmpty()) { name -> creating = name } else null,
                            )
                        } else {
                            if (filtered || query.isNotBlank()) ResultCount(sections, onClearFilters = onClearFilters)
                            ExerciseList(
                                sections,
                                onExerciseClick,
                                contentPadding = PaddingValues(bottom = Space.lg),
                                state = listState,
                                showGroupHeaders = group == null,
                                equipmentFiltered = equipment != null,
                            )
                        }
                    }
                }
            }
        }
    }
    creating?.let { initialName ->
        NewExerciseDialog(
            muscleGroups = muscleGroups,
            initialName = initialName,
            onCreate = { name, group ->
                creating = null
                onCreateExercise(name, group)
            },
            onDismiss = { creating = null },
        )
    }
}
