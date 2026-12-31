package com.voicetranslate.app.asr

import com.voicetranslate.app.data.LanguageCatalog
import com.voicetranslate.app.data.TypingMode
import com.voicetranslate.app.data.UserSettings
import com.voicetranslate.app.translate.OfflineTranslator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class VoicePipelineState(
    val isListening: Boolean = false,
    val isProcessingFinal: Boolean = false,
    val amplitude: Float = 0f,
    val partialOriginal: String = "",
    val lastOriginal: String = "",
    val lastTranslated: String = "",
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

data class CommittedSegment(
    val originalText: String,
    val translatedText: String?,
    val finalOutputText: String
)

/**
 * Coordinates live microphone capture -> TinyASR offline recognition -> ML Kit offline translation ->
 * formatted output according to the user's selected TypingMode (Original / Translated / Both).
 */
class VoicePipeline(
    private val modelDownloadManager: ModelDownloadManager,
    private val offlineTranslator: OfflineTranslator
) {
    private val audioEngine = AudioCaptureEngine()

    private val _state = MutableStateFlow(VoicePipelineState())
    val state: StateFlow<VoicePipelineState> = _state.asStateFlow()

    private var loadedPackId: String? = null
    private var modelHandle: Long = 0L
    private var activeSessionHandle: Long = 0L
    private var captureJob: Job? = null

    fun startListening(
        scope: CoroutineScope,
        settings: UserSettings,
        onCommitSegment: (CommittedSegment) -> Unit
    ) {
        if (captureJob?.isActive == true) return

        captureJob = scope.launch(Dispatchers.IO) {
            _state.update {
                it.copy(
                    isListening = true,
                    isProcessingFinal = false,
                    partialOriginal = "",
                    errorMessage = null,
                    statusMessage = "Loading TinyASR (${settings.spokenLanguage.displayName})..."
                )
            }

            try {
                if (!TinyAsrBridge.isEngineLinked()) {
                    throw IllegalStateException(
                        "TinyASR native engine (libtinyasr.a) is not bundled yet. " +
                            "Run scripts/build-tinyasr-android.ps1 or build via GitHub Actions."
                    )
                }

                val pack = LanguageCatalog.findPackForLanguage(settings.spokenLanguageCode)
                    ?: throw IllegalStateException("No TinyASR pack found for ${settings.spokenLanguage.displayName}.")

                if (!modelDownloadManager.isLanguageReady(settings.spokenLanguageCode)) {
                    throw IllegalStateException(
                        "Please download the '${pack.title}' pack in the Models tab first."
                    )
                }

                ensureModelLoaded(pack.id, settings.cpuThreads)

                val session = TinyAsrBridge.createSession(
                    modelHandle = modelHandle,
                    langCode = settings.spokenLanguageCode,
                    beam = 0,
                    lowCpu = false
                )
                activeSessionHandle = session

                _state.update {
                    it.copy(
                        statusMessage = "Listening (${settings.spokenLanguage.displayName})..."
                    )
                }

                audioEngine.streamAudio(
                    onAmplitude = { amp ->
                        _state.update { it.copy(amplitude = amp) }
                    },
                    onChunk = { pcm, len ->
                        val events = TinyAsrBridge.pushAudio(session, pcm, len)
                        handleEvents(events, settings, onCommitSegment)
                    }
                )
            } catch (e: CancellationException) {
                finishAndDrain(settings, onCommitSegment)
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isListening = false,
                        isProcessingFinal = false,
                        amplitude = 0f,
                        statusMessage = null,
                        errorMessage = e.message ?: "Voice recognition error"
                    )
                }
            } finally {
                if (activeSessionHandle != 0L) {
                    TinyAsrBridge.freeSession(activeSessionHandle)
                    activeSessionHandle = 0L
                }
                _state.update {
                    it.copy(
                        isListening = false,
                        isProcessingFinal = false,
                        amplitude = 0f,
                        partialOriginal = ""
                    )
                }
            }
        }
    }

    fun stopListening() {
        captureJob?.cancel()
        captureJob = null
    }

    private suspend fun finishAndDrain(
        settings: UserSettings,
        onCommitSegment: (CommittedSegment) -> Unit
    ) {
        val session = activeSessionHandle
        if (session == 0L) return
        _state.update { it.copy(isProcessingFinal = true, statusMessage = "Finishing...") }
        runCatching {
            val events = TinyAsrBridge.finishSession(session)
            handleEvents(events, settings, onCommitSegment)
        }
    }

    private suspend fun handleEvents(
        events: List<TinyAsrEvent>,
        settings: UserSettings,
        onCommitSegment: (CommittedSegment) -> Unit
    ) {
        for (event in events) {
            when (event) {
                is TinyAsrEvent.Partial -> {
                    _state.update { it.copy(partialOriginal = event.text) }
                }
                is TinyAsrEvent.Commit -> {
                    val original = event.text.trim()
                    if (original.isEmpty()) continue

                    val needsTranslation = settings.typingMode != TypingMode.ORIGINAL_ONLY &&
                        !settings.spokenLanguageCode.equals(settings.targetLanguageCode, ignoreCase = true)

                    val translated: String? = if (needsTranslation) {
                        _state.update { it.copy(statusMessage = "Translating...") }
                        val res = offlineTranslator.translate(
                            text = original,
                            sourceAppLangCode = settings.spokenLanguageCode,
                            targetAppLangCode = settings.targetLanguageCode,
                            allowAutoDownload = true
                        )
                        res.getOrElse { err ->
                            _state.update {
                                it.copy(errorMessage = "Translation failed: ${err.message}. Typing original.")
                            }
                            null
                        }
                    } else {
                        null
                    }

                    val output = formatOutput(original, translated, settings)
                    _state.update {
                        it.copy(
                            partialOriginal = "",
                            lastOriginal = original,
                            lastTranslated = translated ?: original,
                            statusMessage = "Listening (${settings.spokenLanguage.displayName})..."
                        )
                    }

                    withContext(Dispatchers.Main) {
                        onCommitSegment(
                            CommittedSegment(
                                originalText = original,
                                translatedText = translated,
                                finalOutputText = output
                            )
                        )
                    }
                }
                is TinyAsrEvent.EndOfUtterance -> Unit
            }
        }
    }

    private fun formatOutput(
        original: String,
        translated: String?,
        settings: UserSettings
    ): String {
        val core = when (settings.typingMode) {
            TypingMode.ORIGINAL_ONLY -> original
            TypingMode.TRANSLATED_ONLY -> translated ?: original
            TypingMode.BOTH -> {
                if (translated != null && translated != original) {
                    "$original ($translated)"
                } else {
                    original
                }
            }
        }
        return if (settings.autoSpaceAfterCommit) "$core " else core
    }

    private fun ensureModelLoaded(packId: String, threads: Int) {
        if (loadedPackId == packId && modelHandle != 0L) return
        releaseModel()

        val pack = LanguageCatalog.findPackById(packId)
            ?: throw IllegalStateException("Unknown TinyASR pack: $packId")
        val asrFile = modelDownloadManager.getPackFile(pack)
        val vadFile = modelDownloadManager.getVadFile()

        modelHandle = TinyAsrBridge.loadModel(
            asrPath = asrFile.absolutePath,
            vadPath = vadFile.absolutePath,
            threads = threads
        )
        loadedPackId = packId
    }

    fun releaseModel() {
        stopListening()
        if (modelHandle != 0L) {
            TinyAsrBridge.freeModel(modelHandle)
            modelHandle = 0L
        }
        loadedPackId = null
    }
}
