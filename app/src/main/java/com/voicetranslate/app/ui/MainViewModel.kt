package com.voicetranslate.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.voicetranslate.app.VoiceTranslateApp
import com.voicetranslate.app.asr.PackDownloadState
import com.voicetranslate.app.asr.TinyAsrBridge
import com.voicetranslate.app.asr.VoicePipeline
import com.voicetranslate.app.asr.VoicePipelineState
import com.voicetranslate.app.data.TinyAsrPack
import com.voicetranslate.app.data.TypingMode
import com.voicetranslate.app.data.UserSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlaygroundState(
    val originalTranscript: String = "",
    val translatedTranscript: String = "",
    val finalOutput: String = "",
    val manualInput: String = "",
    val manualOutput: String = "",
    val isTranslatingManual: Boolean = false,
    val manualError: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as VoiceTranslateApp
    private val settingsRepo = app.settingsRepository
    private val modelManager = app.modelDownloadManager
    private val translator = app.offlineTranslator

    private val pipeline = VoicePipeline(modelManager, translator)

    val settings: StateFlow<UserSettings> = settingsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UserSettings()
    )

    val pipelineState: StateFlow<VoicePipelineState> = pipeline.state
    val asrPackStates: StateFlow<Map<String, PackDownloadState>> = modelManager.packStates
    val mlKitDownloaded: StateFlow<Set<String>> = translator.downloadedMlKitCodes
    val mlKitDownloading: StateFlow<Set<String>> = translator.downloadingCodes

    private val _playground = MutableStateFlow(PlaygroundState())
    val playground: StateFlow<PlaygroundState> = _playground.asStateFlow()

    val isNativeEngineLinked: Boolean
        get() = TinyAsrBridge.isEngineLinked()

    val nativeVersion: Int
        get() = TinyAsrBridge.version()

    init {
        refreshModels()
    }

    fun refreshModels() {
        modelManager.refreshInstalledStates()
        viewModelScope.launch {
            translator.refreshDownloadedModels()
        }
    }

    fun isSpokenPackReady(langCode: String): Boolean = modelManager.isLanguageReady(langCode)

    fun togglePlaygroundListening() {
        if (pipeline.state.value.isListening) {
            pipeline.stopListening()
        } else {
            pipeline.startListening(
                scope = viewModelScope,
                settings = settings.value,
                onCommitSegment = { segment ->
                    _playground.update { state ->
                        state.copy(
                            originalTranscript = appendLine(state.originalTranscript, segment.originalText),
                            translatedTranscript = appendLine(
                                state.translatedTranscript,
                                segment.translatedText ?: segment.originalText
                            ),
                            finalOutput = (state.finalOutput + segment.finalOutputText)
                        )
                    }
                }
            )
        }
    }

    fun clearPlayground() {
        _playground.update {
            it.copy(originalTranscript = "", translatedTranscript = "", finalOutput = "")
        }
    }

    fun updateManualInput(value: String) {
        _playground.update { it.copy(manualInput = value, manualError = null) }
    }

    fun translateManualText() {
        val text = _playground.value.manualInput.trim()
        if (text.isEmpty()) return
        val current = settings.value
        viewModelScope.launch {
            _playground.update { it.copy(isTranslatingManual = true, manualError = null) }
            val result = translator.translate(
                text = text,
                sourceAppLangCode = current.spokenLanguageCode,
                targetAppLangCode = current.targetLanguageCode,
                allowAutoDownload = true
            )
            result.fold(
                onSuccess = { out ->
                    _playground.update { it.copy(isTranslatingManual = false, manualOutput = out) }
                },
                onFailure = { err ->
                    _playground.update {
                        it.copy(isTranslatingManual = false, manualError = err.message ?: "Translation failed")
                    }
                }
            )
        }
    }

    fun downloadAsrPack(pack: TinyAsrPack) {
        viewModelScope.launch { modelManager.downloadPack(pack) }
    }

    fun deleteAsrPack(pack: TinyAsrPack) {
        viewModelScope.launch { modelManager.deletePack(pack) }
    }

    fun downloadMlKitLanguage(appLangCode: String) {
        viewModelScope.launch { translator.downloadLanguage(appLangCode) }
    }

    fun deleteMlKitLanguage(appLangCode: String) {
        viewModelScope.launch { translator.deleteLanguage(appLangCode) }
    }

    fun setSpokenLanguage(code: String) {
        viewModelScope.launch { settingsRepo.setSpokenLanguage(code) }
    }

    fun setTargetLanguage(code: String) {
        viewModelScope.launch { settingsRepo.setTargetLanguage(code) }
    }

    fun swapLanguages() {
        viewModelScope.launch { settingsRepo.swapLanguages() }
    }

    fun setTypingMode(mode: TypingMode) {
        viewModelScope.launch { settingsRepo.setTypingMode(mode) }
    }

    fun setAutoSpace(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setAutoSpace(enabled) }
    }

    fun setHapticFeedback(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setHapticFeedback(enabled) }
    }

    fun setCpuThreads(threads: Int) {
        viewModelScope.launch { settingsRepo.setCpuThreads(threads) }
    }

    override fun onCleared() {
        super.onCleared()
        pipeline.releaseModel()
    }

    private fun appendLine(existing: String, added: String): String =
        if (existing.isBlank()) added else "$existing $added"
}
