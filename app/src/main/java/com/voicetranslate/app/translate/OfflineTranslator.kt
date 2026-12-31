package com.voicetranslate.app.translate

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.voicetranslate.app.data.LanguageCatalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

/**
 * 100% offline on-device translator powered by Google ML Kit (~30 MB per language pack).
 */
class OfflineTranslator {

    private val modelManager = RemoteModelManager.getInstance()
    private val cacheMutex = Mutex()
    private var cachedKey: Pair<String, String>? = null
    private var cachedTranslator: Translator? = null

    private val _downloadedMlKitCodes = MutableStateFlow<Set<String>>(emptySet())
    val downloadedMlKitCodes: StateFlow<Set<String>> = _downloadedMlKitCodes.asStateFlow()

    private val _downloadingCodes = MutableStateFlow<Set<String>>(emptySet())
    val downloadingCodes: StateFlow<Set<String>> = _downloadingCodes.asStateFlow()

    suspend fun refreshDownloadedModels() {
        runCatching {
            val models = modelManager.getDownloadedModels(TranslateRemoteModel::class.java).await()
            _downloadedMlKitCodes.value = models.map { it.language }.toSet()
        }
    }

    fun isLanguageDownloaded(appLangCode: String): Boolean {
        val mlKitCode = LanguageCatalog.findLanguage(appLangCode).mlKitCode ?: return false
        return _downloadedMlKitCodes.value.contains(mlKitCode)
    }

    suspend fun downloadLanguage(appLangCode: String): Result<Unit> {
        val mlKitCode = LanguageCatalog.findLanguage(appLangCode).mlKitCode
            ?: return Result.failure(IllegalArgumentException("Unsupported ML Kit language: $appLangCode"))

        _downloadingCodes.value = _downloadingCodes.value + mlKitCode
        return try {
            val model = TranslateRemoteModel.Builder(mlKitCode).build()
            val conditions = DownloadConditions.Builder().build()
            modelManager.download(model, conditions).await()
            refreshDownloadedModels()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            _downloadingCodes.value = _downloadingCodes.value - mlKitCode
        }
    }

    suspend fun deleteLanguage(appLangCode: String): Result<Unit> {
        val mlKitCode = LanguageCatalog.findLanguage(appLangCode).mlKitCode
            ?: return Result.failure(IllegalArgumentException("Unsupported ML Kit language: $appLangCode"))

        return try {
            val model = TranslateRemoteModel.Builder(mlKitCode).build()
            modelManager.deleteDownloadedModel(model).await()
            refreshDownloadedModels()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun translate(
        text: String,
        sourceAppLangCode: String,
        targetAppLangCode: String,
        allowAutoDownload: Boolean = true
    ): Result<String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return Result.success("")
        if (sourceAppLangCode.equals(targetAppLangCode, ignoreCase = true)) {
            return Result.success(trimmed)
        }

        val srcMl = LanguageCatalog.findLanguage(sourceAppLangCode).mlKitCode
            ?: return Result.failure(IllegalArgumentException("Source language not supported for translation"))
        val dstMl = LanguageCatalog.findLanguage(targetAppLangCode).mlKitCode
            ?: return Result.failure(IllegalArgumentException("Target language not supported for translation"))

        return try {
            val translator = getOrCreateTranslator(srcMl, dstMl)
            if (allowAutoDownload) {
                translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
                refreshDownloadedModels()
            }
            val translated = translator.translate(trimmed).await()
            Result.success(translated)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun getOrCreateTranslator(srcMl: String, dstMl: String): Translator =
        cacheMutex.withLock {
            val key = srcMl to dstMl
            if (cachedKey == key && cachedTranslator != null) {
                return@withLock cachedTranslator!!
            }
            cachedTranslator?.close()
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(srcMl)
                .setTargetLanguage(dstMl)
                .build()
            val client = Translation.getClient(options)
            cachedKey = key
            cachedTranslator = client
            client
        }

    fun close() {
        cachedTranslator?.close()
        cachedTranslator = null
        cachedKey = null
    }
}
