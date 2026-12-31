package com.voicetranslate.app.data

import com.google.mlkit.nl.translate.TranslateLanguage

/**
 * Represents a TinyASR quantized INT4 model pack hosted at:
 * https://huggingface.co/TelegramMessenger/TinyASR/tree/main/models
 */
data class TinyAsrPack(
    val id: String,
    val title: String,
    val remoteFileName: String,
    val localFileName: String,
    val approxSizeMb: Int,
    val languageCodes: List<String>
) {
    val downloadUrl: String
        get() = "${LanguageCatalog.HF_BASE_URL}/$remoteFileName"
}

/**
 * Represents a language supported by the app for speaking (TinyASR) and/or translating (ML Kit).
 */
data class AppLanguage(
    val code: String,          // TinyASR & ISO code (e.g. "ur", "en", "hi", "ar")
    val displayName: String,   // English name
    val nativeName: String,    // Native script name
    val mlKitCode: String?,    // Google ML Kit TranslateLanguage code (if supported)
    val packId: String?        // TinyASR pack ID that recognizes this language
)

object LanguageCatalog {
    const val HF_BASE_URL = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models"
    const val VAD_REMOTE_FILE = "silero_vad.onnx.gz"
    const val VAD_LOCAL_FILE = "silero_vad.onnx"
    const val VAD_DOWNLOAD_URL = "$HF_BASE_URL/$VAD_REMOTE_FILE"

    val tinyAsrPacks: List<TinyAsrPack> = listOf(
        TinyAsrPack(
            id = "hi-mr-ur",
            title = "Urdu, Hindi & Marathi",
            remoteFileName = "hi-mr-ur.tzf.gz",
            localFileName = "hi-mr-ur.tzf",
            approxSizeMb = 32,
            languageCodes = listOf("ur", "hi", "mr")
        ),
        TinyAsrPack(
            id = "en-es-it-pt",
            title = "English, Spanish, Italian & Portuguese",
            remoteFileName = "en-es-it-pt.tzf.gz",
            localFileName = "en-es-it-pt.tzf",
            approxSizeMb = 32,
            languageCodes = listOf("en", "es", "it", "pt")
        ),
        TinyAsrPack(
            id = "ar",
            title = "Arabic",
            remoteFileName = "ar.tzf.gz",
            localFileName = "ar.tzf",
            approxSizeMb = 31,
            languageCodes = listOf("ar")
        ),
        TinyAsrPack(
            id = "fr-de",
            title = "French & German",
            remoteFileName = "fr-de.tzf.gz",
            localFileName = "fr-de.tzf",
            approxSizeMb = 32,
            languageCodes = listOf("fr", "de")
        ),
        TinyAsrPack(
            id = "tr-az",
            title = "Turkish & Azerbaijani",
            remoteFileName = "tr-az.tzf.gz",
            localFileName = "tr-az.tzf",
            approxSizeMb = 31,
            languageCodes = listOf("tr", "az")
        ),
        TinyAsrPack(
            id = "fa",
            title = "Persian (Farsi)",
            remoteFileName = "fa.tzf.gz",
            localFileName = "fa.tzf",
            approxSizeMb = 36,
            languageCodes = listOf("fa")
        ),
        TinyAsrPack(
            id = "en-ru-uk",
            title = "Russian & Ukrainian (+ English)",
            remoteFileName = "en-ru-uk.tzf.gz",
            localFileName = "en-ru-uk.tzf",
            approxSizeMb = 33,
            languageCodes = listOf("ru", "uk")
        ),
        TinyAsrPack(
            id = "zh",
            title = "Chinese (Mandarin)",
            remoteFileName = "zh.tzf.gz",
            localFileName = "zh.tzf",
            approxSizeMb = 37,
            languageCodes = listOf("zh")
        ),
        TinyAsrPack(
            id = "ja",
            title = "Japanese",
            remoteFileName = "ja.tzf.gz",
            localFileName = "ja.tzf",
            approxSizeMb = 39,
            languageCodes = listOf("ja")
        ),
        TinyAsrPack(
            id = "ko",
            title = "Korean",
            remoteFileName = "ko.tzf.gz",
            localFileName = "ko.tzf",
            approxSizeMb = 38,
            languageCodes = listOf("ko")
        ),
        TinyAsrPack(
            id = "bn",
            title = "Bengali",
            remoteFileName = "bn.tzf.gz",
            localFileName = "bn.tzf",
            approxSizeMb = 36,
            languageCodes = listOf("bn")
        ),
        TinyAsrPack(
            id = "id-ms",
            title = "Indonesian & Malay",
            remoteFileName = "id-ms.tzf.gz",
            localFileName = "id-ms.tzf",
            approxSizeMb = 31,
            languageCodes = listOf("id", "ms")
        ),
        TinyAsrPack(
            id = "vi",
            title = "Vietnamese",
            remoteFileName = "vi.tzf.gz",
            localFileName = "vi.tzf",
            approxSizeMb = 37,
            languageCodes = listOf("vi")
        )
    )

