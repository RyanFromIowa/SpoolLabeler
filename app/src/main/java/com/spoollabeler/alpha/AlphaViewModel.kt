package com.spoollabeler.alpha

import android.app.Application
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.spoollabeler.capture.CaptureFiles
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PendingAlphaCapture(val sampleId: String, val role: AlphaRole, val file: File, val camera: String)

data class AlphaUiState(
    val samples: List<AlphaSample> = emptyList(),
    val selectedId: String? = null,
    val captureRole: AlphaRole? = null,
    val pending: PendingAlphaCapture? = null,
    val busy: Boolean = false,
    val busyText: String = "",
    val loaded: Boolean = false,
    val error: String? = null,
    val message: String? = null,
) {
    val selected: AlphaSample? get() = samples.firstOrNull { it.id == selectedId }
}

class AlphaViewModel(application: Application) : AndroidViewModel(application) {
    private val store = AlphaStore(File(application.filesDir, "alpha-test/samples"))
    private val mutableState = MutableStateFlow(AlphaUiState())
    val state = mutableState.asStateFlow()
    private val device = "${Build.MANUFACTURER} ${Build.MODEL}; Android ${Build.VERSION.RELEASE}; API ${Build.VERSION.SDK_INT}"
    @Suppress("DEPRECATION")
    private val appVersion = application.packageManager.getPackageInfo(application.packageName, 0).versionName ?: "unknown"
    private var cameraDetails = "Camera details unavailable; see original EXIF/DNG metadata"

    init { reload() }

    fun reload() = work("Loading saved pairs...") {
        val samples = withContext(Dispatchers.IO) { store.samples() }
        mutableState.update { it.copy(samples = samples, loaded = true) }
    }

    fun start() = work("Starting sample...") {
        val sample = withContext(Dispatchers.IO) { store.start(device, appVersion) }
        val samples = withContext(Dispatchers.IO) { store.samples() }
        mutableState.update { it.copy(samples = samples, selectedId = sample.id, message = null) }
    }

    fun select(id: String) {
        if (!mutableState.value.busy && mutableState.value.samples.any { it.id == id }) {
            mutableState.update { it.copy(selectedId = id, message = null, error = null) }
        }
    }

    fun capture(role: AlphaRole) {
        val current = mutableState.value
        val sample = current.selected ?: return
        if (current.busy || current.pending != null || sample.saved) return
        if (role == AlphaRole.STATION && sample.photos[AlphaRole.LABEL]?.approved != true) return
        cameraDetails = "Camera details unavailable; see original EXIF/DNG metadata"
        mutableState.update { it.copy(captureRole = role, error = null, message = null) }
    }

    fun cameraDetails(details: String) { cameraDetails = details }

    fun acceptCapture(file: File, id: String, role: AlphaRole) {
        val current = mutableState.value
        if (current.busy || current.selectedId != id || current.captureRole != role) {
            CaptureFiles.delete(file)
            return
        }
        mutableState.update { it.copy(captureRole = null, pending = PendingAlphaCapture(id, role, file, cameraDetails)) }
        retryCaptureSave()
    }

    fun retryCaptureSave() = work("Saving original photo...") {
        val pending = mutableState.value.pending ?: return@work
        val samples = withContext(Dispatchers.IO) {
            store.attach(pending.sampleId, pending.role, pending.file, pending.camera)
            CaptureFiles.delete(pending.file)
            store.samples()
        }
        mutableState.update { it.copy(samples = samples, pending = null) }
    }

    fun discardUnsavedCapture() {
        if (mutableState.value.busy) return
        mutableState.value.pending?.file?.let(CaptureFiles::delete)
        mutableState.update { it.copy(pending = null, error = null) }
    }

    fun approve(role: AlphaRole) = work("Keeping photo...") {
        val id = mutableState.value.selectedId ?: return@work
        val samples = withContext(Dispatchers.IO) { store.approve(id, role); store.samples() }
        mutableState.update { it.copy(samples = samples) }
    }

    fun savePair() = work("Saving pair...") {
        val id = mutableState.value.selectedId ?: return@work
        val saved = withContext(Dispatchers.IO) { store.complete(id) }
        val samples = withContext(Dispatchers.IO) { store.samples() }
        mutableState.update { it.copy(samples = samples, selectedId = null, message = saved.title + " saved. Ready for the next spool.") }
    }

    fun discardDraft() = work("Discarding unfinished pair...") {
        val id = mutableState.value.selectedId ?: return@work
        val samples = withContext(Dispatchers.IO) { store.discardDraft(id); store.samples() }
        mutableState.update { it.copy(samples = samples, selectedId = null) }
    }

    fun export(uri: Uri) = work("Exporting originals; keep the app open...") {
        val count = withContext(Dispatchers.IO) {
            val resolver = getApplication<Application>().contentResolver
            requireNotNull(resolver.openOutputStream(uri, "wt")) { "Could not open the export destination." }.use { store.export(it) }
        }
        mutableState.update { it.copy(message = "Export complete: " + count + " sample(s), including any unfinished pair. Originals remain in this app.") }
    }

    fun back(): Boolean {
        val current = mutableState.value
        if (current.busy) return false
        if (current.captureRole != null) {
            mutableState.update { it.copy(captureRole = null) }
        } else if (current.pending != null) {
            mutableState.update { it.copy(error = "This photo has not been saved. Retry saving, or explicitly discard this photo before leaving.") }
        } else if (current.selectedId != null) {
            mutableState.update { it.copy(selectedId = null, error = null) }
        } else return true
        return false
    }

    private fun work(title: String, operation: suspend () -> Unit) {
        if (mutableState.value.busy) return
        mutableState.update { it.copy(busy = true, busyText = title, error = null) }
        viewModelScope.launch {
            try {
                operation()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                mutableState.update { it.copy(error = "Could not finish: " + (failure.message ?: "check storage and try again") + ". Your existing saved pairs have not been intentionally removed.") }
            } finally {
                mutableState.update { it.copy(busy = false, busyText = "") }
            }
        }
    }
}

