package com.voicetranslate.app.ime

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.voicetranslate.app.MainActivity
import com.voicetranslate.app.R
import com.voicetranslate.app.VoiceTranslateApp
import com.voicetranslate.app.asr.VoicePipeline
import com.voicetranslate.app.data.UserSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * System-wide Android Voice Keyboard (IME).
 * Speak in any app (WhatsApp, Instagram, Notes, Chrome) -> TinyASR transcribes offline ->
 * ML Kit translates offline -> commits Original, Translated, or Both based on Settings.
 */
class VoiceTranslateImeService : InputMethodService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var pipeline: VoicePipeline
    private var currentSettings = UserSettings()
    private var backspaceJob: Job? = null

    private var btnLangPair: TextView? = null
    private var btnTypingMode: TextView? = null
    private var tvPreview: TextView? = null
    private var btnMic: TextView? = null
    private var viewMicPulse: View? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as VoiceTranslateApp
        pipeline = VoicePipeline(
            modelDownloadManager = app.modelDownloadManager,
            offlineTranslator = app.offlineTranslator
        )

        serviceScope.launch {
            app.settingsRepository.settingsFlow.collectLatest { settings ->
                currentSettings = settings
                updateSettingsUi(settings)
            }
        }

        serviceScope.launch {
            pipeline.state.collectLatest { state ->
                updatePipelineUi(
                    isListening = state.isListening,
                    amplitude = state.amplitude,
                    partial = state.partialOriginal,
                    status = state.statusMessage,
                    error = state.errorMessage,
                    lastTranslated = state.lastTranslated
                )
            }
        }
    }

    override fun onCreateInputView(): View {
        val root = layoutInflater.inflate(R.layout.ime_keyboard_view, null)
        val app = application as VoiceTranslateApp

        btnLangPair = root.findViewById(R.id.btnLangPair)
        btnTypingMode = root.findViewById(R.id.btnTypingMode)
        tvPreview = root.findViewById(R.id.tvPreview)
        btnMic = root.findViewById(R.id.btnMic)
        viewMicPulse = root.findViewById(R.id.viewMicPulse)

        val btnSettings = root.findViewById<TextView>(R.id.btnSettings)
        val btnSwitchKeyboard = root.findViewById<TextView>(R.id.btnSwitchKeyboard)
        val btnSpace = root.findViewById<TextView>(R.id.btnSpace)
        val btnBackspace = root.findViewById<TextView>(R.id.btnBackspace)
        val btnEnter = root.findViewById<TextView>(R.id.btnEnter)

        btnLangPair?.setOnClickListener {
            haptic(it)
            pipeline.stopListening()
            serviceScope.launch { app.settingsRepository.swapLanguages() }
        }

        btnTypingMode?.setOnClickListener {
            haptic(it)
            serviceScope.launch { app.settingsRepository.cycleTypingMode(currentSettings.typingMode) }
        }

        btnSettings.setOnClickListener {
            haptic(it)
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        }

        btnMic?.setOnClickListener {
            haptic(it)
            toggleListening()
        }

        btnSwitchKeyboard.setOnClickListener {
            haptic(it)
            pipeline.stopListening()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                if (!switchToNextInputMethod(false)) {
                    showInputMethodPicker()
                }
            } else {
                showInputMethodPicker()
            }
        }

        btnSpace.setOnClickListener {
            haptic(it)
            currentInputConnection?.commitText(" ", 1)
        }

        btnBackspace.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    haptic(v)
                    deleteOneChar()
                    backspaceJob?.cancel()
                    backspaceJob = serviceScope.launch {
                        delay(420L)
                        while (isActive) {
                            deleteOneChar()
                            delay(65L)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    backspaceJob?.cancel()
                    backspaceJob = null
                    true
                }
                else -> false
            }
        }

        btnEnter.setOnClickListener {
            haptic(it)
            val ic = currentInputConnection ?: return@setOnClickListener
            val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
                ?: EditorInfo.IME_ACTION_NONE
            if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                ic.performEditorAction(action)
            } else {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            }
        }

        updateSettingsUi(currentSettings)
        return root
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        pipeline.stopListening()
        backspaceJob?.cancel()
    }

    override fun onDestroy() {
        super.onDestroy()
        pipeline.releaseModel()
        serviceScope.cancel()
    }

    private fun toggleListening() {
        if (pipeline.state.value.isListening) {
            pipeline.stopListening()
            return
        }

        val hasMicPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasMicPermission) {
            tvPreview?.text = "Microphone permission needed — tap ⚙ to grant in app."
            return
        }

        pipeline.startListening(
            scope = serviceScope,
            settings = currentSettings,
            onCommitSegment = { segment ->
                currentInputConnection?.commitText(segment.finalOutputText, 1)
            }
        )
    }

    private fun deleteOneChar() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            ic.deleteSurroundingText(1, 0)
        }
    }

    private fun showInputMethodPicker() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showInputMethodPicker()
    }

    private fun updateSettingsUi(settings: UserSettings) {
        btnLangPair?.text = "${settings.spokenLanguage.displayName} → ${settings.targetLanguage.displayName}"
        btnTypingMode?.text = settings.typingMode.shortLabel
    }

    private fun updatePipelineUi(
        isListening: Boolean,
        amplitude: Float,
        partial: String,
        status: String?,
        error: String?,
        lastTranslated: String
    ) {
        btnMic?.setBackgroundResource(
            if (isListening) R.drawable.bg_ime_mic_listening else R.drawable.bg_ime_mic_idle
        )
        btnMic?.text = if (isListening) "STOP" else "MIC"

        viewMicPulse?.visibility = if (isListening) View.VISIBLE else View.INVISIBLE
        if (isListening) {
            val scale = 1.0f + (amplitude * 0.45f)
            viewMicPulse?.scaleX = scale
            viewMicPulse?.scaleY = scale
        }

        tvPreview?.text = when {
            !error.isNullOrBlank() -> error
            partial.isNotBlank() -> partial
            !status.isNullOrBlank() -> status
            lastTranslated.isNotBlank() -> lastTranslated
            else -> "Tap MIC to speak (${currentSettings.spokenLanguage.displayName} • ${currentSettings.typingMode.shortLabel})"
        }
    }

    private fun haptic(view: View) {
        if (!currentSettings.hapticFeedback) return
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
}
