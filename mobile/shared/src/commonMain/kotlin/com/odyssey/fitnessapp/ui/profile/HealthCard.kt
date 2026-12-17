package com.odyssey.fitnessapp.ui.profile

import com.odyssey.fitnessapp.ui.theme.Space
import androidx.compose.foundation.layout.PaddingValues
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.PrimaryButton
import com.odyssey.fitnessapp.ui.theme.Odyssey
import com.odyssey.fitnessapp.ui.theme.Palette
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

    ProfileSection(Strings.health) {
        OdysseyCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues()) {
            Column(
                Modifier.padding(Space.md),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                when {
                    availability == HealthAvailability.NEEDS_INSTALL -> {
                        Text(Strings.healthNeedsInstall(health.storeName), style = MaterialTheme.typography.bodyMedium)
                        health.installUrl?.let { url ->
                            Spacer(Modifier.height(Space.xxs))
                            PrimaryButton(Strings.healthInstall(health.storeName), { runCatching { uriHandler.openUri(url) } })
                        }
                    }
                    connected == true -> {
                        StatusLine(Odyssey.success, Strings.healthConnected(health.storeName))
                        Text(Strings.healthManageHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    connected == false -> {
                        Text(Strings.healthIntro(health.storeName), style = MaterialTheme.typography.bodyMedium)
                        if (denied) Text(Strings.healthDenied, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(Space.xxs))
                        PrimaryButton(Strings.healthConnect(health.storeName), request, icon = AppIcons.Favorite)
                    }
                }
            }
            HorizontalDivider(color = Odyssey.hairline)
            // A navigation row across the full card: icon, label, chevron — like a settings list.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable(onClick = onOpenPrivacy)
                    .padding(horizontal = Space.md, vertical = Space.sm),
            ) {
                Icon(AppIcons.Info, contentDescription = null, tint = Palette.Aegean)
                Spacer(Modifier.width(Space.sm))
                Text(Strings.healthPrivacy, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Icon(AppIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
