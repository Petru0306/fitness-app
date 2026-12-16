@file:OptIn(ExperimentalForeignApi::class)

package com.odyssey.fitnessapp.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVCaptureConnection
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVCaptureDeviceInput
import platform.AVFoundation.AVCaptureMetadataOutput
import platform.AVFoundation.AVCaptureMetadataOutputObjectsDelegateProtocol
import platform.AVFoundation.AVCaptureOutput
import platform.AVFoundation.AVCapturePhoto
import platform.AVFoundation.AVCapturePhotoCaptureDelegateProtocol
import platform.AVFoundation.AVCapturePhotoOutput
import platform.AVFoundation.AVCapturePhotoSettings
import platform.AVFoundation.AVCaptureSession
import platform.AVFoundation.AVCaptureSessionPresetPhoto
import platform.AVFoundation.AVCaptureTorchModeOff
import platform.AVFoundation.AVCaptureTorchModeOn
import platform.AVFoundation.AVCaptureVideoOrientationPortrait
import platform.AVFoundation.AVCaptureVideoPreviewLayer
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVMetadataMachineReadableCodeObject
import platform.AVFoundation.AVMetadataObjectTypeEAN13Code
import platform.AVFoundation.AVMetadataObjectTypeEAN8Code
import platform.AVFoundation.AVMetadataObjectTypeUPCECode
import platform.AVFoundation.AVVideoCodecKey
import platform.AVFoundation.AVVideoCodecTypeJPEG
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.fileDataRepresentation
import platform.AVFoundation.hasTorch
import platform.AVFoundation.requestAccessForMediaType
import platform.AVFoundation.torchMode
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSURL
import platform.QuartzCore.CATransaction
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIColor
import platform.UIKit.UIView
import platform.darwin.DISPATCH_QUEUE_PRIORITY_DEFAULT
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_global_queue
import platform.darwin.dispatch_get_main_queue
import platform.posix.memcpy
import kotlin.coroutines.resume

private fun cameraAuthorized() = AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo) == AVAuthorizationStatusAuthorized

/** Asks for camera access when it was never asked; the answer comes back on the main queue. */
private fun requestCameraAccess(onAnswer: (Boolean) -> Unit) {
    when (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)) {
        AVAuthorizationStatusAuthorized -> onAnswer(true)
        AVAuthorizationStatusNotDetermined -> AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { ok ->
            dispatch_async(dispatch_get_main_queue()) { onAnswer(ok) }
        }
        else -> onAnswer(false)
    }
}

@Composable
actual fun CameraPreview(
    controller: CameraController,
    mode: CameraMode,
    onBarcode: (String) -> Unit,
    onStatus: (CameraStatus) -> Unit,
    modifier: Modifier,
) {
    val currentOnBarcode by rememberUpdatedState(onBarcode)
    val currentOnStatus by rememberUpdatedState(onStatus)
    var granted by remember { mutableStateOf(cameraAuthorized()) }
    LaunchedEffect(Unit) {
        if (!granted) requestCameraAccess { ok ->
            granted = ok
            if (!ok) currentOnStatus(CameraStatus.DENIED)
        }
    }
    if (!granted) return

    val camera = remember { IosCamera { code -> currentOnBarcode(code) } }
    DisposableEffect(camera) {
        if (camera.start()) {
            controller.hasTorch = camera.hasTorch
            controller.torchHandler = camera::setTorch
            controller.captureHandler = camera::capture
            currentOnStatus(CameraStatus.READY)
        } else {
            currentOnStatus(CameraStatus.UNAVAILABLE)
        }
        onDispose {
            controller.detach()
            camera.stop()
        }
    }
    DisposableEffect(camera, mode) {
        camera.readBarcodes(mode == CameraMode.BARCODE)
        onDispose { }
    }
    UIKitView(factory = { camera.view }, modifier = modifier)
}

/** One capture session: preview, still photos, and barcodes (only while asked to read them). */
private class IosCamera(onCode: (String) -> Unit) {
    private val session = AVCaptureSession()
    private val previewLayer = AVCaptureVideoPreviewLayer(session = session).apply {
        videoGravity = AVLayerVideoGravityResizeAspectFill
    }
    val view: UIView = PreviewHostView(previewLayer)
    private val photoOutput = AVCapturePhotoOutput()
    private val metadataOutput = AVCaptureMetadataOutput()
    private val metadataDelegate = MetadataDelegate(onCode)
    /** The output holds its delegate weakly: kept here until the photo arrives. */
    private var photoDelegate: PhotoDelegate? = null
    private var device: AVCaptureDevice? = null

