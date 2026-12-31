package com.voicetranslate.app.asr

import android.content.Context
import com.voicetranslate.app.data.LanguageCatalog
import com.voicetranslate.app.data.TinyAsrPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

sealed class PackDownloadState {
    data object NotDownloaded : PackDownloadState()
    data class Downloading(val progress: Float, val status: String) : PackDownloadState()
    data class Downloaded(val sizeBytes: Long) : PackDownloadState()
    data class Error(val message: String) : PackDownloadState()
}

/**
 * Downloads and gunzips TelegramMessenger/TinyASR models (.tzf.gz + silero_vad.onnx.gz)
 * directly from Hugging Face into app-private storage so inference runs 100% offline.
 */
class ModelDownloadManager(private val context: Context) {

    private val modelsDir: File
        get() = File(context.filesDir, "tinyasr_models").apply { mkdirs() }

    private val _packStates = MutableStateFlow<Map<String, PackDownloadState>>(emptyMap())
    val packStates: StateFlow<Map<String, PackDownloadState>> = _packStates.asStateFlow()

    init {
        refreshInstalledStates()
    }

    fun getVadFile(): File = File(modelsDir, LanguageCatalog.VAD_LOCAL_FILE)

    fun getPackFile(pack: TinyAsrPack): File = File(modelsDir, pack.localFileName)

    fun isVadDownloaded(): Boolean = getVadFile().let { it.exists() && it.length() > 100_000L }

    fun isPackDownloaded(pack: TinyAsrPack): Boolean =
        getPackFile(pack).let { it.exists() && it.length() > 1_000_000L }

    fun isLanguageReady(langCode: String): Boolean {
        val pack = LanguageCatalog.findPackForLanguage(langCode) ?: return false
        return isVadDownloaded() && isPackDownloaded(pack)
    }

    fun refreshInstalledStates() {
        val current = _packStates.value.toMutableMap()
        for (pack in LanguageCatalog.tinyAsrPacks) {
            if (current[pack.id] is PackDownloadState.Downloading) continue
            val file = getPackFile(pack)
            current[pack.id] = if (isPackDownloaded(pack)) {
                PackDownloadState.Downloaded(file.length())
            } else {
                PackDownloadState.NotDownloaded
            }
        }
        _packStates.value = current
    }

    suspend fun downloadPack(pack: TinyAsrPack): Result<File> = withContext(Dispatchers.IO) {
        try {
            if (!isVadDownloaded()) {
                updatePackState(pack.id, PackDownloadState.Downloading(0.02f, "Downloading Silero VAD..."))
                downloadAndGunzip(
                    urlString = LanguageCatalog.VAD_DOWNLOAD_URL,
                    targetFile = getVadFile()
                ) { vadProgress ->
                    updatePackState(
                        pack.id,
                        PackDownloadState.Downloading(
                            progress = 0.02f + vadProgress * 0.08f,
                            status = "Downloading Silero VAD..."
                        )
                    )
                }
            }

            updatePackState(pack.id, PackDownloadState.Downloading(0.10f, "Downloading ${pack.title}..."))
            val outFile = getPackFile(pack)
            downloadAndGunzip(
                urlString = pack.downloadUrl,
                targetFile = outFile
            ) { pct ->
                updatePackState(
                    pack.id,
                    PackDownloadState.Downloading(
                        progress = 0.10f + pct * 0.90f,
                        status = "Downloading & extracting (${(pct * 100).toInt()}%)..."
                    )
                )
            }

            updatePackState(pack.id, PackDownloadState.Downloaded(outFile.length()))
            Result.success(outFile)
        } catch (e: Exception) {
            val msg = e.message ?: "Download failed"
            updatePackState(pack.id, PackDownloadState.Error(msg))
            Result.failure(e)
        }
    }

    suspend fun deletePack(pack: TinyAsrPack) = withContext(Dispatchers.IO) {
        val file = getPackFile(pack)
        if (file.exists()) {
            file.delete()
        }
        updatePackState(pack.id, PackDownloadState.NotDownloaded)
    }

    private fun updatePackState(packId: String, state: PackDownloadState) {
        _packStates.update { it + (packId to state) }
    }

    private fun downloadAndGunzip(
        urlString: String,
        targetFile: File,
        onProgress: (Float) -> Unit
    ) {
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        if (tempFile.exists()) tempFile.delete()

        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 20_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "VoiceTranslate-Android/1.0")
        }

        try {
            val code = conn.responseCode
            check(code in 200..299) { "HTTP $code downloading $urlString" }
            val contentLength = conn.contentLengthLong

            var compressedRead = 0L
            val countingStream = object : BufferedInputStream(conn.inputStream, 32 * 1024) {
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    val r = super.read(b, off, len)
                    if (r > 0) {
                        compressedRead += r
                        if (contentLength > 0) {
                            onProgress((compressedRead.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                    return r
                }
            }

            GZIPInputStream(countingStream, 32 * 1024).use { gzip ->
                FileOutputStream(tempFile).use { fos ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val read = gzip.read(buffer)
                        if (read <= 0) break
                        fos.write(buffer, 0, read)
                    }
                    fos.fd.sync()
                }
            }

            if (targetFile.exists()) targetFile.delete()
            check(tempFile.renameTo(targetFile)) { "Failed to finalize ${targetFile.name}" }
            onProgress(1f)
        } finally {
            conn.disconnect()
            if (tempFile.exists()) tempFile.delete()
        }
    }
}
