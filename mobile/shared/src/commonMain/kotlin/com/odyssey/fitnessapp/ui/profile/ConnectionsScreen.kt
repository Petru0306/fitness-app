package com.odyssey.fitnessapp.ui.profile

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.auth.AuthRepository
import com.odyssey.fitnessapp.data.remote.ApiException
import com.odyssey.fitnessapp.data.remote.ConnectionDto
import com.odyssey.fitnessapp.data.remote.ConnectionsDto
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.ConfirmDialog
import com.odyssey.fitnessapp.ui.components.ErrorState
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.SecondaryButton
import com.odyssey.fitnessapp.ui.components.SectionHeader
import com.odyssey.fitnessapp.ui.components.dayLabel
import com.odyssey.fitnessapp.ui.theme.Space
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

sealed interface ConnectionsState {
    data object Loading : ConnectionsState
    data class Failed(val message: String) : ConnectionsState

    /** [ending]: the connection being ended; [endFailed]: the last attempt to end one didn't reach the server. */
    data class Loaded(val data: ConnectionsDto, val ending: String? = null, val endFailed: Boolean = false) : ConnectionsState
}

/** The AI apps connected to this account. Only on the server, so the screen needs a connection. */
class ConnectionsViewModel(private val api: FitnessApi, private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow<ConnectionsState>(ConnectionsState.Loading)
    val state: StateFlow<ConnectionsState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.value = ConnectionsState.Loading
        viewModelScope.launch {
            _state.value = try {
                ConnectionsState.Loaded(api.connections())
            } catch (e: ApiException.Unauthorized) {
                auth.onUnauthorized()
                ConnectionsState.Failed(Strings.connectionsFailed)
            } catch (e: ApiException.Network) {
                ConnectionsState.Failed(Strings.connectionsOffline)
            } catch (e: ApiException) {
                ConnectionsState.Failed(Strings.connectionsFailed)
            }
        }
    }

    fun disconnect(id: String) {
        val loaded = _state.value as? ConnectionsState.Loaded ?: return
        if (loaded.ending != null) return
        _state.value = loaded.copy(ending = id, endFailed = false)
        viewModelScope.launch {
            _state.value = try {
                api.disconnect(id)
                ConnectionsState.Loaded(loaded.data.copy(connections = loaded.data.connections.filter { it.id != id }))
            } catch (e: ApiException.Unauthorized) {
                auth.onUnauthorized()
                loaded.copy(endFailed = true)
            } catch (e: ApiException) {
                // It must not look ended while the app still has access.
                loaded.copy(endFailed = true)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionsScreen(viewModel: ConnectionsViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf<ConnectionDto?>(null) }

    Scaffold(
        topBar = { TopAppBar(title = { Text(Strings.connectedApps) }, navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = Space.screen, end = Space.screen, top = Space.xs, bottom = Space.section),
        ) {
            when (val s = state) {
                ConnectionsState.Loading -> Loading(padding = 0.dp)
                is ConnectionsState.Failed -> ErrorState(s.message, onRetry = viewModel::load)
                is ConnectionsState.Loaded -> {
                    Text(
                        Strings.connectionsIntro,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (s.data.connections.isNotEmpty()) {
                        Spacer(Modifier.height(Space.section))
                        SectionHeader(Strings.connectedNow)
                        s.data.connections.forEach { connection ->
                            Spacer(Modifier.height(Space.xs))
                            ConnectionCard(connection, ending = s.ending == connection.id, enabled = s.ending == null) { confirm = connection }
                        }
                    }
                    if (s.endFailed) {
                        Spacer(Modifier.height(Space.xs))
                        Text(
                            Strings.disconnectFailed,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    Spacer(Modifier.height(Space.section))
                    SectionHeader(Strings.connectNew)
                    Spacer(Modifier.height(Space.xs))
                    ConnectCard(s.data.mcpUrl)
                }
            }
        }
    }

    confirm?.let { connection ->
        ConfirmDialog(
            title = Strings.disconnectTitle(connection.app),
            text = Strings.disconnectText(connection.app),
            confirmLabel = Strings.disconnect,
            onConfirm = {
                confirm = null
                viewModel.disconnect(connection.id)
            },
            onDismiss = { confirm = null },
        )
    }
}

@Composable
private fun ConnectionCard(connection: ConnectionDto, ending: Boolean, enabled: Boolean, onDisconnect: () -> Unit) {
    OdysseyCard(Modifier.fillMaxWidth()) {
        Text(connection.app, style = MaterialTheme.typography.titleSmall)
        Text(
            Strings.connectionScopes(connection.scopes),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = Space.xxs),
        )
        Text(
            Strings.connectionDates(dayOf(connection.connectedAt), connection.lastUsedAt?.let { dayOf(it) }),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Space.xxs),
        )
        Spacer(Modifier.height(Space.sm))
        SecondaryButton(
            if (ending) Strings.disconnecting else Strings.disconnect,
            onClick = onDisconnect,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Suppress("DEPRECATION") // The replacement (LocalClipboard) has no common way to put text in it yet.
@Composable
private fun ConnectCard(mcpUrl: String?) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    OdysseyCard(Modifier.fillMaxWidth()) {
        if (mcpUrl == null) {
            Text(Strings.connectorOff, style = MaterialTheme.typography.bodyMedium)
            return@OdysseyCard
        }
        Strings.connectSteps.forEachIndexed { index, step ->
            Text(
                "${index + 1}. $step",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = if (index == 0) 0.dp else Space.xs),
            )
        }
        Spacer(Modifier.height(Space.md))
        SelectionContainer { Text(mcpUrl, style = MaterialTheme.typography.titleSmall) }
        Spacer(Modifier.height(Space.sm))
        SecondaryButton(
            if (copied) Strings.addressCopied else Strings.copyAddress,
            onClick = {
                clipboard.setText(AnnotatedString(mcpUrl))
                copied = true
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun dayOf(timestamp: String): String? {
    val zone = TimeZone.currentSystemDefault()
    return Instant.parseOrNull(timestamp)?.toLocalDateTime(zone)?.date?.dayLabel(Clock.System.now().toLocalDateTime(zone).date)?.lowercase()
}
