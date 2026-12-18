package com.odyssey.fitnessapp.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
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
 * The buttons of every dialog that edits a value, in one row: cancel and save together on the
 * right, and "Șterge" — only when there is something to delete — alone on the far left, in the
 * error colour, so it isn't hit on the way to "Salvează". [saveLabel] names the action when it isn't
 * saving ("Caută"). Goes in AlertDialog's confirmButton.
 */
@Composable
fun EditDialogButtons(
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    saveEnabled: Boolean = true,
    onDelete: (() -> Unit)? = null,
    saveLabel: String = Strings.save,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        if (onDelete != null) {
            TextButton(onClick = onDelete) { Text(Strings.delete, color = MaterialTheme.colorScheme.error) }
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onDismiss) { Text(Strings.cancel) }
        Spacer(Modifier.width(Space.xs))
        TextButton(onClick = onSave, enabled = saveEnabled) { Text(saveLabel) }
    }
}

/**
 * Shows only when there is something to say (offline, failure, rejected changes): a slim strip
 * under the title, Aegean for "offline" (nothing is wrong, the data is on the phone), ochre for a
 * failure or refused changes, with a retry when one makes sense. The one sync banner of the app
 * (Exercises tab, Nutrition): an icon in front — a crossed-out cloud, or a warning sign — so it reads
 * at a glance; the text says the same, so the icon stays silent for a screen reader.
 */
@Composable
fun SyncBanner(status: SyncStatus, onRetry: (() -> Unit)? = null) {
    val failed = status is SyncStatus.Failed
    val (message, icon) = when (status) {
        SyncStatus.Offline -> Strings.offline to AppIcons.CloudOff
        is SyncStatus.Failed -> Strings.syncFailed to AppIcons.Warning
        is SyncStatus.UpToDate -> status.rejected.takeIf { it.isNotEmpty() }?.let { Strings.rejectedChanges(it.size) to AppIcons.Warning }
        SyncStatus.Idle, SyncStatus.Running -> null
    } ?: return
    StatusStrip(message, icon, warning = failed || status is SyncStatus.UpToDate, onRetry = onRetry?.takeIf { failed })
}

/**
 * The full-width strip of every "how fresh is this data" message (sync, a food search done offline
 * or from cache): Aegean when nothing is wrong (offline, the data on the phone), ochre for a
 * problem, an icon in front, and a retry at the end when given. The calm strip keeps the blue to its
 * ground and icon: its words are in the ordinary text colour, since blue text reads as a link.
 */
@Composable
fun StatusStrip(message: String, icon: ImageVector, warning: Boolean = false, onRetry: (() -> Unit)? = null) {
    Surface(
        color = if (warning) Odyssey.warningContainer else MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            modifier = Modifier.padding(start = Space.md, end = Space.xs, top = Space.xxs, bottom = Space.xxs),
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (warning) Odyssey.warning else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = if (warning) Odyssey.warning else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).padding(vertical = Space.xs),
            )
            if (onRetry != null) GhostButton(Strings.retry, onRetry)
        }
    }
}
