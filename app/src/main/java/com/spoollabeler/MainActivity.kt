package com.spoollabeler

import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.spoollabeler.capture.CameraPane
import com.spoollabeler.alpha.AlphaPane
import com.spoollabeler.ai.LabelPhotoPane
import com.spoollabeler.ai.AiSettingsPane
import com.spoollabeler.domain.DemoLabel
import com.spoollabeler.domain.DemoQrCodec
import com.spoollabeler.domain.DemoSample
import com.spoollabeler.domain.Material
import com.spoollabeler.label.DemoLabelRenderer
import com.spoollabeler.measurement.MeasurementPane
import com.spoollabeler.printer.ConfirmPrintButton
import com.spoollabeler.printer.PrinterPane
import com.spoollabeler.printer.PrinterResult
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { SpoolLabelerApp() }
    }
}

@Composable
private fun SpoolLabelerApp(model: AppViewModel = viewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    val scrollState = rememberScrollState()
    LaunchedEffect(state.screen) { scrollState.scrollTo(0) }
    BackHandler(enabled = state.screen != Screen.HOME && state.screen != Screen.ALPHA) { model.goHome() }
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Color(0xFF165B46),
            secondaryContainer = Color(0xFFE8EEE9),
            background = Color(0xFFF9FAF7),
            surface = Color(0xFFF9FAF7),
        ),
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(scrollState).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (state.screen != Screen.HOME) Text("SPOOL LABELER", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                when (state.screen) {
                    Screen.HOME -> LabelPhotoPane(state, model)
                    Screen.AI_SETTINGS -> AiSettingsPane(state.aiSettingsEntry, model::goHome)
                    Screen.DEVELOPMENT -> HomePane(state, model)
                    Screen.CAMERA -> CameraPane(model::acceptPhoto, model::goHome)
                    Screen.PHOTO -> MeasurementPane(state.photo, state, model)
                    Screen.DEMO -> state.session.preview?.let { label ->
                        DemoPane(label, state, model)
                    }
                    Screen.CAPABILITIES -> CapabilitiesPane(state, model.deviceDescription, model::openCapabilities, model::goHome)
                    Screen.PRINTER -> PrinterPane(state, model)
                    Screen.ALPHA -> AlphaPane(model::goHome)
                }
            }
        }
    }
}

@Composable
private fun HomePane(state: AppUiState, model: AppViewModel) {
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let(model::importPhoto)
    }
    Text("Words you can use.", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
    Notice("LEGACY RESEARCH TOOLS", "Color recovery is archived. These older capture, measurement and demo tools are retained for reference; they are not the new label-photo workflow.")
    Button(onClick = model::openAlphaCollection, enabled = !state.importingPhoto, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Text("Alpha test: collect photo pairs", fontSize = 18.sp)
    }
    Text("Other development tools", style = MaterialTheme.typography.titleLarge)
    Text("Material", style = MaterialTheme.typography.titleLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Material.entries.forEach { material ->
            FilterChip(
                selected = state.session.material == material,
                onClick = { model.selectMaterial(material) },
                label = { Text(material.name, fontSize = 20.sp, modifier = Modifier.padding(8.dp)) },
            )
        }
    }
    Text("Remembers your last choice. Alpha test photos are kept separately when you choose the collection mode.")
    Button(onClick = model::openCamera, enabled = !state.importingPhoto, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Text("Take a station photo", fontSize = 18.sp)
    }
    OutlinedButton(onClick = { photoPicker.launch("image/*") }, enabled = !state.importingPhoto, modifier = Modifier.fillMaxWidth()) {
        Text("Choose a reference photo")
    }
    if (state.importingPhoto) CircularProgressIndicator()
    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Text("Try a label", style = MaterialTheme.typography.titleLarge)
    Text("These are synthetic examples, not readings from your photos or AI-generated names.")
    DemoSample.entries.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            row.forEach { sample ->
                OutlinedButton(
                    onClick = { model.selectDemo(sample) },
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                ) { Text(sample.displayName.replaceFirstChar { it.titlecase(Locale.ROOT) }, fontSize = 18.sp) }
            }
        }
    }
    OutlinedButton(onClick = model::openCapabilities, modifier = Modifier.fillMaxWidth()) {
        Text("Check this phone's cameras")
    }
    OutlinedButton(onClick = model::openPrinterSettings, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Text("Printer settings")
    }
    Text("Printer: ${state.printer.address} • ${state.printer.paper.title}")
    if (state.printerBusy) PrinterResult(state)
}

