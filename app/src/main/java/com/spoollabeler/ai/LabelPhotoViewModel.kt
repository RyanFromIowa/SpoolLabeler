package com.spoollabeler.ai

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.spoollabeler.capture.CaptureFiles
import com.spoollabeler.domain.LabelPhotoDraft
import com.spoollabeler.domain.SpoolLabel
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LabelPhotoState(
    val photo: File? = null,
    val capturing: Boolean = true,
    val config: AiConfiguration = AiConfiguration(),
    val editing: Boolean = false,
    val busy: Boolean = false,
    val draft: LabelPhotoDraft? = null,
    val preview: SpoolLabel? = null,
    val error: String? = null,
)

class LabelPhotoViewModel(application: Application) : AndroidViewModel(application) {
    private val settings = AiSettingsStore(application)
    private val mutableState = MutableStateFlow(LabelPhotoState(config = settings.active()))
    val state = mutableState.asStateFlow()
    private var generation = 0

    init {
        application.cacheDir.listFiles()?.filter { it.name.startsWith("label-photo-") && it.isFile }?.forEach(File::delete)
    }

    fun reloadSettings() {
        val config = settings.active()
        if (config != mutableState.value.config) reset()
    }

    fun openCamera() {
        if (mutableState.value.busy) return
        mutableState.update { it.copy(capturing = true, error = null) }
    }

    fun cancelCamera() { mutableState.update { it.copy(capturing = false) } }

    fun acceptPhoto(file: File) {
        if (!mutableState.value.capturing || mutableState.value.busy) {
            CaptureFiles.delete(file)
            return
        }
        val destination = runCatching { File.createTempFile("label-photo-", ".jpg", getApplication<Application>().cacheDir) }.getOrElse {
            CaptureFiles.delete(file)
            mutableState.update { it.copy(capturing = false, error = "Could not save the photo. Check free storage and retake it.") }
            return
        }
        try {
            file.copyTo(destination, overwrite = true)
            reset()
            mutableState.update { it.copy(photo = destination, capturing = false) }
        } catch (failure: Exception) {
            destination.delete()
            mutableState.update { it.copy(capturing = false, error = "Could not keep the label photo. Retake it.") }
        } finally {
            CaptureFiles.delete(file)
        }
        if (mutableState.value.photo == destination) readLabel()
    }

    fun importPhoto(uri: Uri) {
        if (mutableState.value.busy) return
        val request = ++generation
        mutableState.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            var pending: File? = null
            var adopted = false
            try {
                val file = withContext(Dispatchers.IO) {
                    val target = File.createTempFile("label-photo-", ".jpg", getApplication<Application>().cacheDir)
                    pending = target
                    requireNotNull(getApplication<Application>().contentResolver.openInputStream(uri)) { "Could not open the photo." }.use { input ->
                        target.outputStream().use { output ->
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
                    LabelPhotoImages.decode(target).recycle()
                    target
                }
                if (request != generation) return@launch
                mutableState.value.photo?.delete()
                mutableState.value = LabelPhotoState(photo = file, capturing = false, config = settings.active())
                adopted = true
                readLabel()
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                if (request == generation) mutableState.update { it.copy(busy = false, error = failure.message ?: "Could not open this photo. Choose another.") }
            } finally {
                if (!adopted) pending?.delete()
            }
        }
    }

    fun readLabel() {
        val photo = mutableState.value.photo ?: return
        if (mutableState.value.busy) return
        val config = settings.active()
        if (config.service == AiService.OFF) {
            mutableState.update { it.copy(draft = LabelPhotoDraft(), editing = true, config = config, error = null) }
            return
        }
        val request = ++generation
        mutableState.update { it.copy(busy = true, preview = null, draft = null, editing = false, config = config, error = null) }
        viewModelScope.launch {
            try {
                val draft = withContext(Dispatchers.IO) {
                    val key = settings.key(config)
                    config.requestUrl()
                    config.validateKey(key)
                    LabelPhotoClient(config, key).read(LabelPhotoImages.prepare(photo))
                }
                if (request == generation) {
                    val label = runCatching { draft.toLabel() }
                    mutableState.update { it.copy(busy = false, draft = draft, preview = label.getOrNull(), editing = label.isFailure,
                        error = if (label.isFailure) "Some label text was missing or unreadable. Fill in the missing details below." else null) }
                }
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                if (request == generation) mutableState.update { it.copy(busy = false, draft = LabelPhotoDraft(),
                    error = "Could not read the label: " + (failure.message ?: "check Wi-Fi and AI settings") + ". Nothing was printed.") }
            }
        }
    }

    /** Opens the edit form with blank fields. Sends nothing and needs no photo. */
    fun enterManually() {
        if (mutableState.value.busy) return
        generation += 1
        mutableState.value.photo?.delete()
        mutableState.value = LabelPhotoState(capturing = false, config = settings.active(), editing = true, draft = LabelPhotoDraft())
    }

    fun beginEditing() {
        if (mutableState.value.busy) return
        mutableState.update { it.copy(editing = true, draft = it.draft ?: LabelPhotoDraft()) }
    }

    fun finishEditing() {
        val result = runCatching { requireNotNull(mutableState.value.draft).toLabel() }
        mutableState.update { it.copy(preview = result.getOrNull(), editing = result.isFailure, error = result.exceptionOrNull()?.message) }
    }

    fun edit(draft: LabelPhotoDraft) {
        if (mutableState.value.busy) return
        val label = runCatching { draft.toLabel() }
        mutableState.update { it.copy(draft = draft, preview = label.getOrNull(), error = null) }
    }

    fun reset() {
        generation += 1
        mutableState.value.photo?.delete()
        mutableState.value = LabelPhotoState(config = settings.active())
    }

    override fun onCleared() {
        generation += 1
        mutableState.value.photo?.delete()
        super.onCleared()
    }
}
