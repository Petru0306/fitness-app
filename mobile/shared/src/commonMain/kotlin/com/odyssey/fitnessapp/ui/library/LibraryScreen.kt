package com.odyssey.fitnessapp.ui.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.odyssey.fitnessapp.data.repository.MuscleGroupSection
import com.odyssey.fitnessapp.data.sync.SyncStatus
import com.odyssey.fitnessapp.ui.Strings

@Composable
fun LibraryScreen(viewModel: LibraryViewModel) {
    val sections by viewModel.sections.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    LibraryContent(sections, syncStatus, onRefresh = viewModel::refresh, onSignOut = viewModel::signOut)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LibraryContent(
    sections: List<MuscleGroupSection>?,
    syncStatus: SyncStatus,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(Strings.exercises) },
                actions = { TextButton(onClick = onSignOut) { Text(Strings.signOut) } },
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = syncStatus is SyncStatus.Running,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            Column(Modifier.fillMaxSize()) {
                SyncBanner(syncStatus)
                when {
                    sections == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    sections.isEmpty() -> EmptyLibrary()
                    else -> LazyColumn(Modifier.fillMaxSize()) {
                        sections.forEach { section ->
                            stickyHeader(key = "header-${section.muscleGroupId}") {
                                Text(
                                    Strings.muscleGroup(section.muscleGroupName),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.background)
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                            items(section.exercises, key = { it.id }) { exercise ->
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                ) {
                                    Text(exercise.name, style = MaterialTheme.typography.bodyLarge)
                                    if (exercise.custom) {
                                        Text(
                                            Strings.custom,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary,
                                        )
                                    }
                                }
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncBanner(status: SyncStatus) {
    val message = when (status) {
        SyncStatus.Offline -> Strings.offline
        is SyncStatus.Failed -> Strings.syncFailed
        is SyncStatus.UpToDate -> status.rejected.takeIf { it.isNotEmpty() }?.let { Strings.rejectedChanges(it.size) }
        SyncStatus.Idle, SyncStatus.Running -> null
    } ?: return
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
        Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun EmptyLibrary() {
    // Inside a scrollable container so pull-to-refresh also works on the empty state.
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Text(
                Strings.emptyLibrary,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth().padding(32.dp),
            )
        }
    }
}
