package com.spoollabeler

import android.app.Application
import android.os.Build
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.spoollabeler.capture.CameraCapabilities
import com.spoollabeler.capture.CameraCapabilityReader
import com.spoollabeler.capture.CaptureFiles
import com.spoollabeler.domain.DemoSample
import com.spoollabeler.domain.DemoSession
import com.spoollabeler.domain.Material
import com.spoollabeler.label.DemoLabelRenderer
import com.spoollabeler.label.SpoolLabelRenderer
import com.spoollabeler.domain.SpoolLabel
import com.spoollabeler.measurement.ColorMeasurement
import com.spoollabeler.measurement.ImagePoint
import com.spoollabeler.measurement.MeasurementEngine
import com.spoollabeler.measurement.PhotoRegions
import com.spoollabeler.measurement.PixelImage
import com.spoollabeler.measurement.RegionDetection
import com.spoollabeler.measurement.RegionDetector
import com.spoollabeler.measurement.SampleBox
import com.spoollabeler.printer.BrotherNetworkPrinter
import com.spoollabeler.printer.BrotherRaster
import com.spoollabeler.printer.PrinterPaper
import com.spoollabeler.printer.PrinterSettings
import java.io.File
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { HOME, CAMERA, PHOTO, DEMO, CAPABILITIES, PRINTER, ALPHA, DEVELOPMENT, AI_SETTINGS }

data class AppUiState(
    val screen: Screen = Screen.HOME,
    val session: DemoSession = DemoSession(),
    val photo: File? = null,
    val cameras: List<CameraCapabilities> = emptyList(),
    val capabilitiesLoading: Boolean = false,
    val error: String? = null,
    val printer: PrinterSettings = PrinterSettings(),
    val printerBusy: Boolean = false,
    val printerMessage: String? = null,
    val printerError: Boolean = false,
    val importingPhoto: Boolean = false,
    val measurementPoints: List<ImagePoint> = emptyList(),
    val measurement: ColorMeasurement? = null,
    val measurementBusy: Boolean = false,
    val measurementError: String? = null,
    val detectionBusy: Boolean = false,
    val detectionAttempted: Boolean = false,
    val detection: RegionDetection? = null,
    val detectionMessage: String? = null,
    /** Increments each time AI settings is opened, so the pane can tell a fresh visit from a restore. */
    val aiSettingsEntry: Int = 0,
)

class AppViewModel(application: Application, private val savedState: SavedStateHandle) : AndroidViewModel(application) {
    private val preferences = application.getSharedPreferences("station-settings", 0)
    private val initialMaterial = Material.entries.firstOrNull {
        it.name == preferences.getString("material", Material.PLA.name)
    } ?: Material.PLA
    private val initialPrinter = PrinterSettings(
        address = preferences.getString("printer-address", "192.168.68.56") ?: "192.168.68.56",
        paper = PrinterPaper.entries.firstOrNull { it.name == preferences.getString("printer-paper", "") } ?: PrinterPaper.DK_2251,
    )
    // Only the AI settings screen is restored after Android ends the process (e.g. while you copy a key in a browser).
    private val mutableState = MutableStateFlow(AppUiState(
        screen = if (savedState.get<Boolean>(AI_OPEN) == true) Screen.AI_SETTINGS else Screen.HOME,
        session = DemoSession(initialMaterial),
        printer = initialPrinter,
        aiSettingsEntry = savedState.get<Int>(AI_ENTRY) ?: 0,
    ))
    val state = mutableState.asStateFlow()
    val deviceDescription = "${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
    private var capabilityRequest = 0
    private var measurementRequest = 0
    private var importRequest = 0
    private var detectionRequest = 0
    private var detectionJob: Job? = null

    init {
        clearCaptureFiles()
    }

    fun selectMaterial(material: Material) {
        preferences.edit().putString("material", material.name).apply()
        mutableState.update { it.copy(session = it.session.selectMaterial(material)) }
    }

    fun selectDemo(sample: DemoSample) {
        mutableState.update {
            it.copy(screen = Screen.DEMO, session = it.session.selectSample(sample, Instant.now()), error = null)
        }
    }

    fun simulatePrint() {
        mutableState.update { it.copy(session = it.session.simulatePrint()) }
    }

