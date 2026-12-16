package com.odyssey.fitnessapp.ui.profile

import com.odyssey.fitnessapp.ui.theme.Space
import androidx.compose.foundation.layout.PaddingValues
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.odyssey.fitnessapp.data.health.HealthAvailability
import com.odyssey.fitnessapp.data.health.HealthRepository
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.platform.rememberHealthAccessRequest
import kotlinx.coroutines.launch

/** Connection to the phone's health store; re-checked whenever the screen comes back (access can be revoked outside the app). */
@Composable
fun HealthCard(health: HealthRepository, onOpenPrivacy: () -> Unit) {
    var availability by remember { mutableStateOf(health.availability()) }
    var connected by remember { mutableStateOf<Boolean?>(null) }
    var denied by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    fun recheck() {
        availability = health.availability()
        scope.launch {
            val now = health.isConnected()
            if (connected != null && connected != now) health.onAccessChanged()
            connected = now
        }
    }
    LifecycleResumeEffect(Unit) {
        recheck()
        onPauseOrDispose { }
    }
    val request = rememberHealthAccessRequest { granted ->
        denied = !granted
        recheck()
        health.onAccessChanged()
    }
    if (availability == HealthAvailability.NOT_SUPPORTED) return

    OdysseyCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues()) {
        // The card ends on a text button whose 48dp touch target already leaves room under its label,
        // so the bottom padding is smaller: the space under the link matches the space above the title.
        Column(
            Modifier.padding(start = Space.md, end = Space.md, top = Space.md, bottom = Space.xxs),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            Text(Strings.health, style = MaterialTheme.typography.titleSmall)
            when {
                availability == HealthAvailability.NEEDS_INSTALL -> {
                    Text(Strings.healthNeedsInstall(health.storeName), style = MaterialTheme.typography.bodyMedium)
                    health.installUrl?.let { url ->
                        Button(onClick = { runCatching { uriHandler.openUri(url) } }) { Text(Strings.healthInstall(health.storeName)) }
                    }
                }
                connected == true -> {
                    Text(Strings.healthConnected(health.storeName), style = MaterialTheme.typography.bodyMedium)
                    Text(Strings.healthManageHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                connected == false -> {
                    Text(Strings.healthIntro(health.storeName), style = MaterialTheme.typography.bodyMedium)
                    if (denied) Text(Strings.healthDenied, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    Button(onClick = request) { Text(Strings.healthConnect(health.storeName)) }
                }
            }
            TextButton(onClick = onOpenPrivacy, contentPadding = PaddingValues(0.dp)) {
                Text(Strings.healthPrivacy)
            }
        }
    }
}