    val hasTorch: Boolean get() = device?.hasTorch == true

    fun start(): Boolean {
        val camera = AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo) ?: return false
        val input = AVCaptureDeviceInput.deviceInputWithDevice(camera, null) as? AVCaptureDeviceInput ?: return false
        device = camera
        session.beginConfiguration()
        if (session.canSetSessionPreset(AVCaptureSessionPresetPhoto)) session.sessionPreset = AVCaptureSessionPresetPhoto
        if (!session.canAddInput(input)) {
            session.commitConfiguration()
            return false
        }
        session.addInput(input)
        if (session.canAddOutput(photoOutput)) session.addOutput(photoOutput)
        if (session.canAddOutput(metadataOutput)) {
            session.addOutput(metadataOutput)
            metadataOutput.setMetadataObjectsDelegate(metadataDelegate, dispatch_get_main_queue())
        }
        session.commitConfiguration()
        // startRunning blocks until the camera is up: never on the main thread.
        dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u)) { session.startRunning() }
        return true
    }

    fun stop() {
        setTorch(false)
        dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u)) { session.stopRunning() }
    }

    fun readBarcodes(on: Boolean) {
        val wanted = listOf(AVMetadataObjectTypeEAN13Code, AVMetadataObjectTypeEAN8Code, AVMetadataObjectTypeUPCECode)
        val available = metadataOutput.availableMetadataObjectTypes
        metadataOutput.metadataObjectTypes = if (on) wanted.filter { it in available } else emptyList<Any>()
    }

    fun setTorch(on: Boolean) {
        val camera = device ?: return
        if (!camera.hasTorch) return
        if (camera.lockForConfiguration(null)) {
            camera.torchMode = if (on) AVCaptureTorchModeOn else AVCaptureTorchModeOff
            camera.unlockForConfiguration()
        }
    }

    suspend fun capture(): ByteArray? = suspendCancellableCoroutine { cont ->
        photoOutput.connectionWithMediaType(AVMediaTypeVideo)?.videoOrientation = AVCaptureVideoOrientationPortrait
        val settings = AVCapturePhotoSettings.photoSettingsWithFormat(mapOf<Any?, Any?>(AVVideoCodecKey to AVVideoCodecTypeJPEG))
        val delegate = PhotoDelegate { bytes ->
            photoDelegate = null
            if (cont.isActive) cont.resume(bytes)
        }
        photoDelegate = delegate
        photoOutput.capturePhotoWithSettings(settings, delegate)
    }
}

/** Keeps the preview layer the size of the view. */
private class PreviewHostView(private val preview: AVCaptureVideoPreviewLayer) : UIView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    init {
        backgroundColor = UIColor.blackColor
        layer.addSublayer(preview)
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        preview.frame = bounds
        CATransaction.commit()
    }
}

private class MetadataDelegate(private val onCode: (String) -> Unit) : NSObject(), AVCaptureMetadataOutputObjectsDelegateProtocol {
    override fun captureOutput(output: AVCaptureOutput, didOutputMetadataObjects: List<*>, fromConnection: AVCaptureConnection) {
        didOutputMetadataObjects.firstNotNullOfOrNull { (it as? AVMetadataMachineReadableCodeObject)?.stringValue }?.let(onCode)
    }
}

private class PhotoDelegate(private val done: (ByteArray?) -> Unit) : NSObject(), AVCapturePhotoCaptureDelegateProtocol {
    override fun captureOutput(output: AVCapturePhotoOutput, didFinishProcessingPhoto: AVCapturePhoto, error: NSError?) {
        done(if (error != null) null else didFinishProcessingPhoto.fileDataRepresentation()?.toByteArray())
    }
}

private fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    val result = ByteArray(size)
    if (size > 0) result.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return result
}

@Composable
actual fun rememberOpenAppSettings(): () -> Unit = remember {
    {
        NSURL.URLWithString(UIApplicationOpenSettingsURLString)?.let { url ->
            UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any>(), completionHandler = null)
        }
    }
}

@Composable
actual fun rememberCameraAccess(): (onGranted: () -> Unit, onDenied: () -> Unit) -> Unit = remember {
    { onGranted, onDenied -> requestCameraAccess { ok -> if (ok) onGranted() else onDenied() } }
}
