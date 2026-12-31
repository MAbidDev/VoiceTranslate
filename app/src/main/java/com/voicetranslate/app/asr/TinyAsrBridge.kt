package com.voicetranslate.app.asr

import org.json.JSONArray

sealed class TinyAsrEvent {
    data class Commit(val text: String) : TinyAsrEvent()
    data class Partial(val text: String) : TinyAsrEvent()
    data class EndOfUtterance(val atSeconds: Double, val probability: Double) : TinyAsrEvent()
}

/**
 * JNI bridge to TelegramMessenger/TinyASR (dkaraush/tinyasr C API v10).
 */
object TinyAsrBridge {

    private var libraryLoaded = false

    init {
        libraryLoaded = try {
            System.loadLibrary("tinyasr_jni")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }

    fun isNativeLibraryLoaded(): Boolean = libraryLoaded

    fun isEngineLinked(): Boolean = libraryLoaded && nativeIsEngineLinked()

    fun version(): Int = if (libraryLoaded) nativeVersion() else 0

    fun loadModel(asrPath: String, vadPath: String, threads: Int = 2): Long {
        check(libraryLoaded) { "libtinyasr_jni.so could not be loaded." }
        return nativeLoadModel(asrPath, vadPath, threads)
    }

    fun freeModel(modelHandle: Long) {
        if (libraryLoaded && modelHandle != 0L) {
            nativeFreeModel(modelHandle)
        }
    }

    fun createSession(
        modelHandle: Long,
        langCode: String,
        beam: Int = 0,
        lowCpu: Boolean = false
    ): Long {
        check(libraryLoaded) { "libtinyasr_jni.so could not be loaded." }
        return nativeSessionNew(modelHandle, langCode, beam, lowCpu)
    }

    fun pushAudio(sessionHandle: Long, pcm: FloatArray, length: Int = pcm.size): List<TinyAsrEvent> {
        if (!libraryLoaded || sessionHandle == 0L || length <= 0) return emptyList()
        val json = nativeSessionPush(sessionHandle, pcm, length)
        return parseEvents(json)
    }

    fun finishSession(sessionHandle: Long): List<TinyAsrEvent> {
        if (!libraryLoaded || sessionHandle == 0L) return emptyList()
        val json = nativeSessionFinish(sessionHandle)
        return parseEvents(json)
    }

    fun freeSession(sessionHandle: Long) {
        if (libraryLoaded && sessionHandle != 0L) {
            nativeSessionFree(sessionHandle)
        }
    }

    /**
     * Parses TinyASR JSON event arrays:
     * - {"type":"commit","words":[{"text":"Hello,",...}]}
     * - {"type":"replace","words":[...]}
     * - {"type":"partial","open":[...],"tail":[...]}
     * - {"type":"eou","at":3.1,"p":0.93}
     */
    internal fun parseEvents(json: String?): List<TinyAsrEvent> {
        if (json.isNullOrBlank() || json == "[]") return emptyList()
        val results = mutableListOf<TinyAsrEvent>()
        try {
            val array = JSONArray(json)
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                when (obj.optString("type")) {
                    "commit", "replace" -> {
                        val text = joinWords(obj.optJSONArray("words"))
                        if (text.isNotBlank()) {
                            results += TinyAsrEvent.Commit(text)
                        }
                    }
                    "partial" -> {
                        val open = joinWords(obj.optJSONArray("open"))
                        val tail = joinWords(obj.optJSONArray("tail"))
                        val combined = listOf(open, tail).filter { it.isNotBlank() }.joinToString(" ").trim()
                        results += TinyAsrEvent.Partial(combined)
                    }
                    "eou" -> {
                        results += TinyAsrEvent.EndOfUtterance(
                            atSeconds = obj.optDouble("at", 0.0),
                            probability = obj.optDouble("p", 0.0)
                        )
                    }
                }
            }
        } catch (_: Exception) {
            // Ignore malformed chunk JSON
        }
        return results
    }

    private fun joinWords(wordsArray: JSONArray?): String {
        if (wordsArray == null || wordsArray.length() == 0) return ""
        val sb = StringBuilder()
        for (i in 0 until wordsArray.length()) {
            val wordObj = wordsArray.optJSONObject(i) ?: continue
            val text = wordObj.optString("text", "")
            val join = wordObj.optBoolean("join", false)
            if (text.isEmpty()) continue
            if (sb.isNotEmpty() && !join && !sb.endsWith("\n")) {
                sb.append(' ')
            }
            sb.append(text)
        }
        return sb.toString().trim()
    }

    private external fun nativeIsEngineLinked(): Boolean
    private external fun nativeVersion(): Int
    private external fun nativeLoadModel(asrPath: String, vadPath: String, threads: Int): Long
    private external fun nativeFreeModel(modelHandle: Long)
    private external fun nativeSessionNew(modelHandle: Long, lang: String, beam: Int, lowCpu: Boolean): Long
    private external fun nativeSessionPush(sessionHandle: Long, pcm: FloatArray, length: Int): String
    private external fun nativeSessionFinish(sessionHandle: Long): String
    private external fun nativeSessionFree(sessionHandle: Long)
}
