package com.odyssey.fitnessapp.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/** What the in-app camera is doing: photographing a meal, or reading barcodes. */
enum class CameraMode { MEAL, BARCODE }

enum class CameraStatus {
    STARTING,
    READY,
    /** The user refused camera access (the app can only send them to its settings). */
    DENIED,
    /** No usable camera (or it failed to start). */
    UNAVAILABLE,
}

/**
 * Handle on the live camera, hoisted by the screen: take a picture, switch the torch. The
 * platform preview fills in what its camera supports while it is on screen.
 */
class CameraController {
    internal var captureHandler: (suspend () -> ByteArray?)? = null
    internal var torchHandler: ((Boolean) -> Unit)? = null

    /** True once the running camera turns out to have a torch. */
    var hasTorch by mutableStateOf(false)
        internal set

    var torchOn by mutableStateOf(false)
        private set

    /** A JPEG of what the camera sees (upright on Android; with its orientation tag on iOS); null on failure. */
    suspend fun capture(): ByteArray? = captureHandler?.invoke()

    fun setTorch(on: Boolean) {
        val handler = torchHandler ?: return
        torchOn = on
        handler(on)
    }

    internal fun detach() {
        captureHandler = null
        torchHandler = null
        hasTorch = false
        torchOn = false
    }
}

/**
 * The live back camera, filling [modifier]. Asks for camera access the first time; [onStatus]
 * reports when it runs or why it can't. In [CameraMode.BARCODE] every EAN/UPC code it reads is
 * passed to [onBarcode] (repeatedly, while it stays in view: the caller decides when to act).
 */
@Composable
expect fun CameraPreview(
    controller: CameraController,
    mode: CameraMode,
    onBarcode: (String) -> Unit,
    onStatus: (CameraStatus) -> Unit,
    modifier: Modifier = Modifier,
)

/** Opens this app's page in the system settings (where camera access can be turned back on). */
@Composable
expect fun rememberOpenAppSettings(): () -> Unit

/**
 * Returns an action that runs `onGranted` once the app may use the camera (asking the user the
 * first time), or `onDenied` when access was refused.
 */
@Composable
expect fun rememberCameraAccess(): (onGranted: () -> Unit, onDenied: () -> Unit) -> Unit
