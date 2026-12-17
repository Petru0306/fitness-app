package com.odyssey.fitnessapp.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.odyssey.fitnessapp.data.sync.SyncStatus
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.theme.Odyssey
import com.odyssey.fitnessapp.ui.theme.Space

@Composable
fun BackButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(AppIcons.ArrowBack, contentDescription = Strings.back) }
}

/**
 * Every yes/no confirmation in the app, laid out one way: a single row at the end of the dialog,
 * the way back on the left, the action on the right (in the error colour when it destroys
 * something). Both buttons live in one row of our own — AlertDialog's own slots stack them,
 * action on top, as soon as the labels get long — and wrap only if they truly don't fit, the
 * action then going under, still on the right.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true,
    dismissLabel: String = Strings.cancel,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs, Alignment.End), modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onDismiss) { Text(dismissLabel) }
                TextButton(onClick = onConfirm) {
                    Text(confirmLabel, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                }
            }
        },
    )
}

/**
 * Shows only when there is something to say (offline, failure, rejected changes): a slim strip
 * under the title, Aegean for "offline" (nothing is wrong, the data is on the phone), ochre for a
 * failure, with a retry when one makes sense.
 */
@Composable
fun SyncBanner(status: SyncStatus, onRetry: (() -> Unit)? = null) {
    val failed = status is SyncStatus.Failed
    val message = when (status) {
        SyncStatus.Offline -> Strings.offline
        is SyncStatus.Failed -> Strings.syncFailed
        is SyncStatus.UpToDate -> status.rejected.takeIf { it.isNotEmpty() }?.let { Strings.rejectedChanges(it.size) }
        SyncStatus.Idle, SyncStatus.Running -> null
    } ?: return
    Surface(
        color = if (failed) Odyssey.warningContainer else MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = Space.md, end = Space.xs, top = Space.xxs, bottom = Space.xxs),
        ) {
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = if (failed) Odyssey.warning else MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f).padding(vertical = Space.xs),
            )
            if (failed && onRetry != null) GhostButton(Strings.retry, onRetry)
        }
    }
}
