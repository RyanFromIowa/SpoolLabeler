package com.spoollabeler.capture

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Size
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as CanvasSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun CameraPane(
    onCaptured: (File) -> Unit,
    onBack: () -> Unit,
    title: String = "Station photo",
    instruction: String = "After capture, the app tries automatic card and filament selection for approximate measurement. Photos stay on this phone.",
    labelCapture: Boolean = false,
    highResolution: Boolean = false,
    onCaptureDetails: (String) -> Unit = {},
    compact: Boolean = false,
) {
    val context = LocalContext.current
    var permissionGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var permissionAttempted by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        permissionGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionGranted = granted
        permissionAttempted = true
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!compact) Text(title, style = MaterialTheme.typography.headlineMedium)
        if (instruction.isNotBlank()) Text(instruction)
        if (permissionGranted) {
            CameraPreview(onCaptured, onBack, labelCapture, highResolution, onCaptureDetails, compact)
        } else {
            Text("Allow the camera to photograph a label, or choose an existing photo instead.")
            Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) { Text("Allow camera") }
            if (permissionAttempted) {
                Text("If Android no longer asks, enable Camera in this app's settings.")
                OutlinedButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))
                }) { Text("Open app settings") }
            }
            OutlinedButton(onClick = onBack) { Text("Back") }
        }
    }
}

