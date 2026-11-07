package com.spoollabeler.printer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.spoollabeler.AppUiState
import com.spoollabeler.AppViewModel

@Composable
fun PrinterPane(state: AppUiState, model: AppViewModel) {
    Text("Printer settings", style = MaterialTheme.typography.headlineLarge)
    Text("Brother QL-810W • Wi-Fi • TCP port 9100")
    val addressError = runCatching { state.printer.validatedAddress() }.exceptionOrNull()?.message
    OutlinedTextField(
        value = state.printer.address,
        onValueChange = model::updatePrinterAddress,
        label = { Text("Printer IP address") },
        singleLine = true,
        enabled = !state.printerBusy,
        isError = addressError != null,
        supportingText = { Text(addressError ?: "Saved automatically on this phone.") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
    Text("Paper type", style = MaterialTheme.typography.titleLarge)
    PrinterPaper.entries.forEach { paper ->
        FilterChip(
            selected = state.printer.paper == paper,
            onClick = { model.updatePrinterPaper(paper) },
            enabled = !state.printerBusy,
            label = { Text(paper.title, modifier = Modifier.padding(vertical = 8.dp)) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    Text(state.printer.paper.description)
    Text("One fixed 62 × 29 mm layout for both rolls. No label designer. Confirm the selected roll is physically loaded before printing.")
    OutlinedButton(
        onClick = model::testPrinterConnection,
        enabled = !state.printerBusy && addressError == null,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) { Text("Test connection (no printing)") }
    ConfirmPrintButton(state, "Print one test label", enabled = addressError == null) { model.printLabel(test = true) }
    Text("The test label says GREEN and DEMO / NOT MEASURED, with synthetic QR data. It is not a color reading of your filament.")
    PrinterResult(state)
    OutlinedButton(onClick = model::goHome, modifier = Modifier.fillMaxWidth()) { Text("Back to home") }
}

@Composable
fun PrinterResult(state: AppUiState) {
    if (state.printerBusy) {
        CircularProgressIndicator()
        Text("Contacting ${state.printer.address}… Please wait. No automatic print retries.")
    }
    state.printerMessage?.let { message ->
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (state.printerError) "Printer action needs attention" else "Printer result", style = MaterialTheme.typography.titleMedium)
                Text(message)
            }
        }
    }
}

@Composable
fun ConfirmPrintButton(state: AppUiState, title: String, enabled: Boolean = true, onPrint: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    Button(
        onClick = { confirming = true },
        enabled = enabled && !state.printerBusy && runCatching { state.printer.validatedAddress() }.isSuccess,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) { Text(title) }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Print one physical label?") },
            text = { Text("QL-810W at ${state.printer.address}\n${state.printer.paper.title}\n${state.printer.paper.description}\n\nCheck the loaded roll. This uses paper and operates the cutter. If status is unavailable, the app cannot verify the roll or confirm completion. Check for an existing label before retrying.") },
            confirmButton = {
                TextButton(onClick = { confirming = false; onPrint() }, enabled = !state.printerBusy) { Text("Print one label") }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } },
        )
    }
}
