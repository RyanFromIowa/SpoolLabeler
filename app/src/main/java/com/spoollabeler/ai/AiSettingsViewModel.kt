package com.spoollabeler.ai

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AiSettingsState(
    val config: AiConfiguration,
    val hasKey: Boolean = false,
    val busy: Boolean = false,
    val message: String? = null,
    val error: String? = null,
)

class AiSettingsViewModel(application: Application, private val savedState: SavedStateHandle) : AndroidViewModel(application) {
    private val store = AiSettingsStore(application)
    private val mutableState = MutableStateFlow(restoreDraft().let { AiSettingsState(it, store.hasKey(it)) })
    val state = mutableState.asStateFlow()

    /**
     * Called whenever the settings pane is shown. A new visit (counter changed) starts from the saved settings;
     * a restore after the app was recreated or restarted keeps your unsaved edits.
     */
    fun enter(entry: Int) {
        if (mutableState.value.busy) return
        if (savedState.get<Int>(ENTRY) == entry && savedState.contains(DRAFT_SERVICE)) return
        savedState[ENTRY] = entry
        val config = store.active()
        mutableState.value = AiSettingsState(config, store.hasKey(config))
        saveDraft(config)
    }

    fun select(service: AiService) {
        if (mutableState.value.busy) return
        val config = store.load(service)
        mutableState.value = AiSettingsState(config, store.hasKey(config))
        saveDraft(config)
    }

    fun edit(config: AiConfiguration) {
        if (mutableState.value.busy) return
        saveDraft(config)
        mutableState.update { it.copy(config = config, hasKey = store.hasKey(config), message = null, error = null) }
    }

    private fun saveDraft(config: AiConfiguration) {
        savedState[DRAFT_SERVICE] = config.service.name
        savedState[DRAFT_ENDPOINT] = config.endpoint
        savedState[DRAFT_MODEL] = config.model
        savedState[DRAFT_FORMAT] = config.format.name
        savedState[DRAFT_VERSION] = config.anthropicVersion
        savedState[DRAFT_TOKENS] = config.maxTokens
    }

    private fun restoreDraft(): AiConfiguration {
        val service = AiService.entries.firstOrNull { it.name == savedState.get<String>(DRAFT_SERVICE) } ?: return store.active()
        val format = AiApiFormat.entries.firstOrNull { it.name == savedState.get<String>(DRAFT_FORMAT) } ?: return store.active()
        return AiConfiguration(
            service = service,
            endpoint = savedState.get<String>(DRAFT_ENDPOINT) ?: return store.active(),
            model = savedState.get<String>(DRAFT_MODEL) ?: return store.active(),
            format = format,
            anthropicVersion = savedState.get<String>(DRAFT_VERSION) ?: return store.active(),
            maxTokens = savedState.get<Int>(DRAFT_TOKENS) ?: return store.active(),
        )
    }

    private fun clearDraft() {
        listOf(DRAFT_SERVICE, DRAFT_ENDPOINT, DRAFT_MODEL, DRAFT_FORMAT, DRAFT_VERSION, DRAFT_TOKENS).forEach { savedState.remove<Any>(it) }
    }

    fun save(config: AiConfiguration, key: String): Boolean = try {
        store.save(config, key.trim(), false)
        clearDraft()
        mutableState.value = AiSettingsState(config, store.hasKey(config), message = "Saved. Taking a photo sends it to this service automatically.")
        true
    } catch (failure: Exception) {
        mutableState.update { it.copy(error = failure.message ?: "Could not save AI settings.") }
        false
    }

    fun forgetKey() {
        try {
            store.forgetKey(mutableState.value.config)
            mutableState.update { it.copy(hasKey = false, message = "Saved key forgotten.", error = null) }
        } catch (failure: Exception) {
            mutableState.update { it.copy(error = failure.message ?: "Could not forget the saved key.") }
        }
    }

    fun test(config: AiConfiguration, replacementKey: String) {
        if (mutableState.value.busy) return
        mutableState.update { it.copy(busy = true, message = null, error = null) }
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val key = replacementKey.trim().ifEmpty { store.key(config).orEmpty() }
                    LabelPhotoClient(config, key).testConnection()
                }
                mutableState.update { it.copy(busy = false, message = result) }
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                mutableState.update { it.copy(busy = false, error = failure.message ?: "Connection failed. Check Wi-Fi and API settings.") }
            }
        }
    }

    private companion object {
        const val ENTRY = "entry"
        const val DRAFT_SERVICE = "draft-service"
        const val DRAFT_ENDPOINT = "draft-endpoint"
        const val DRAFT_MODEL = "draft-model"
        const val DRAFT_FORMAT = "draft-format"
        const val DRAFT_VERSION = "draft-version"
        const val DRAFT_TOKENS = "draft-tokens"
    }
}