@Composable
@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
private fun CameraPreview(onCaptured: (File) -> Unit, onBack: () -> Unit, labelCapture: Boolean, highResolution: Boolean, onCaptureDetails: (String) -> Unit, compact: Boolean) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // COMPATIBLE (TextureView) keeps the feed inside the scrolling page. The default SurfaceView can float over
    // neighbouring buttons and text when the page is scrolled.
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var allowRaw by remember { mutableStateOf(!labelCapture) }
    var cameraDescription by remember { mutableStateOf("unknown") }
    var rawEnabled by remember { mutableStateOf(false) }
    var captureStatus by remember { mutableStateOf("Checking capture formats...") }
    var cancelPending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val active = remember { AtomicBoolean(true) }
    val latestOnCaptured by rememberUpdatedState(onCaptured)
    val latestOnCaptureDetails by rememberUpdatedState(onCaptureDetails)

    DisposableEffect(lifecycleOwner, previewView, allowRaw) {
        active.set(true)
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var preview: Preview? = null
        var capture: ImageCapture? = null
        future.addListener({
            if (active.get()) {
                try {
                    provider = future.get()
                    val selector = when {
                        provider!!.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                        provider!!.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                        else -> throw IllegalStateException("No camera")
                    }
                    preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                    val cameraInfo = selector.filter(provider!!.availableCameraInfos).first()
                    cameraDescription = "Camera2 id " + Camera2CameraInfo.from(cameraInfo).cameraId + if (selector == CameraSelector.DEFAULT_BACK_CAMERA) "; back" else "; front"
                    val formats = ImageCapture.getImageCaptureCapabilities(cameraInfo).supportedOutputFormats
                    val tryRaw = allowRaw && ImageCapture.OUTPUT_FORMAT_RAW_JPEG in formats
                    fun createCapture(paired: Boolean) = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .setOutputFormat(if (paired) ImageCapture.OUTPUT_FORMAT_RAW_JPEG else ImageCapture.OUTPUT_FORMAT_JPEG)
                        .setResolutionSelector(
                            ResolutionSelector.Builder().setResolutionStrategy(
                                if (highResolution) ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY
                                else ResolutionStrategy(Size(1600, 1200), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                            ).build()
                        ).build()
                    capture = createCapture(tryRaw)
                    rawEnabled = tryRaw
                    try {
                        provider!!.bindToLifecycle(lifecycleOwner, selector, preview!!, capture!!)
                        captureStatus = if (tryRaw) "RAW + JPEG capture. Both original files will be available after capture." else "JPEG only: RAW pairing is unavailable or disabled for this camera."
                    } catch (failure: Exception) {
                        if (!tryRaw) throw failure
                        provider!!.unbind(preview!!, capture!!)
                        capture = createCapture(false)
                        provider!!.bindToLifecycle(lifecycleOwner, selector, preview!!, capture!!)
                        rawEnabled = false
                        captureStatus = "JPEG fallback: this camera could not start paired RAW capture."
                    }
                    imageCapture = capture
                } catch (_: Exception) {
                    error = "Camera could not start. Close other camera apps, check permission, and try again."
                }
            }
        }, mainExecutor)
        onDispose {
            active.set(false)
            cancelPending?.invoke()
            cancelPending = null
            imageCapture = null
            val useCases = listOfNotNull(preview, capture).toTypedArray()
            if (useCases.isNotEmpty()) provider?.unbind(*useCases)
        }
    }

    Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f).clipToBounds()) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        if (!labelCapture) Canvas(Modifier.fillMaxSize()) {
            drawRect(Color.White, Offset(size.width * 0.06f, size.height * 0.12f), CanvasSize(size.width * 0.38f, size.height * 0.76f), style = Stroke(3.dp.toPx()))
            drawRect(Color.White, Offset(size.width * 0.55f, size.height * 0.40f), CanvasSize(size.width * 0.38f, size.height * 0.36f), style = Stroke(3.dp.toPx()))
        }
    }
    if (!compact) {
        Text(if (labelCapture) "Fill the view with the label; check the color wording and product details after capture." else "Guides only: upright card on the left, filament wrap on the right. Keep both clearly visible.")
        Text(captureStatus)
    }
    if (allowRaw) TextButton(onClick = { allowRaw = false }, enabled = !busy) { Text("Use JPEG only instead") }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Button(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        enabled = imageCapture != null && !busy,
        onClick = {
            val capture = imageCapture ?: return@Button
            busy = true
            error = null
            val file = runCatching { File.createTempFile("spool-capture-", ".jpg", context.cacheDir) }.getOrNull()
            if (file == null) {
                busy = false
                error = "Could not create a temporary photo. Check free storage and try again."
            } else {
                capture.targetRotation = previewView.display?.rotation ?: Surface.ROTATION_0
                val options = ImageCapture.OutputFileOptions.Builder(file).build()
                val paired = rawEnabled
                val progress = CaptureProgress(paired)
                val handler = Handler(Looper.getMainLooper())
                var aborted = false
                var delivered = false
                fun abort(message: String) {
                    if (!progress.fail()) return
                    aborted = true
                    CaptureFiles.delete(file)
                    cancelPending = null
                    if (active.get()) {
                        busy = false
                        error = message
                    }
                }
                val timeout = Runnable { abort("Capture timed out. Try again, or choose JPEG only.") }
                cancelPending = {
                    handler.removeCallbacks(timeout)
                    abort("Capture cancelled.")
                }
                handler.postDelayed(timeout, 60_000)
                val callback = object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                        if (delivered) return
                        if (aborted || !active.get()) {
                            CaptureFiles.delete(file)
                            return
                        }
                        if (progress.saved(output.imageFormat == ImageFormat.RAW_SENSOR)) {
                            handler.removeCallbacks(timeout)
                            cancelPending = null
                            if (file.length() == 0L || (paired && CaptureFiles.rawFor(file).length() == 0L)) {
                                aborted = true
                                CaptureFiles.delete(file)
                                busy = false
                                error = "Capture did not save both files. Try again, or choose JPEG only."
                            } else {
                                delivered = true
                                busy = false
                                latestOnCaptureDetails(cameraDescription + if (paired) "; RAW+JPEG" else "; JPEG")
                                latestOnCaptured(file)
                            }
                        }
                    }
                    override fun onError(exception: ImageCaptureException) {
                        handler.removeCallbacks(timeout)
                        abort("Photo capture failed. Try again, or choose JPEG only.")
                    }
                }
                try {
                    if (paired) {
                        val rawOptions = ImageCapture.OutputFileOptions.Builder(CaptureFiles.rawFor(file)).build()
                        capture.takePicture(rawOptions, options, mainExecutor, callback)
                    } else {
                        capture.takePicture(options, mainExecutor, callback)
                    }
                } catch (_: Exception) {
                    handler.removeCallbacks(timeout)
                    abort("Photo capture failed. Go back and reopen the camera, or choose JPEG only.")
                }
            }
        },
    ) { Text(if (busy) "Taking photo..." else if (compact) "Take picture" else if (labelCapture) "Take label photo" else "Take station photo") }
    if (!compact) OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Back") }
}
