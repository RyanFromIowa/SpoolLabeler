package com.spoollabeler.measurement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.spoollabeler.AppUiState
import com.spoollabeler.AppViewModel
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun MeasurementPane(file: File?, state: AppUiState, model: AppViewModel) {
    Text("Color measurement", style = MaterialTheme.typography.headlineLarge)
    if (file != null && com.spoollabeler.capture.CaptureFiles.rawFor(file).length() > 0) {
        Text("RAW + JPEG saved locally. Preview and measurements below still use JPEG. The paired DNG is for RAW comparison; improved accuracy is not yet verified.", fontWeight = FontWeight.Bold)
    }
    Text("The app looks for an upright reference card and filament wrap beside it, then calculates locally. The editor remains available if selection needs help. AI naming comes later.")
    val decoded by produceState<Result<DecodedPhoto>?>(null, file) {
        value = null
        var frame: DecodedPhoto? = null
        try {
            withContext(Dispatchers.IO) { frame = PhotoDecoder.decode(requireNotNull(file)) }
            value = Result.success(requireNotNull(frame))
            awaitDispose { }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            value = Result.failure(failure)
        } finally { frame?.bitmap?.recycle() }
    }
    val frame = decoded?.getOrNull()
    val points = state.measurementPoints
    LaunchedEffect(frame, file) {
        if (frame != null && file != null) model.detectPhoto(frame.image, file.absolutePath)
    }
    state.detectionMessage?.let { Text(it, fontWeight = FontWeight.Bold) }
    if (state.detectionBusy) {
        CircularProgressIndicator()
        OutlinedButton(onClick = model::resetMeasurement, modifier = Modifier.fillMaxWidth()) { Text("Select manually instead") }
    }
    val instructions = listOf(
        "1 of 6: tap the card’s outer upper-left corner.",
        "2 of 6: tap the card’s outer upper-right corner.",
        "3 of 6: tap the card’s outer lower-right corner.",
        "4 of 6: tap the card’s outer lower-left corner.",
        "5 of 6: tap the upper-left of a small filament area, below the top flange.",
        "6 of 6: tap the lower-right of that filament area. Avoid the plastic spool and obvious bright streaks.",
    )
    if (!state.detectionBusy) Text(if (points.size < 6) instructions[points.size] else "Inspect the card boxes and filament rectangle. Adjust if needed; changing a point clears the old result.", fontWeight = FontWeight.Bold)
    if (frame != null) {
        var editing by remember(file) { mutableStateOf(false) }
        var confirmDetection by remember(file) { mutableStateOf(false) }
        RegionPhoto(
            frame.bitmap, points, state.measurement,
            Modifier.fillMaxWidth().aspectRatio(frame.bitmap.width.toFloat() / frame.bitmap.height),
            enabled = !state.measurementBusy && !state.detectionBusy,
            onTap = model::markMeasurementPoint,
        )
        OutlinedButton(onClick = { editing = true }, enabled = !state.measurementBusy && !state.detectionBusy, modifier = Modifier.fillMaxWidth()) {
            Text("Enlarge photo / adjust points")
        }
        if (editing) RegionEditor(frame.bitmap, state, model) { editing = false }
        TextButton(
            onClick = { if (points.isEmpty()) model.detectPhoto(frame.image, requireNotNull(file).absolutePath, force = true) else confirmDetection = true },
            enabled = !state.measurementBusy && !state.detectionBusy,
        ) { Text("Detect regions again") }
        if (confirmDetection) AlertDialog(
            onDismissRequest = { confirmDetection = false },
            title = { Text("Replace these regions?") },
            text = { Text("Automatic detection will replace your current points and measurement. Nothing will be printed or uploaded.") },
            confirmButton = { TextButton(onClick = {
                confirmDetection = false
                model.detectPhoto(frame.image, requireNotNull(file).absolutePath, force = true)
            }) { Text("Detect again") } },
            dismissButton = { TextButton(onClick = { confirmDetection = false }) { Text("Keep regions") } },
        )
        state.detection?.let { detection ->
            Text("Selection: ${detection.method}. Grid feature score ${detection.card?.gridScore?.let(::number) ?: "unavailable"}; wrap texture score ${detection.filament?.textureScore?.let(::number) ?: "unavailable"}. These are heuristic scores, not accuracy percentages.", style = MaterialTheme.typography.bodySmall)
        }
    } else if (decoded?.isFailure == true) {
        Text("Photo could not be decoded: ${decoded?.exceptionOrNull()?.message ?: "Choose another image or retake it."}", color = MaterialTheme.colorScheme.error)
    } else CircularProgressIndicator()
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = model::undoMeasurementPoint, enabled = points.isNotEmpty() && !state.detectionBusy, modifier = Modifier.weight(1f)) { Text("Undo point") }
        OutlinedButton(onClick = model::resetMeasurement, enabled = points.isNotEmpty() && !state.detectionBusy, modifier = Modifier.weight(1f)) { Text("Reset regions") }
    }
    Button(
        onClick = { if (frame != null && file != null) model.measurePhoto(frame.image, file.absolutePath) },
        enabled = frame != null && points.size == 6 && !state.measurementBusy && !state.detectionBusy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) { Text(if (state.measurementBusy) "Calculating…" else "Calculate approximate color") }
    if (state.measurementBusy) CircularProgressIndicator()
    state.measurementError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    state.measurement?.let { MeasurementResultPane(it, points) }
    Text("Photo is temporary and stays on this phone. No AI request or measured-label printing is available in this diagnostic step.")
    OutlinedButton(onClick = model::openCamera, modifier = Modifier.fillMaxWidth()) { Text("Retake photo") }
    OutlinedButton(onClick = model::goHome, modifier = Modifier.fillMaxWidth()) { Text("Discard and go home") }
}

