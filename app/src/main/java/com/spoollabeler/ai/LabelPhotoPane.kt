package com.spoollabeler.ai

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.spoollabeler.AppUiState
import com.spoollabeler.AppViewModel
import com.spoollabeler.capture.CameraPane
import com.spoollabeler.label.SpoolLabelRenderer
import com.spoollabeler.printer.PrinterResult
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun LabelPhotoPane(appState: AppUiState, appModel: AppViewModel, model: LabelPhotoViewModel = viewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    val enabled = !state.busy && !appState.printerBusy
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> uri?.let(model::importPhoto) }
    LaunchedEffect(Unit) { model.reloadSettings() }
    // A printer result belongs to the label it printed. Clear it when the photo or the label changes, so an old
    // "print completed" never appears under a different label (manual entry has no photo to change).
    LaunchedEffect(state.photo, state.preview) { appModel.clearPrinterResult() }
    BackHandler(enabled = state.capturing && state.photo != null) { model.cancelCamera() }
    BackHandler(enabled = !state.capturing && state.photo == null && state.draft != null) { model.reset() }
    Text(if (state.capturing) "Spool or box label" else if (state.photo == null) "Type label details" else "Your label", style = MaterialTheme.typography.headlineLarge)
    if (state.capturing && enabled) {
        CameraPane(model::acceptPhoto, model::cancelCamera)
        OutlinedButton(onClick = { picker.launch("image/*") }, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Choose an existing photo") }
        OutlinedButton(onClick = model::enterManually, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Type details, no photo") }
    } else {
        if (state.busy) {
            CircularProgressIndicator()
            Text("Reading the label and finding specific color examples…")
        }
        state.preview?.let { label ->
            val rendered by produceState<Result<Bitmap>?>(null, label) {
                value = null
                value = withContext(Dispatchers.Default) { runCatching { SpoolLabelRenderer.render(label) } }
            }
            val bitmap = rendered?.getOrNull()
            DisposableEffect(bitmap) { onDispose { bitmap?.recycle() } }
            bitmap?.let { Image(it.asImageBitmap(), "Label: " + label.colorName + ", " + label.uses.joinToString() + ", " + label.material,
                Modifier.fillMaxWidth().heightIn(min = 130.dp, max = 230.dp), contentScale = ContentScale.Fit) }
            rendered?.exceptionOrNull()?.let { Text(it.message ?: "Text does not fit. Edit the wording below.", color = MaterialTheme.colorScheme.error) }
            Button(onClick = { appModel.printSpoolLabel(label) }, enabled = enabled && bitmap != null,
                modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)) { Text("Print label") }
            PrinterResult(appState)
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (!state.busy && state.photo != null) {
            if (!state.editing) TextButton(onClick = model::beginEditing, enabled = enabled) { Text("Edit label details") }
            if (state.preview == null && state.config.service != AiService.OFF) OutlinedButton(onClick = model::readLabel, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text("Try AI again") }
        }
        if (state.editing) state.draft?.let { draft ->
            Text("Label details", style = MaterialTheme.typography.titleLarge)
            LabelField("Printed color name", draft.colorName, enabled) { model.edit(draft.copy(colorName = it)) }
            LabelField("Material", draft.material, enabled) { model.edit(draft.copy(material = it)) }
            draft.uses.forEachIndexed { index, example ->
                LabelField("Color example " + (index + 1), example, enabled) { replacement ->
                    model.edit(draft.copy(uses = draft.uses.mapIndexed { position, existing -> if (position == index) replacement else existing }))
                }
            }
            if (draft.uses.size < 3) TextButton(onClick = { model.edit(draft.copy(uses = draft.uses + "")) }, enabled = enabled) { Text("Add third example") }
            if (draft.uses.size == 3) TextButton(onClick = { model.edit(draft.copy(uses = draft.uses.take(2))) }, enabled = enabled) { Text("Remove third example") }
            if (draft.evidence.isNotBlank()) Text("Read from photo: " + draft.evidence)
        }
        OutlinedButton(onClick = model::reset, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(if (state.photo == null) "Back to camera" else "Take another picture") }
    }
    if (state.capturing) state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = appModel::openAiSettings, enabled = enabled, modifier = Modifier.weight(1f)) { Text("AI settings") }
        OutlinedButton(onClick = appModel::openPrinterSettings, enabled = enabled, modifier = Modifier.weight(1f)) { Text("Printer settings") }
    }
    val destination = runCatching { URI(state.config.endpoint).host }.getOrNull() ?: "configure a server"
    Text(if (state.config.service == AiService.OFF) "AI off · enter label details manually." else "Capture auto-sends to " + destination + ". " + if (state.config.endpoint.startsWith("http:")) "Local HTTP is unencrypted." else "Provider charges may apply.", style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun LabelField(label: String, value: String, enabled: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, label = { Text(label) }, singleLine = true, enabled = enabled, modifier = Modifier.fillMaxWidth())
}
