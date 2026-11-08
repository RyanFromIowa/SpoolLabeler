package com.spoollabeler

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.spoollabeler.capture.CaptureFiles
import com.spoollabeler.domain.SpoolLabel
import com.spoollabeler.label.SpoolLabelRenderer
import com.spoollabeler.printer.BrotherNetworkPrinter
import com.spoollabeler.printer.BrotherRaster
import com.spoollabeler.printer.PrinterPaper
import com.spoollabeler.printer.PrinterSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { HOME, AI_SETTINGS, PRINTER }

data class AppUiState(
    val screen: Screen = Screen.HOME,
    val printer: PrinterSettings = PrinterSettings(),
    val printerBusy: Boolean = false,
    val printerMessage: String? = null,
    val printerError: Boolean = false,
    /** Increments each time AI settings is opened, so the pane can tell a fresh visit from a restore. */
    val aiSettingsEntry: Int = 0,
)

class AppViewModel(application: Application, private val savedState: SavedStateHandle) : AndroidViewModel(application) {
    private val preferences = application.getSharedPreferences("station-settings", 0)
    private val initialPrinter = PrinterSettings(
        address = preferences.getString("printer-address", "192.168.68.56") ?: "192.168.68.56",
        paper = PrinterPaper.entries.firstOrNull { it.name == preferences.getString("printer-paper", "") } ?: PrinterPaper.DK_2251,
    )
    // Only the AI settings screen is restored after Android ends the process (e.g. while you copy a key in a browser).
    private val mutableState = MutableStateFlow(AppUiState(
        screen = if (savedState.get<Boolean>(AI_OPEN) == true) Screen.AI_SETTINGS else Screen.HOME,
        printer = initialPrinter,
        aiSettingsEntry = savedState.get<Int>(AI_ENTRY) ?: 0,
    ))
    val state = mutableState.asStateFlow()

    init {
        CaptureFiles.clear(application.cacheDir)
    }

    fun openPrinterSettings() {
        mutableState.update { it.copy(screen = Screen.PRINTER) }
    }

    fun openAiSettings() {
        val entry = mutableState.value.aiSettingsEntry + 1
        savedState[AI_OPEN] = true
        savedState[AI_ENTRY] = entry
        mutableState.update { it.copy(screen = Screen.AI_SETTINGS, aiSettingsEntry = entry) }
    }

    fun goHome() {
        savedState[AI_OPEN] = false
        mutableState.update { it.copy(screen = Screen.HOME) }
    }

    fun updatePrinterAddress(address: String) {
        if (mutableState.value.printerBusy) return
        preferences.edit().putString("printer-address", address).apply()
        mutableState.update { it.copy(printer = it.printer.copy(address = address), printerMessage = null, printerError = false) }
    }

    fun updatePrinterPaper(paper: PrinterPaper) {
        if (mutableState.value.printerBusy) return
        preferences.edit().putString("printer-paper", paper.name).apply()
        mutableState.update { it.copy(printer = it.printer.copy(paper = paper), printerMessage = null, printerError = false) }
    }

    fun clearPrinterResult() {
        if (!mutableState.value.printerBusy) mutableState.update { it.copy(printerMessage = null, printerError = false) }
    }

    fun testPrinterConnection() = printerOperation { settings ->
        BrotherNetworkPrinter().testConnection(settings)
    }

    fun printSpoolLabel(label: SpoolLabel) = printerOperation { settings ->
        settings.validatedAddress()
        val bitmap = SpoolLabelRenderer.render(label)
        val pixels = try {
            IntArray(BrotherRaster.PRINT_WIDTH * BrotherRaster.PRINT_HEIGHT).also { buffer ->
                bitmap.getPixels(buffer, 0, BrotherRaster.PRINT_WIDTH,
                    (bitmap.width - BrotherRaster.PRINT_WIDTH) / 2,
                    (bitmap.height - BrotherRaster.PRINT_HEIGHT) / 2,
                    BrotherRaster.PRINT_WIDTH, BrotherRaster.PRINT_HEIGHT)
            }
        } finally { bitmap.recycle() }
        BrotherNetworkPrinter().print(settings, pixels)
    }

    private fun printerOperation(operation: (PrinterSettings) -> String) {
        if (mutableState.value.printerBusy) return
        val settings = mutableState.value.printer
        mutableState.update { it.copy(printerBusy = true, printerMessage = null, printerError = false) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { operation(settings) } }
            mutableState.update { it.copy(
                printerBusy = false,
                printerMessage = result.getOrElse { failure ->
                    failure.message ?: "Printer operation failed. Check power, address and the phone’s Wi-Fi connection."
                },
                printerError = result.isFailure,
            ) }
        }
    }

    private companion object {
        const val AI_OPEN = "ai-settings-open"
        const val AI_ENTRY = "ai-settings-entry"
    }
}
