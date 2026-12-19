package com.odyssey.fitnessapp.ui.split

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.Split
import com.odyssey.fitnessapp.data.repository.SplitRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.domain.PlannedSplit
import com.odyssey.fitnessapp.domain.RoutineRules
import com.odyssey.fitnessapp.domain.SplitCatalog
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.EditDialogButtons
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.Note
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.SectionHeader
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Space
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SplitsState(val own: List<Split>, val recommended: PlannedSplit?)

class SplitsViewModel(private val splits: SplitRepository, private val sync: SyncCoordinator) : ViewModel() {
    val state: StateFlow<SplitsState?> = combine(splits.observeSplits(), splits.observeRecommended(), ::SplitsState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun create(name: String, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val id = splits.create(name)
            sync.requestSync()
            onCreated(id)
        }
    }
}

/** The user's splits, then the ready-made ones (the recommended one first, unless they plan on their own). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SplitsScreen(viewModel: SplitsViewModel, onOpenSplit: (String) -> Unit, onOpenTemplate: (String) -> Unit, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var naming by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = { TopAppBar(title = { Text(Strings.splits) }, navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        val s = state
        if (s == null) {
            Loading(Modifier.padding(padding))
            return@Scaffold
        }
        // Already following it: nothing to recommend.
        val recommended = s.recommended?.template?.takeIf { t -> s.own.none { it.active && it.templateKey == t.key } }
        LazyColumn(
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, bottom = Space.section),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            item(key = "intro") { Note(Strings.splitsIntro) }
            if (recommended != null) {
                item(key = "recommended-header") { SectionHeader(Strings.recommendedForYou, Modifier.padding(top = Space.sm)) }
                item(key = "recommended") {
                    SplitRow(Strings.splitName(recommended.key), Strings.splitDays(recommended.days.size),
                        Strings.splitNote(recommended.key), hero = true) { onOpenTemplate(recommended.key) }
                }
            }
            item(key = "own-header") {
                SectionHeader(Strings.mySplits, Modifier.padding(top = Space.sm), Strings.newSplit) { naming = true }
            }
            if (s.own.isEmpty()) item(key = "own-empty") { Note(Strings.noOwnSplits) }
            items(s.own, key = { it.id }) { split ->
                SplitRow(split.name, Strings.splitDays(split.days.size), split.days.joinToString(" · ") { it.name },
                    active = split.active, modifier = Modifier.animateItem()) { onOpenSplit(split.id) }
            }
            item(key = "library-header") { SectionHeader(Strings.readySplits, Modifier.padding(top = Space.sm)) }
            items(SplitCatalog.all.filter { it.key != recommended?.key }, key = { it.key }) { template ->
                SplitRow(Strings.splitName(template.key), Strings.splitDays(template.days.size), Strings.splitNote(template.key)) {
                    onOpenTemplate(template.key)
                }
            }
        }
    }
    if (naming) {
        SplitNameDialog(Strings.newSplit, "", onDismiss = { naming = false }) { name ->
            naming = false
            viewModel.create(name, onOpenSplit)
        }
    }
}

@Composable
private fun SplitRow(
    name: String,
    days: String,
    note: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    hero: Boolean = false,
    onClick: () -> Unit,
) {
    OdysseyCard(modifier.fillMaxWidth(), onClick = onClick, hero = hero) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (active) {
                    Text(Strings.activeSplit.uppercase(), style = MaterialTheme.typography.labelSmall, color = Palette.BronzeLight)
                }
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(days, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (note.isNotEmpty()) {
                    Text(
                        note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Space.xxs),
                    )
                }
            }
            Icon(AppIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A name for a new split, or another one for an existing split. */
@Composable
internal fun SplitNameDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(RoutineRules.MAX_NAME_LENGTH) },
                label = { Text(Strings.splitNameLabel) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { EditDialogButtons(onSave = { onSave(name.trim()) }, onDismiss = onDismiss, saveEnabled = name.isNotBlank()) },
    )
}
