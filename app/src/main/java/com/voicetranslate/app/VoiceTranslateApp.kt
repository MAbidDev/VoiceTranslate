package com.voicetranslate.app

import android.app.Application
import com.voicetranslate.app.asr.ModelDownloadManager
import com.voicetranslate.app.data.SettingsRepository
import com.voicetranslate.app.translate.OfflineTranslator

class VoiceTranslateApp : Application() {
    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var modelDownloadManager: ModelDownloadManager
        private set

    lateinit var offlineTranslator: OfflineTranslator
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        modelDownloadManager = ModelDownloadManager(this)
        offlineTranslator = OfflineTranslator()
    }
}
