package com.spoollabeler.ai

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun AiSettingsPane(entry: Int, onBack: () -> Unit, model: AiSettingsViewModel = viewModel()) {
    // Start from the saved settings on a new visit; keep unsaved edits if Android recreated the app meanwhile
    // (for example while you copy an API key from a browser).
    model.enter(entry)
    val state by model.state.collectAsStateWithLifecycle()
    val config = state.config
    var serviceMenu by remember { mutableStateOf(false) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    var key by rememberSaveable(config.service) { mutableStateOf("") }
    var tokenText by rememberSaveable(config.service) { mutableStateOf(config.maxTokens.toString()) }
    Text("AI settings", style = MaterialTheme.typography.headlineLarge)
    Text("Service that reads your label photos. Each one remembers its own settings.")
    Box {
        OutlinedButton(onClick = { serviceMenu = true }, enabled = !state.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(config.service.title) }
        DropdownMenu(expanded = serviceMenu, onDismissRequest = { serviceMenu = false }) {
            AiService.entries.forEach { service -> DropdownMenuItem(text = { Text(service.title) }, onClick = { model.select(service); serviceMenu = false }) }
        }
    }
    val isCloud = config.service == AiService.CLAUDE || config.service == AiService.OPENAI
    if (config.service != AiService.OFF) {
        // Primary fields, in the order a person fills them in: server (only where it can't be guessed), model, key.
        if (!isCloud) {
            OutlinedTextField(config.endpoint, { model.edit(config.copy(endpoint = it)) }, label = { Text("Server URL") }, supportingText = { Text("Example: http://192.168.1.20:1234 (private network) or https://… ") }, singleLine = true, enabled = !state.busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth())
        }
        OutlinedTextField(config.model, { model.edit(config.copy(model = it)) }, label = { Text("Model ID") }, supportingText = { Text("Exact ID of a model that can read images.") }, singleLine = true, enabled = !state.busy, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(key, { key = it }, label = { Text(if (state.hasKey) "Replace saved API key (optional)" else if (config.service == AiService.LOCAL) "API key (usually not needed)" else "API key") }, supportingText = { Text(if (state.hasKey) "A key is saved. Leave blank to keep it." else if (isCloud) "Required. Stored encrypted on this phone." else "Only if your server needs one. Keys need HTTPS.") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), enabled = !state.busy, modifier = Modifier.fillMaxWidth())
        if (state.hasKey) TextButton(onClick = { model.forgetKey(); key = "" }, enabled = !state.busy) { Text("Forget saved key") }
        OutlinedButton(onClick = { model.test(config, key) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Test connection (text only, no photo)") }

        TextButton(onClick = { advanced = !advanced }, modifier = Modifier.fillMaxWidth()) { Text(if (advanced) "Advanced settings: shown (tap to hide)" else "Advanced settings: hidden (tap to show)") }
        if (advanced) {
            if (isCloud) {
                OutlinedTextField(config.endpoint, { model.edit(config.copy(endpoint = it)) }, label = { Text("Endpoint URL") }, singleLine = true, enabled = !state.busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth())
            }
            val formats = when (config.service) {
                AiService.CLAUDE -> listOf(AiApiFormat.ANTHROPIC)
                AiService.OPENAI -> listOf(AiApiFormat.OPENAI_RESPONSES, AiApiFormat.OPENAI_CHAT)
                else -> AiApiFormat.entries.toList()
            }
            if (formats.size > 1) {
                Text("Request format", style = MaterialTheme.typography.titleMedium)
                formats.forEach { format ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = config.format == format, enabled = !state.busy, onClick = {
                            val oldRoute = AiApiFormat.entries.firstOrNull { config.endpoint.trimEnd('/').endsWith(it.route) }?.route
                            val base = if (oldRoute == null) config.endpoint else config.endpoint.trimEnd('/').removeSuffix(oldRoute)
                            model.edit(config.copy(format = format, endpoint = if (oldRoute == null) base else base + format.route))
                        })
                        Text(format.title)
                    }
                }
            }
            if (config.format == AiApiFormat.ANTHROPIC) OutlinedTextField(config.anthropicVersion, { model.edit(config.copy(anthropicVersion = it)) }, label = { Text("Anthropic API version") }, singleLine = true, enabled = !state.busy, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(tokenText, { tokenText = it; model.edit(config.copy(maxTokens = it.toIntOrNull() ?: 0)) }, label = { Text("Maximum response tokens") }, supportingText = { Text("Raise for models that spend tokens on reasoning.") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), enabled = !state.busy, modifier = Modifier.fillMaxWidth())
        }
    }
    if (state.busy) CircularProgressIndicator()
    state.message?.let { Text(it) }
    state.error?.let { Text("Error: $it", color = MaterialTheme.colorScheme.error) }
    Text(if (config.service == AiService.OFF) "No AI requests. Capture a label and enter its details manually." else "Taking or choosing a photo sends it to this service automatically. Opening the camera or settings sends nothing, and printing always needs your Print label tap. The connection test may incur a small charge and does not prove the model can read images.", style = MaterialTheme.typography.bodySmall)
    Button(onClick = { if (model.save(config, key)) { key = ""; onBack() } }, enabled = !state.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Save and return to camera") }
    TextButton(onClick = onBack, enabled = !state.busy) { Text("Cancel") }
}
