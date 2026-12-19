package com.odyssey.fitnessapp.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.MeanderBand
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.OdysseySegmented
import com.odyssey.fitnessapp.ui.components.SecondaryButton
import com.odyssey.fitnessapp.ui.components.SectionHeader
import com.odyssey.fitnessapp.ui.theme.Odyssey
import com.odyssey.fitnessapp.ui.theme.Palette
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.auth.AuthRepository
import com.odyssey.fitnessapp.data.health.HealthRepository
import com.odyssey.fitnessapp.data.remote.ApiException
import com.odyssey.fitnessapp.data.repository.Profile
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.repository.TrainingProfileRepository
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.domain.TrainingProfile
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.data.sync.SyncEngine
import com.odyssey.fitnessapp.data.sync.SyncStatus
import com.odyssey.fitnessapp.domain.WeightUnit
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.theme.Space
import com.odyssey.fitnessapp.ui.components.ConfirmDialog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProfileViewModel(
    private val profileRepository: ProfileRepository,
    private val auth: AuthRepository,
    private val sync: SyncCoordinator,
    syncEngine: SyncEngine,
    trainingProfiles: TrainingProfileRepository,
    private val workouts: WorkoutRepository,
) : ViewModel() {
    val profile: StateFlow<Profile?> = profileRepository.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val training: StateFlow<TrainingProfile?> = trainingProfiles.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val suggestions: StateFlow<Boolean> = workouts.observeSuggestionsEnabled()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setSuggestions(enabled: Boolean) {
        viewModelScope.launch { workouts.setSuggestionsEnabled(enabled) }
    }

    val pending: StateFlow<Long> = syncEngine.observePendingChanges()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val syncStatus: StateFlow<SyncStatus> = sync.status

    private val _unitError = MutableStateFlow<String?>(null)
    val unitError: StateFlow<String?> = _unitError.asStateFlow()

    private val _changingUnit = MutableStateFlow(false)
    val changingUnit: StateFlow<Boolean> = _changingUnit.asStateFlow()

    fun setUnit(unit: WeightUnit) {
        if (_changingUnit.value) return
        _changingUnit.value = true
        _unitError.value = null
        viewModelScope.launch {
            try {
                profileRepository.setWeightUnit(unit)
            } catch (e: ApiException.Unauthorized) {
                auth.onUnauthorized()
            } catch (e: ApiException) {
                _unitError.value = Strings.weightUnitNeedsConnection
            } finally {
                _changingUnit.value = false
            }
        }
    }

    fun syncNow() = sync.requestSync()

    /** Keeps this device's data: signing back in with the same account carries on where it left off. */
    fun signOut() {
        viewModelScope.launch { auth.signOut(discardLocalData = false) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    health: HealthRepository,
    onOpenTrainingProfile: () -> Unit,
    onOpenHealthPrivacy: () -> Unit,
    onOpenConnections: () -> Unit,
) {
    val training by viewModel.training.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val unitError by viewModel.unitError.collectAsStateWithLifecycle()
    val changingUnit by viewModel.changingUnit.collectAsStateWithLifecycle()
    var confirmSignOut by remember { mutableStateOf(false) }

    Scaffold(topBar = { TopAppBar(title = { Text(Strings.profile) }) }) { padding ->
        // A settings page: who you are on top, then small labelled groups, the one destructive row last.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = Space.screen, end = Space.screen, top = Space.xs, bottom = Space.section),
        ) {
            IdentityHeader(profile?.email.orEmpty())

            ProfileSection(Strings.trainingSection) {
                OdysseyCard(Modifier.fillMaxWidth(), onClick = onOpenTrainingProfile) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Strings.trainingProfile, style = MaterialTheme.typography.titleSmall)
                            Text(
                                Strings.trainingProfileSummary(training),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(AppIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            ProfileSection(Strings.preferences) {
                OdysseyCard(Modifier.fillMaxWidth()) {
                    Text(Strings.weightUnit, style = MaterialTheme.typography.titleSmall)
                    Text(
                        Strings.weightUnitHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(Space.sm))
                    val current = profile?.weightUnit
                    OdysseySegmented(
                        options = WeightUnit.entries.map { it.label },
                        selectedIndex = current?.ordinal ?: -1,
                        onSelect = { index -> WeightUnit.entries[index].let { if (it != current) viewModel.setUnit(it) } },
                        enabled = !changingUnit,
                    )
                    unitError?.let {
                        Spacer(Modifier.height(Space.xs))
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(Space.sm))
                OdysseyCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.sm),
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(suggestions, role = Role.Switch, onValueChange = viewModel::setSuggestions)
                            .padding(Space.md),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(Strings.suggestions, style = MaterialTheme.typography.titleSmall)
                            Text(
                                Strings.suggestionsHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(suggestions, onCheckedChange = null)
                    }
                }
            }

            ProfileSection(Strings.syncSection) {
                OdysseyCard(Modifier.fillMaxWidth()) {
                    val (dot, label) = when (syncStatus) {
                        SyncStatus.Running -> Palette.Aegean to Strings.syncing
                        SyncStatus.Offline -> Odyssey.warning to Strings.offline
                        is SyncStatus.Failed -> Palette.Blood to Strings.syncFailed
                        else -> if (pending > 0) Odyssey.warning to Strings.pendingChanges(pending) else Odyssey.success to Strings.upToDate
                    }
                    StatusLine(dot, label)
                    (syncStatus as? SyncStatus.UpToDate)?.rejected?.takeIf { it.isNotEmpty() }?.let {
                        Spacer(Modifier.height(Space.xxs))
                        Text(Strings.rejectedChanges(it.size), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(Space.sm))
                    // Outlined in Stone with marble text: clearly a live action (the old grey-on-grey read as disabled).
                    SecondaryButton(
                        text = if (syncStatus == SyncStatus.Running) Strings.syncing else Strings.sync,
                        onClick = viewModel::syncNow,
                        enabled = syncStatus != SyncStatus.Running,
                        icon = AppIcons.Sync,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Its own section header: the whole group disappears on phones without a health store.
            HealthCard(health, onOpenHealthPrivacy)

            ProfileSection(Strings.aiSection) {
                OdysseyCard(Modifier.fillMaxWidth(), onClick = onOpenConnections) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Strings.connectedApps, style = MaterialTheme.typography.titleSmall)
                            Text(
                                Strings.connectedAppsHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(AppIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            ProfileSection(Strings.account) {
                // A deliberate, separate row in the danger colour, last on the page.
                OdysseyCard(
                    Modifier.fillMaxWidth(),
                    onClick = { if (pending > 0) confirmSignOut = true else viewModel.signOut() },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(Space.sm))
                        Column(Modifier.weight(1f)) {
                            Text(Strings.signOut, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
                            Text(
                                Strings.signOutHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
    if (confirmSignOut) {
        ConfirmDialog(
            title = Strings.signOutPendingTitle,
            text = Strings.signOutPendingText,
            confirmLabel = Strings.signOutAnyway,
            onConfirm = {
                confirmSignOut = false
                viewModel.signOut()
            },
            onDismiss = { confirmSignOut = false },
        )
    }
}

/** Who is signed in: the initial in a bronze medallion, the email, the page's one meander. */
@Composable
private fun IdentityHeader(email: String) {
    OdysseyCard(Modifier.fillMaxWidth(), hero = true, contentPadding = PaddingValues()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(Space.md),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Palette.BronzeShadow)
                    .border(1.dp, Palette.BronzeDeep, CircleShape),
            ) {
                Text(
                    email.firstOrNull()?.uppercase() ?: "",
                    style = MaterialTheme.typography.titleLarge,
                    color = Palette.BronzeLight,
                )
            }
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Text(
                    email,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    Strings.profileSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        MeanderBand(modifier = Modifier.padding(start = Space.md, end = Space.md, bottom = Space.sm))
    }
}

/** A labelled group of the settings page: section spacing above, the label close to its cards. */
@Composable
internal fun ProfileSection(title: String, content: @Composable () -> Unit) {
    Spacer(Modifier.height(Space.section))
    SectionHeader(title)
    Spacer(Modifier.height(Space.xs))
    content()
}

/** A state in a line, with a small coloured dot in front so it doesn't rely on the words alone. */
@Composable
internal fun StatusLine(dot: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(Space.xs))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
