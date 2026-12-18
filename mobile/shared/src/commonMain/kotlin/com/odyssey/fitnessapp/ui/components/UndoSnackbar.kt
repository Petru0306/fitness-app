package com.odyssey.fitnessapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.theme.LocalReducedMotion
import com.odyssey.fitnessapp.ui.theme.Motion
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Radius
import com.odyssey.fitnessapp.ui.theme.Space
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.TimeSource

/** Something just deleted that can still be brought back with [restore]. */
class UndoOffer internal constructor(val message: String, internal val restore: suspend () -> Unit) {
    private val madeAt = TimeSource.Monotonic.markNow()
    internal val ageMillis: Long get() = madeAt.elapsedNow().inWholeMilliseconds
}

/**
 * The undo of a screen's one-tap deletions, held by its ViewModel (so it survives a rotation) and
 * shown by [UndoSnackbar]. The deletion has already happened when it is offered: letting the offer
 * go, leaving the screen or closing the app needs no further work. One offer at a time — a second
 * deletion replaces the first, which is then final.
 */
class UndoState(private val scope: CoroutineScope) {
    private val _offer = MutableStateFlow<UndoOffer?>(null)
    val offer: StateFlow<UndoOffer?> = _offer.asStateFlow()

    fun offer(message: String, restore: suspend () -> Unit) {
        _offer.value = UndoOffer(message, restore)
    }

    /** Restores once: a second tap, or one on an offer already gone, does nothing. */
    fun undo(offer: UndoOffer) {
        if (_offer.compareAndSet(offer, null)) scope.launch { offer.restore() }
    }

    /** The time is up; a newer offer stays. */
    fun expire(offer: UndoOffer) {
        _offer.compareAndSet(offer, null)
    }
}

private const val UNDO_MILLIS = 5_000L

/**
 * "Ai șters … · Anulează", for about 5 seconds (longer when the system's accessibility settings ask
 * for it). Goes in a Scaffold's snackbarHost slot, which keeps it above the bottom bar; with the
 * keyboard open it sits above the keyboard. Doesn't take the focus; a screen reader reads it politely.
 */
@Composable
fun UndoSnackbar(state: UndoState) {
    val offer by state.offer.collectAsStateWithLifecycle()
    val timeout = LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(
        originalTimeoutMillis = UNDO_MILLIS,
        containsIcons = false,
        containsText = true,
        containsControls = true,
    ) ?: UNDO_MILLIS
    // Coming back to the screen later must not flash an offer whose time has passed.
    val shown = remember(offer) { offer?.takeIf { it.ageMillis < timeout } }
    LaunchedEffect(offer, timeout) {
        offer?.let {
            delay(timeout - it.ageMillis)
            state.expire(it)
        }
    }

    // Kept while the bar fades out, so it doesn't empty before it is gone.
    var latest by remember { mutableStateOf<UndoOffer?>(null) }
    if (shown != null && latest !== shown) latest = shown

    val fade = fadeIn(tween(Motion.MEDIUM))
    AnimatedVisibility(
        visible = shown != null,
        enter = if (LocalReducedMotion.current) fade
        else fade + slideInVertically(tween(Motion.MEDIUM, easing = Motion.Settle)) { it / 2 },
        exit = fadeOut(tween(Motion.FAST)),
    ) {
        val current = latest
        if (current != null) {
            UndoBar(
                message = current.message,
                onUndo = { state.undo(current) },
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets.navigationBars))
                    .padding(horizontal = Space.screen, vertical = Space.sm),
            )
        }
    }
}

/** One step lighter than a card, with an edge and a shadow: it floats over cards of Plank. */
@Composable
private fun UndoBar(message: String, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = Palette.Rope,
        contentColor = Palette.Marble,
        shape = RoundedCornerShape(Radius.md),
        border = BorderStroke(1.dp, Palette.Stone),
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = Space.md, end = Space.xxs, top = Space.xxs, bottom = Space.xxs),
        ) {
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = Space.xs)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            GhostButton(Strings.cancel, onUndo, Modifier.padding(start = Space.xs))
        }
    }
}