    val languages: List<AppLanguage> = listOf(
        AppLanguage("ur", "Urdu", "اردو", TranslateLanguage.URDU, "hi-mr-ur"),
        AppLanguage("en", "English", "English", TranslateLanguage.ENGLISH, "en-es-it-pt"),
        AppLanguage("hi", "Hindi", "हिन्दी", TranslateLanguage.HINDI, "hi-mr-ur"),
        AppLanguage("ar", "Arabic", "العربية", TranslateLanguage.ARABIC, "ar"),
        AppLanguage("es", "Spanish", "Español", TranslateLanguage.SPANISH, "en-es-it-pt"),
        AppLanguage("fr", "French", "Français", TranslateLanguage.FRENCH, "fr-de"),
        AppLanguage("de", "German", "Deutsch", TranslateLanguage.GERMAN, "fr-de"),
        AppLanguage("it", "Italian", "Italiano", TranslateLanguage.ITALIAN, "en-es-it-pt"),
        AppLanguage("pt", "Portuguese", "Português", TranslateLanguage.PORTUGUESE, "en-es-it-pt"),
        AppLanguage("tr", "Turkish", "Türkçe", TranslateLanguage.TURKISH, "tr-az"),
        AppLanguage("fa", "Persian", "فارسی", TranslateLanguage.PERSIAN, "fa"),
        AppLanguage("ru", "Russian", "Русский", TranslateLanguage.RUSSIAN, "en-ru-uk"),
        AppLanguage("uk", "Ukrainian", "Українська", TranslateLanguage.UKRAINIAN, "en-ru-uk"),
        AppLanguage("zh", "Chinese", "中文", TranslateLanguage.CHINESE, "zh"),
        AppLanguage("ja", "Japanese", "日本語", TranslateLanguage.JAPANESE, "ja"),
        AppLanguage("ko", "Korean", "한국어", TranslateLanguage.KOREAN, "ko"),
        AppLanguage("bn", "Bengali", "বাংলা", TranslateLanguage.BENGALI, "bn"),
        AppLanguage("mr", "Marathi", "मराठी", TranslateLanguage.MARATHI, "hi-mr-ur"),
        AppLanguage("id", "Indonesian", "Bahasa Indonesia", TranslateLanguage.INDONESIAN, "id-ms"),
        AppLanguage("ms", "Malay", "Bahasa Melayu", TranslateLanguage.MALAY, "id-ms"),
        AppLanguage("vi", "Vietnamese", "Tiếng Việt", TranslateLanguage.VIETNAMESE, "vi")
    )

    fun findLanguage(code: String): AppLanguage =
        languages.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: languages.first()

    fun findPackForLanguage(langCode: String): TinyAsrPack? {
        val lang = findLanguage(langCode)
        return tinyAsrPacks.firstOrNull { it.id == lang.packId }
    }

    fun findPackById(packId: String): TinyAsrPack? =
        tinyAsrPacks.firstOrNull { it.id == packId }
}
