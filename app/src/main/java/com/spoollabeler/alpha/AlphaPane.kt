package com.spoollabeler.alpha

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.spoollabeler.capture.CameraPane
import java.io.File
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AlphaPane(onHome: () -> Unit, model: AlphaViewModel = viewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    val leave = { if (model.back()) onHome() }
    BackHandler(onBack = leave)
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> uri?.let(model::export) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmUnsaved by remember { mutableStateOf(false) }
    val sample = state.selected
    val role = state.captureRole
    if (sample != null && role != null) {
        CameraPane(
            onCaptured = { model.acceptCapture(it, sample.id, role) },
            onBack = { model.back() },
            title = sample.title + " — " + role.title + " photo",
            instruction = if (role == AlphaRole.LABEL) "Fill the frame with the existing spool label. Keep the printed color and product identity readable." else "Photograph this same spool on the normal station. Include the card and a sharp, unobstructed area of filament winding.",
            labelCapture = role == AlphaRole.LABEL,
            highResolution = true,
            onCaptureDetails = model::cameraDetails,
        )
        return
    }
    Text("Alpha photo collection", style = MaterialTheme.typography.headlineMedium)
    if (state.busy) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(state.busyText)
    }
    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    state.message?.let { Text(it) }
    if (!state.loaded && !state.busy) Button(onClick = model::reload) { Text("Retry loading saved pairs") }
    if (state.pending != null) {
        Text(if (state.busy) "Saving the original capture to durable storage..." else "This photo is still temporary because saving failed. Do not close the app until it is saved.")
        Button(onClick = model::retryCaptureSave, enabled = !state.busy) { Text("Retry saving original photo") }
        TextButton(onClick = { confirmUnsaved = true }, enabled = !state.busy) { Text("Discard unsaved photo") }
    } else if (sample == null) {
        Text("Label photo → station photo → save pair. Collect 5–10 spools; there is no hard limit. No transcription, AI calls, or printing.")
        Text("Saved pairs: " + state.samples.count { it.saved })
        Text("Photos stay in app storage across restarts and normal updates. Export a backup before uninstalling or clearing app data.")
        val draft = state.samples.firstOrNull { !it.saved }
        Button(onClick = if (draft != null) ({ model.select(draft.id) }) else model::start, enabled = state.loaded && !state.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(if (draft != null) "Resume " + draft.title else "Start next spool")
        }
        OutlinedButton(onClick = { export.launch("spool-alpha-" + LocalDate.now() + ".zip") }, enabled = state.loaded && !state.busy && state.samples.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
            Text("Export all photos and index (ZIP)")
        }
        Text("For a repeatability check, collect the first spool again at the end as another pair. Its label identifies the repeat.")
        state.samples.filter { it.saved }.reversed().forEach { saved ->
            OutlinedButton(onClick = { model.select(saved.id) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text(saved.title + " — view saved pair") }
        }
        OutlinedButton(onClick = leave, enabled = !state.busy) { Text("Home") }
    } else {
        Text(sample.title + if (sample.saved) " — saved" else " — unfinished", style = MaterialTheme.typography.titleLarge)
        Text(if (sample.saved) "Originals are retained. This pair cannot be overwritten." else "Each captured photo is saved immediately. You can leave and resume this pair later.")
        for (photoRole in AlphaRole.entries) {
            val photo = sample.photos[photoRole]
            val available = photoRole == AlphaRole.LABEL || sample.photos[AlphaRole.LABEL]?.approved == true
            Text(if (photoRole == AlphaRole.LABEL) "1. Existing spool label" else "2. Filament on the station", style = MaterialTheme.typography.titleMedium)
            if (photo != null) {
                AlphaPhotoReview(photo, photoRole, sample.saved, state.busy || !available, { model.approve(photoRole) }, { model.capture(photoRole) })
            } else {
                Text(if (photoRole == AlphaRole.LABEL) "Keep color wording and product details readable." else "Use the same spool. Include the reference card and clearly visible filament.")
                Button(onClick = { model.capture(photoRole) }, enabled = available && !state.busy, modifier = Modifier.fillMaxWidth()) { Text("Take " + photoRole.key + " photo") }
            }
        }
        if (!sample.saved) {
            Button(onClick = model::savePair, enabled = sample.ready && !state.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Save pair and finish spool") }
            if (!sample.ready) Text("Review both photos and choose Keep before finishing the pair.")
            TextButton(onClick = { confirmDiscard = true }, enabled = !state.busy) { Text("Discard this unfinished pair") }
        }
        OutlinedButton(onClick = leave, enabled = !state.busy) { Text("Back to collection") }
    }
    if (confirmDiscard) AlertDialog(
        onDismissRequest = { confirmDiscard = false },
        title = { Text("Discard unfinished pair?") },
        text = { Text("Both photos in this unfinished pair will be deleted. Saved pairs are not affected.") },
        confirmButton = { TextButton(onClick = { confirmDiscard = false; model.discardDraft() }) { Text("Discard pair") } },
        dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep pair") } },
    )
    if (confirmUnsaved) AlertDialog(
        onDismissRequest = { confirmUnsaved = false },
        title = { Text("Discard unsaved photo?") },
        text = { Text("Only the temporary capture will be removed. Existing saved photos remain.") },
        confirmButton = { TextButton(onClick = { confirmUnsaved = false; model.discardUnsavedCapture() }) { Text("Discard photo") } },
        dismissButton = { TextButton(onClick = { confirmUnsaved = false }) { Text("Keep trying") } },
    )
}

@Composable
private fun AlphaPhotoReview(photo: AlphaPhoto, role: AlphaRole, saved: Boolean, busy: Boolean, approve: () -> Unit, retake: () -> Unit) {
    val decoded = previewBitmap(photo.jpeg, 1600)
    val bitmap = decoded?.getOrNull()
    var enlarged by remember(photo.jpeg) { mutableStateOf(false) }
    if (bitmap != null) {
        Image(bitmap.asImageBitmap(), role.title + " photo; tap to enlarge", Modifier.fillMaxWidth().height(220.dp).clickable { enlarged = true }, contentScale = ContentScale.Fit)
        TextButton(onClick = { enlarged = true }) { Text("Enlarge / check sharpness") }
    } else if (decoded == null) CircularProgressIndicator() else Text("Preview could not open. The original is still stored; retake if needed.", color = MaterialTheme.colorScheme.error)
    Text((if (photo.approved) "Kept" else "Needs review") + if (photo.raw != null) " · JPEG + RAW preserved" else " · JPEG preserved")
    if (!saved) {
        if (!photo.approved) Button(onClick = approve, enabled = bitmap != null && !busy, modifier = Modifier.fillMaxWidth()) { Text("Keep " + role.key + " photo") }
        OutlinedButton(onClick = retake, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Retake " + role.key + " photo") }
    }
    if (enlarged) AlphaZoomPhoto(photo.jpeg, role.title + " photo") { enlarged = false }
}

@Composable
private fun previewBitmap(file: File, longestSide: Int): Result<Bitmap>? {
    val result by produceState<Result<Bitmap>?>(null, file, longestSide) {
        var bitmap: Bitmap? = null
        try {
            withContext(Dispatchers.IO) {
                bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                    require(info.size.width.toLong() * info.size.height <= 80_000_000) { "Photo is too large to preview." }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                    val ratio = minOf(1.0, longestSide.toDouble() / maxOf(info.size.width, info.size.height))
                    decoder.setTargetSize((info.size.width * ratio).roundToInt().coerceAtLeast(1), (info.size.height * ratio).roundToInt().coerceAtLeast(1))
                }
            }
            value = Result.success(requireNotNull(bitmap))
            awaitDispose { }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            value = Result.failure(failure)
        } finally { bitmap?.recycle() }
    }
    return result
}

@Composable
private fun AlphaZoomPhoto(file: File, title: String, close: () -> Unit) {
    val decoded = previewBitmap(file, 3200)
    val bitmap = decoded?.getOrNull()
    var zoom by remember(file) { mutableFloatStateOf(1f) }
    var offset by remember(file) { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize(1, 1)) }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title + " — pinch to zoom, drag to pan", style = MaterialTheme.typography.titleMedium)
                Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().onSizeChanged { size = it }.pointerInput(file) {
                    detectTransformGestures { _, pan, scale, _ ->
                        zoom = (zoom * scale).coerceIn(1f, 6f)
                        val maxX = size.width * (zoom - 1f) / 2f
                        val maxY = size.height * (zoom - 1f) / 2f
                        offset = Offset((offset.x + pan.x).coerceIn(-maxX, maxX), (offset.y + pan.y).coerceIn(-maxY, maxY))
                    }
                }, contentAlignment = Alignment.Center) {
                    if (bitmap != null) Image(bitmap.asImageBitmap(), title, Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = offset.x; translationY = offset.y }, contentScale = ContentScale.Fit)
                    else Text(if (decoded == null) "Opening larger preview..." else "Could not open larger preview. The stored original has not been changed.")
                }
                Slider(value = zoom, onValueChange = { zoom = it; offset = Offset.Zero }, valueRange = 1f..6f)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { zoom = 1f; offset = Offset.Zero }) { Text("Fit photo") }
                    Button(onClick = close) { Text("Done checking") }
                }
            }
        }
    }
}
