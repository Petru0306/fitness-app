package com.odyssey.fitnessapp.ui.profile

import androidx.compose.foundation.layout.PaddingValues
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.auth.AuthRepository
import com.odyssey.fitnessapp.data.health.HealthRepository
import com.odyssey.fitnessapp.data.remote.ApiException
import com.odyssey.fitnessapp.data.repository.Profile
import com.odyssey.fitnessapp.data.repository.ProfileRepository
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
) : ViewModel() {
    val profile: StateFlow<Profile?> = profileRepository.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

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
fun ProfileScreen(viewModel: ProfileViewModel, health: HealthRepository, onOpenHealthPrivacy: () -> Unit) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val unitError by viewModel.unitError.collectAsStateWithLifecycle()
    val changingUnit by viewModel.changingUnit.collectAsStateWithLifecycle()
    var confirmSignOut by remember { mutableStateOf(false) }

    Scaffold(topBar = { TopAppBar(title = { Text(Strings.profile) }) }) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(Space.sm),
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Space.md),
        ) {
            Text(profile?.email ?: "", style = MaterialTheme.typography.titleMedium)

            OdysseyCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues()) {
                Column(Modifier.padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text(Strings.weightUnit, style = MaterialTheme.typography.titleSmall)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        WeightUnit.entries.forEachIndexed { index, unit ->
                            SegmentedButton(
                                selected = profile?.weightUnit == unit,
                                onClick = { if (profile?.weightUnit != unit) viewModel.setUnit(unit) },
                                enabled = !changingUnit,
                                shape = SegmentedButtonDefaults.itemShape(index, WeightUnit.entries.size),
                            ) { Text(unit.label) }
                        }
                    }
                    unitError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            }

            OdysseyCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues()) {
                Column(Modifier.padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text(
                        when (syncStatus) {
                            SyncStatus.Running -> Strings.syncing
                            SyncStatus.Offline -> Strings.offline
                            is SyncStatus.Failed -> Strings.syncFailed
                            else -> if (pending > 0) Strings.pendingChanges(pending) else Strings.upToDate
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    (syncStatus as? SyncStatus.UpToDate)?.rejected?.takeIf { it.isNotEmpty() }?.let {
                        Text(Strings.rejectedChanges(it.size), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedButton(onClick = viewModel::syncNow, enabled = syncStatus != SyncStatus.Running) { Text(Strings.sync) }
                }
            }

            HealthCard(health, onOpenHealthPrivacy)

            // No side padding, so the text lines up with the cards' left edge like everything above it.
            TextButton(
                onClick = { if (pending > 0) confirmSignOut = true else viewModel.signOut() },
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                Text(Strings.signOut, color = MaterialTheme.colorScheme.error)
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
