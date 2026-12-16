package com.odyssey.fitnessapp.ui.platform

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.provider.Settings
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlin.coroutines.resume

private fun Context.hasCameraPermission() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** Meal photos are shrunk to 1600 px before sending: a ~2 MP capture is plenty and fast. */
private val captureResolution = ResolutionSelector.Builder()
    .setResolutionStrategy(ResolutionStrategy(Size(1920, 1440), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
    .build()

private val barcodeOptions = BarcodeScannerOptions.Builder()
    .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
    .build()

@Composable
actual fun CameraPreview(
    controller: CameraController,
    mode: CameraMode,
    onBarcode: (String) -> Unit,
    onStatus: (CameraStatus) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnBarcode by rememberUpdatedState(onBarcode)
    val currentOnStatus by rememberUpdatedState(onStatus)
    var granted by remember { mutableStateOf(context.hasCameraPermission()) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (!ok) currentOnStatus(CameraStatus.DENIED)
    }
    LaunchedEffect(Unit) {
        if (!granted) permission.launch(Manifest.permission.CAMERA)
    }
    if (!granted) return

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            // A TextureView: animates and clips with the Compose content around it.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val executor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }

    DisposableEffect(lifecycleOwner, mode) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var disposed = false
        val scanner = if (mode == CameraMode.BARCODE) BarcodeScanning.getClient(barcodeOptions) else null
        future.addListener({
            if (disposed) return@addListener
            try {
                val p = future.get().also { provider = it }
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                val useCases = mutableListOf<UseCase>(preview)
                val capture = if (mode == CameraMode.MEAL) {
                    ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .setResolutionSelector(captureResolution)
                        .build()
                        .also(useCases::add)
                } else {
                    null
                }
                if (scanner != null) {
                    ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { analysis ->
                            analysis.setAnalyzer(executor) { image -> readBarcodes(image, scanner) { code -> currentOnBarcode(code) } }
                            useCases.add(analysis)
                        }
                }
                p.unbindAll()
                val camera = p.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, *useCases.toTypedArray())
                controller.hasTorch = camera.cameraInfo.hasFlashUnit()
                controller.torchHandler = { on -> camera.cameraControl.enableTorch(on) }
                if (controller.torchOn) camera.cameraControl.enableTorch(true)
                controller.captureHandler = capture?.let { c -> { c.takeUprightJpeg(executor) } }
                currentOnStatus(CameraStatus.READY)
            } catch (e: Exception) {
                currentOnStatus(CameraStatus.UNAVAILABLE)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            disposed = true
            controller.captureHandler = null
            controller.torchHandler = null
            provider?.unbindAll()
            scanner?.close()
        }
    }
    DisposableEffect(Unit) { onDispose { controller.detach() } }

    AndroidView(factory = { previewView }, modifier = modifier)
}

@androidx.annotation.OptIn(ExperimentalGetImage::class)
private fun readBarcodes(image: ImageProxy, scanner: com.google.mlkit.vision.barcode.BarcodeScanner, onCode: (String) -> Unit) {
    val media = image.image
    if (media == null) {
        image.close()
        return
    }
    scanner.process(InputImage.fromMediaImage(media, image.imageInfo.rotationDegrees))
        .addOnSuccessListener { codes -> codes.firstNotNullOfOrNull { it.rawValue }?.let(onCode) }
        .addOnCompleteListener { image.close() }
}

private suspend fun ImageCapture.takeUprightJpeg(executor: Executor): ByteArray? = suspendCancellableCoroutine { cont ->
    takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
        override fun onCaptureSuccess(image: ImageProxy) {
            val bytes = try {
                image.toUprightJpeg()
            } catch (e: Exception) {
                null
            } finally {
                image.close()
            }
            if (cont.isActive) cont.resume(bytes)
        }

        override fun onError(exception: ImageCaptureException) {
            if (cont.isActive) cont.resume(null)
        }
    })
}

/** The sensor's picture turned the way the phone was held, re-encoded without metadata. */
private fun ImageProxy.toUprightJpeg(): ByteArray {
    val bitmap = toBitmap()
    val degrees = imageInfo.rotationDegrees
    val upright = if (degrees == 0) bitmap else {
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
    }
    return ByteArrayOutputStream().use { out ->
        upright.compress(Bitmap.CompressFormat.JPEG, 90, out)
        out.toByteArray()
    }
}

@Composable
actual fun rememberOpenAppSettings(): () -> Unit {
    val context = LocalContext.current
    return remember(context) {
        {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

@Composable
actual fun rememberCameraAccess(): (onGranted: () -> Unit, onDenied: () -> Unit) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<Pair<() -> Unit, () -> Unit>?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        pending?.let { (granted, denied) -> if (ok) granted() else denied() }
        pending = null
    }
    return remember(context, launcher) {
        { onGranted, onDenied ->
            if (context.hasCameraPermission()) {
                onGranted()
            } else {
                pending = onGranted to onDenied
                launcher.launch(Manifest.permission.CAMERA)
            }
        }
    }
}