    fun openPrinterSettings() {
        mutableState.update { it.copy(screen = Screen.PRINTER) }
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

    fun testPrinterConnection() = printerOperation { settings ->
        BrotherNetworkPrinter().testConnection(settings)
    }

    fun printLabel(test: Boolean = false) {
        val label = if (test) DemoSample.GREEN.label(mutableState.value.session.material, Instant.now())
            else mutableState.value.session.preview ?: return
        printerOperation { settings ->
            settings.validatedAddress()
            val bitmap = DemoLabelRenderer.render(label)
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

    fun openAiSettings() {
        val entry = mutableState.value.aiSettingsEntry + 1
        savedState[AI_OPEN] = true
        savedState[AI_ENTRY] = entry
        mutableState.update { it.copy(screen = Screen.AI_SETTINGS, aiSettingsEntry = entry) }
    }

    fun clearPrinterResult() {
        if (!mutableState.value.printerBusy) mutableState.update { it.copy(printerMessage = null, printerError = false) }
    }

    fun openDevelopmentTools() {
        mutableState.update { it.copy(screen = Screen.DEVELOPMENT) }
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

    fun openCamera() {
        resetMeasurement()
        importRequest += 1
        deleteCurrentPhoto()
        mutableState.update { it.copy(screen = Screen.CAMERA, photo = null, error = null, importingPhoto = false, detectionAttempted = false) }
    }

    fun openAlphaCollection() {
        goHome()
        mutableState.update { it.copy(screen = Screen.ALPHA) }
    }

    fun acceptPhoto(file: File) {
        if (mutableState.value.screen != Screen.CAMERA) {
            CaptureFiles.delete(file)
            return
        }
        mutableState.update { it.copy(screen = Screen.PHOTO, photo = file, error = null, detectionAttempted = false) }
    }

    fun importPhoto(uri: Uri) {
        val request = ++importRequest
        resetMeasurement()
        mutableState.update { it.copy(importingPhoto = true, error = null) }
        viewModelScope.launch {
            var pendingFile: File? = null
            var adopted = false
            try {
                val result = withContext(Dispatchers.IO) { runCatching {
                    val file = File.createTempFile("spool-capture-", ".jpg", getApplication<Application>().cacheDir)
                    pendingFile = file
                    val resolver = getApplication<Application>().contentResolver
                    requireNotNull(resolver.openInputStream(uri)) { "Could not open the selected photo." }.use { input ->
                        file.outputStream().use { output ->
                            val buffer = ByteArray(8192)
                            var total = 0L
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                total += count
                                require(total <= 25_000_000) { "Choose a photo smaller than 25 MB." }
                                output.write(buffer, 0, count)
                            }
                        }
                    }
                    file
                } }
                if (request != importRequest || mutableState.value.screen !in setOf(Screen.HOME, Screen.DEVELOPMENT)) {
                    return@launch
                }
                mutableState.update { it.copy(
                    importingPhoto = false,
                    screen = if (result.isSuccess) Screen.PHOTO else Screen.HOME,
                    photo = result.getOrNull(),
                    detectionAttempted = false,
                    error = result.exceptionOrNull()?.message,
                ) }
                adopted = result.isSuccess
            } finally {
                if (!adopted) pendingFile?.delete()
                if (request == importRequest) mutableState.update { it.copy(importingPhoto = false) }
            }
        }
    }

    fun detectPhoto(image: PixelImage, photoPath: String, force: Boolean = false) {
        val current = mutableState.value
        if (current.screen != Screen.PHOTO || current.photo?.absolutePath != photoPath || current.measurementBusy) return
        if (!force && (current.detectionAttempted || current.measurementPoints.isNotEmpty())) return
        cancelDetection()
        invalidateMeasurement()
        val request = detectionRequest
        mutableState.update { it.copy(detectionBusy = true, detectionAttempted = true, detection = null, detectionMessage = "Looking for the card grid and filament wrap…", measurementPoints = emptyList()) }
        detectionJob = viewModelScope.launch {
            val result = try {
                withContext(Dispatchers.Default) {
                    val context = coroutineContext
                    Result.success(RegionDetector.detect(image) { context.ensureActive() })
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Result.failure(failure)
            }
            if (request != detectionRequest || mutableState.value.screen != Screen.PHOTO || mutableState.value.photo?.absolutePath != photoPath) return@launch
            val detection = result.getOrNull()
            mutableState.update { it.copy(
                detectionBusy = false, detection = detection, measurementPoints = detection?.points.orEmpty(),
                detectionMessage = detection?.message ?: "Automatic selection could not finish. Use the editor to mark regions manually.",
            ) }
            if (detection?.complete == true) measurePhoto(image, photoPath)
        }
    }

    private fun cancelDetection() {
        detectionRequest += 1
        detectionJob?.cancel()
        detectionJob = null
    }

    private fun prepareRegionEdit() {
        cancelDetection()
        invalidateMeasurement()
        mutableState.update { it.copy(detectionBusy = false, detectionAttempted = true, detection = null, detectionMessage = "Manual regions. Inspect the outlines and calculate when ready.") }
    }

    fun markMeasurementPoint(point: ImagePoint) {
        if (mutableState.value.screen != Screen.PHOTO || mutableState.value.measurementBusy || mutableState.value.detectionBusy || mutableState.value.measurementPoints.size >= 6) return
        prepareRegionEdit()
        mutableState.update { it.copy(measurementPoints = it.measurementPoints + point) }
    }

    fun updateMeasurementPoint(index: Int, point: ImagePoint) {
        val current = mutableState.value
        if (current.screen != Screen.PHOTO || current.measurementBusy || current.detectionBusy || index !in current.measurementPoints.indices) return
        if (current.measurementPoints[index] == point) return
        prepareRegionEdit()
        mutableState.update { it.copy(measurementPoints = it.measurementPoints.mapIndexed { position, existing ->
            if (position == index) point else existing
        }) }
    }

    fun undoMeasurementPoint() {
        prepareRegionEdit()
        mutableState.update { it.copy(measurementPoints = it.measurementPoints.dropLast(1)) }
    }

    fun resetMeasurement() {
        prepareRegionEdit()
        mutableState.update { it.copy(measurementPoints = emptyList()) }
    }

    private fun invalidateMeasurement() {
        measurementRequest += 1
        mutableState.update { it.copy(measurement = null, measurementBusy = false, measurementError = null) }
    }

    fun measurePhoto(image: PixelImage, photoPath: String) {
        val current = mutableState.value
        if (current.measurementBusy || current.detectionBusy || current.photo?.absolutePath != photoPath || current.measurementPoints.size != 6 || current.screen != Screen.PHOTO) return
        val points = current.measurementPoints
        val request = ++measurementRequest
        mutableState.update { it.copy(measurementBusy = true, measurement = null, measurementError = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) { runCatching {
                MeasurementEngine.measure(image, PhotoRegions(points.take(4), SampleBox(points[4], points[5])))
            } }
            if (request != measurementRequest || mutableState.value.photo?.absolutePath != photoPath || mutableState.value.screen != Screen.PHOTO) return@launch
            mutableState.update { it.copy(
                measurementBusy = false,
                measurement = result.getOrNull(),
                measurementError = result.exceptionOrNull()?.message ?: if (result.isFailure) "Could not calculate this sample." else null,
            ) }
        }
    }

    fun goHome() {
        savedState[AI_OPEN] = false
        capabilityRequest += 1
        importRequest += 1
        resetMeasurement()
        deleteCurrentPhoto()
        mutableState.update {
            it.copy(screen = Screen.HOME, photo = null, session = it.session.nextSpool(), error = null, importingPhoto = false, detectionAttempted = false, detectionMessage = null)
        }
    }

    fun openCapabilities() {
        val request = ++capabilityRequest
        mutableState.update { it.copy(screen = Screen.CAPABILITIES, capabilitiesLoading = true, error = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { CameraCapabilityReader(getApplication()).read() }
            }
            if (request != capabilityRequest || mutableState.value.screen != Screen.CAPABILITIES) return@launch
            mutableState.update {
                it.copy(
                    capabilitiesLoading = false,
                    cameras = result.getOrDefault(emptyList()),
                    error = if (result.isFailure) "Camera information is unavailable. Demo mode still works." else null,
                )
            }
        }
    }

    private fun deleteCurrentPhoto() {
        mutableState.value.photo?.let(CaptureFiles::delete)
    }

    private fun clearCaptureFiles() {
        CaptureFiles.clear(getApplication<Application>().cacheDir)
    }

    override fun onCleared() {
        deleteCurrentPhoto()
        super.onCleared()
    }

    private companion object {
        const val AI_OPEN = "ai-settings-open"
        const val AI_ENTRY = "ai-settings-entry"
    }
}
