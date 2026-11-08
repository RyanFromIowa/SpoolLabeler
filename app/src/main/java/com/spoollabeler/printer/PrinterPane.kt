package com.spoollabeler.printer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
    Text("One fixed 62 × 29 mm layout for both rolls. Confirm the selected roll is physically loaded before printing.")
    OutlinedButton(
        onClick = model::testPrinterConnection,
        enabled = !state.printerBusy && addressError == null,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) { Text("Test connection (no printing)") }
    PrinterResult(state)
    OutlinedButton(onClick = model::goHome, modifier = Modifier.fillMaxWidth()) { Text("Back") }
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
