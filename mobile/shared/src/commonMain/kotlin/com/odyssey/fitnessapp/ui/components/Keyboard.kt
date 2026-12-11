package com.odyssey.fitnessapp.ui.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController

/**
 * Closes the keyboard (and leaves the text field) on a tap that nothing else handles: empty space,
 * plain text, a card. Compose keeps a field focused until something else takes focus, so without
 * this the keyboard stays up until the screen is left.
 *
 * Put it on a container: its children see the tap first, and the ones that use it — buttons, chips,
 * and text fields (so tapping another field moves the cursor there, keyboard up) — consume it, so
 * it never reaches here. Scrolling isn't a tap either. Dialogs and bottom sheets are separate
 * windows and close on their own.
 */
@Composable
fun Modifier.dismissKeyboardOnTap(): Modifier {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    return pointerInput(focus, keyboard) {
        detectTapGestures(onTap = {
            focus.clearFocus()
            keyboard?.hide()
        })
    }
}