@Composable
private fun Notice(title: String, message: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(message)
        }
    }
}

@Composable
private fun DemoPane(label: DemoLabel, state: AppUiState, model: AppViewModel) {
    Text("Label preview", style = MaterialTheme.typography.headlineLarge)
    Notice("DEMO / NOT MEASURED", "The name and numbers are fixed examples. This preview does not describe a captured spool.")
    val rendered by produceState<Result<Bitmap>?>(null, label) {
        value = withContext(Dispatchers.Default) { runCatching { DemoLabelRenderer.render(label) } }
    }
    val result = rendered
    val bitmap = result?.getOrNull()
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Demo label: ${label.name}. ${label.uses.joinToString()}. ${label.material}. QR contains synthetic demo data.",
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth().aspectRatio(62f / 29f),
        )
    } else if (result?.isFailure == true) {
        Text("This content does not fit the provisional label layout. Nothing can be printed.", color = MaterialTheme.colorScheme.error)
    } else {
        CircularProgressIndicator()
    }
    Text(label.name.uppercase(Locale.ROOT), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
    Text(label.uses.joinToString(", "), style = MaterialTheme.typography.titleLarge)
    Text("Material: ${label.material.name}")
    Text("62 × 29 mm layout, black-only. Check physical readability and QR scanning on the first print.")
    Text("Printer: ${state.printer.address} • ${state.printer.paper.title}")
    ConfirmPrintButton(state, "Print this demo label", enabled = bitmap != null) { model.printLabel() }
    PrinterResult(state)
    OutlinedButton(onClick = model::openPrinterSettings, modifier = Modifier.fillMaxWidth()) { Text("Printer settings") }
    OutlinedButton(onClick = model::goHome, modifier = Modifier.fillMaxWidth()) { Text("Next spool / back to home") }
    var showPayload by remember(label) { mutableStateOf(false) }
    TextButton(onClick = { showPayload = !showPayload }) { Text(if (showPayload) "Hide demo QR contents" else "Inspect demo QR contents") }
    if (showPayload) SelectionContainer { Text(DemoQrCodec.encode(label), style = MaterialTheme.typography.bodySmall) }
}


@Composable
private fun CapabilitiesPane(state: AppUiState, device: String, onRefresh: () -> Unit, onBack: () -> Unit) {
    Text("Phone check", style = MaterialTheme.typography.headlineLarge)
    SelectionContainer { Text(device) }
    Text("Reported capabilities, not a calibrated capture test. Capture tries RAW + JPEG when the selected camera supports it, with an explicit JPEG fallback. Measurements still use JPEG; automatic camera controls remain enabled.")
    if (state.capabilitiesLoading) CircularProgressIndicator()
    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    if (!state.capabilitiesLoading && state.error == null && state.cameras.isEmpty()) Text("No cameras were reported. Demo mode still works.")
    state.cameras.forEach { camera ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${camera.lensFacing} camera ${camera.cameraId}", style = MaterialTheme.typography.titleLarge)
                Text("Aperture: ${camera.apertureDescription}")
                Text("Exposure lock: ${availability(camera.exposureLockAvailable)}")
                Text("White-balance lock: ${availability(camera.whiteBalanceLockAvailable)}")
                Text("RAW reported: ${if (camera.rawAvailable) "Yes" else "No"}")
                Text("JPEG sizes: ${camera.jpegSizes.take(3).joinToString { "${it.width} x ${it.height}" }.ifEmpty { "Not reported" }}")
                Text(camera.captureStrategy)
            }
        }
    }
    OutlinedButton(onClick = onRefresh, enabled = !state.capabilitiesLoading) { Text("Refresh capabilities") }
    OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Back") }
}

private fun availability(value: Boolean?): String = when (value) {
    true -> "Available"
    false -> "Unavailable"
    null -> "Not reported"
}
