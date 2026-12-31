package com.voicetranslate.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "voice_translate_settings")

enum class TypingMode(val label: String, val shortLabel: String, val description: String) {
    ORIGINAL_ONLY(
        label = "Original Text Only",
        shortLabel = "Original",
        description = "Type exactly what you speak without translating."
    ),
    TRANSLATED_ONLY(
        label = "Translated Text Only",
        shortLabel = "Translate",
        description = "Translate your voice into the target language and type it."
    ),
    BOTH(
        label = "Original + Translated",
        shortLabel = "Both",
        description = "Type both your spoken text and its translation together."
    );

    companion object {
        fun fromName(name: String?): TypingMode =
            entries.firstOrNull { it.name == name } ?: TRANSLATED_ONLY
    }
}

data class UserSettings(
    val spokenLanguageCode: String = "ur",
    val targetLanguageCode: String = "en",
    val typingMode: TypingMode = TypingMode.TRANSLATED_ONLY,
    val autoSpaceAfterCommit: Boolean = true,
    val hapticFeedback: Boolean = true,
    val cpuThreads: Int = 2
) {
    val spokenLanguage: AppLanguage
        get() = LanguageCatalog.findLanguage(spokenLanguageCode)

    val targetLanguage: AppLanguage
        get() = LanguageCatalog.findLanguage(targetLanguageCode)
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val SPOKEN_LANG = stringPreferencesKey("spoken_language_code")
        val TARGET_LANG = stringPreferencesKey("target_language_code")
        val TYPING_MODE = stringPreferencesKey("typing_mode")
        val AUTO_SPACE = booleanPreferencesKey("auto_space_after_commit")
        val HAPTIC = booleanPreferencesKey("haptic_feedback")
        val CPU_THREADS = intPreferencesKey("cpu_threads")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            spokenLanguageCode = prefs[Keys.SPOKEN_LANG] ?: "ur",
            targetLanguageCode = prefs[Keys.TARGET_LANG] ?: "en",
            typingMode = TypingMode.fromName(prefs[Keys.TYPING_MODE]),
            autoSpaceAfterCommit = prefs[Keys.AUTO_SPACE] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC] ?: true,
            cpuThreads = prefs[Keys.CPU_THREADS] ?: 2
        )
    }

    suspend fun setSpokenLanguage(code: String) {
        context.dataStore.edit { it[Keys.SPOKEN_LANG] = code }
    }

    suspend fun setTargetLanguage(code: String) {
        context.dataStore.edit { it[Keys.TARGET_LANG] = code }
    }

    suspend fun swapLanguages() {
        context.dataStore.edit { prefs ->
            val currentSpoken = prefs[Keys.SPOKEN_LANG] ?: "ur"
            val currentTarget = prefs[Keys.TARGET_LANG] ?: "en"
            prefs[Keys.SPOKEN_LANG] = currentTarget
            prefs[Keys.TARGET_LANG] = currentSpoken
        }
    }

    suspend fun setTypingMode(mode: TypingMode) {
        context.dataStore.edit { it[Keys.TYPING_MODE] = mode.name }
    }

    suspend fun cycleTypingMode(current: TypingMode) {
        val next = when (current) {
            TypingMode.TRANSLATED_ONLY -> TypingMode.ORIGINAL_ONLY
            TypingMode.ORIGINAL_ONLY -> TypingMode.BOTH
            TypingMode.BOTH -> TypingMode.TRANSLATED_ONLY
        }
        setTypingMode(next)
    }

    suspend fun setAutoSpace(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SPACE] = enabled }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HAPTIC] = enabled }
    }

    suspend fun setCpuThreads(threads: Int) {
        context.dataStore.edit { it[Keys.CPU_THREADS] = threads.coerceIn(1, 6) }
    }
}
