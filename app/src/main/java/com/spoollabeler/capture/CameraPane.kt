package com.spoollabeler.capture

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Size
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File

/** Height of the visible page area, so the camera can use the space left over below the buttons. */
val LocalViewportHeight = compositionLocalOf<Dp?> { null }

/** Space the other controls on the label screen need around the camera feed. Tuned on a Pixel; the page scrolls if more is needed. */
private val SURROUNDING_CONTENT = 380.dp

@Composable
fun CameraPane(onCaptured: (File) -> Unit, onBack: () -> Unit) {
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
        if (permissionGranted) {
            CameraPreview(onCaptured)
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
private fun CameraPreview(onCaptured: (File) -> Unit) {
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
    var cancelPending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val latestOnCaptured by rememberUpdatedState(onCaptured)

    DisposableEffect(lifecycleOwner, previewView) {
        var active = true
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var preview: Preview? = null
        var capture: ImageCapture? = null
        future.addListener({
            if (active) {
                try {
                    val cameraProvider = future.get().also { provider = it }
                    val selector = when {
                        cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                        cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                        else -> throw IllegalStateException("No camera")
                    }
                    val previewUseCase = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider; preview = it }
                    val captureUseCase = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .setOutputFormat(ImageCapture.OUTPUT_FORMAT_JPEG)
                        .setResolutionSelector(
                            ResolutionSelector.Builder().setResolutionStrategy(
                                ResolutionStrategy(Size(1600, 1200), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                            ).build()
                        ).build().also { capture = it }
                    cameraProvider.bindToLifecycle(lifecycleOwner, selector, previewUseCase, captureUseCase)
                    imageCapture = captureUseCase
                } catch (_: Exception) {
                    error = "Camera could not start. Close other camera apps, check permission, and try again."
                }
            }
        }, mainExecutor)
        onDispose {
            active = false
            cancelPending?.invoke()
            cancelPending = null
            imageCapture = null
            val useCases = listOfNotNull(preview, capture).toTypedArray()
            if (useCases.isNotEmpty()) provider?.unbind(*useCases)
        }
    }

    // Fill the space left on screen, but never shorter than 4:3 or taller than 5:4 portrait.
    val viewport = LocalViewportHeight.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val minHeight = maxWidth * 3f / 4f
        val maxHeight = maxWidth * 5f / 4f
        val height = viewport?.let { (it - SURROUNDING_CONTENT).coerceIn(minHeight, maxHeight) } ?: minHeight
        Box(Modifier.fillMaxWidth().height(height).clipToBounds()) {
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        }
    }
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
                val handler = Handler(Looper.getMainLooper())
                var finished = false
                fun abort(message: String) {
                    if (finished) return
                    finished = true
                    handler.removeCallbacksAndMessages(null)
                    CaptureFiles.delete(file)
                    cancelPending = null
                    busy = false
                    error = message
                }
                cancelPending = {
                    // The screen is going away: drop the file without touching UI state.
                    if (!finished) {
                        finished = true
                        handler.removeCallbacksAndMessages(null)
                        CaptureFiles.delete(file)
                    }
                }
                handler.postDelayed({ abort("Capture timed out. Try again.") }, 60_000)
                val callback = object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                        if (finished) {
                            CaptureFiles.delete(file)
                            return
                        }
                        if (file.length() == 0L) {
                            abort("Capture did not save a photo. Try again.")
                            return
                        }
                        finished = true
                        handler.removeCallbacksAndMessages(null)
                        cancelPending = null
                        busy = false
                        latestOnCaptured(file)
                    }
                    override fun onError(exception: ImageCaptureException) {
                        abort("Photo capture failed. Try again.")
                    }
                }
                try {
                    capture.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(), mainExecutor, callback)
                } catch (_: Exception) {
                    abort("Photo capture failed. Reopen the camera and try again.")
                }
            }
        },
    ) { Text(if (busy) "Taking photo..." else "Take picture") }
}