@Composable
private fun MeasurementResultPane(result: ColorMeasurement, points: List<ImagePoint>) {
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (result.quality == MeasurementQuality.APPROXIMATE) "Approximate measurement" else "Unable to measure this selection", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            result.primaryEstimate?.let { estimate ->
                Text("Estimated color: ${estimate.rgb.hex()}")
                Text("Camera sRGB estimate, not card-calibrated. Experimental card correction is kept in diagnostics.")
                Text("Derived CIELAB: L ${number(estimate.lab.lightness)}, a ${number(estimate.lab.greenRed)}, b ${number(estimate.lab.blueYellow)}")
                Text("Color naming is not connected yet. This estimate is not a finished spool label.")
            }
            result.warnings.forEach { Text("• $it") }
        }
    }
    var expanded by remember(result) { mutableStateOf(false) }
    TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Hide measurement diagnostics" else "Show measurement diagnostics") }
    if (expanded) SelectionContainer {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            result.primaryEstimate?.let { Text("Primary estimate method: ${it.method}; camera sRGB with D65-derived Lab.") }
            result.correctedLab?.let { lab ->
                Text("Experimental card-corrected CIELAB: L ${number(lab.lightness)}, a ${number(lab.greenRed)}, b ${number(lab.blueYellow)}. Not used for the primary estimate.")
            }
            Text("Input: processed sRGB. Reference/output: D65 / 2° assumed. Display hex is clipped to sRGB; the measurement is approximate.")
            Text("Sampled JPEG ${result.raw.rgb.hex()} → experimental correction ${result.correctedRgb?.hex() ?: "unavailable"}")
            Text("Filament pixels: ${result.raw.retainedPixels} retained / ${result.raw.sampledPixels} sampled")
            if (result.raw.comparedRegions > 0) {
                Text("Subregion difference: ${"%.3f".format(result.raw.regionDisagreement)} across ${result.raw.comparedRegions}/9 regions (heuristic RGB distance, not color accuracy)")
            } else {
                Text("Subregion comparison unavailable: selection too small.")
            }
            Text("Card patches: ${result.patches.count { it.excludedReason == null }} / 18 used")
            Text("X means excluded from the correction. Used patches may still carry a high-mismatch warning.")
            Text("Mean card fit ΔE76: ${result.meanFitError?.let(::number) ?: "unavailable"}; leave-one-out: ${result.meanHeldOutError?.let(::number) ?: "unavailable"}. These are card checks, not filament accuracy guarantees.")
            result.patches.forEach { patch ->
                Text("${patch.reference.index}. ${patch.reference.name}: ${patch.sample.rgb.hex()} — ${patch.usageDescription}; initial held-out ΔE76 ${patch.initialHeldOutError?.let(::number) ?: "—"}; final held-out ΔE76 ${patch.heldOutError?.let(::number) ?: "—"}")
            }
            Text("Experimental correction method: ${result.method}; reference: ${result.referenceId}; measured: ${result.measuredAt}")
            Text("Regions: ${points.joinToString { String.format(Locale.ROOT, "(%.4f, %.4f)", it.horizontal, it.vertical) }}")
        }
    }
}

private fun number(value: Double): String = String.format(Locale.ROOT, "%.1f", value)
