package com.voicetranslate.app.asr

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

/**
 * Captures 16 kHz mono float PCM in [-1.0, 1.0], matching TinyASR's required input format.
 */
class AudioCaptureEngine {

    companion object {
        const val SAMPLE_RATE = 16_000
        const val CHUNK_SAMPLES = 1600 // 100 ms per chunk
    }

    @SuppressLint("MissingPermission")
    suspend fun streamAudio(
        onAmplitude: (Float) -> Unit,
        onChunk: suspend (FloatArray, Int) -> Unit
    ) = withContext(Dispatchers.IO) {
        val minBufBytes = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(CHUNK_SAMPLES * 2)

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBufBytes * 2
        )

        check(recorder.state == AudioRecord.STATE_INITIALIZED) {
            "Microphone could not be initialized. Check RECORD_AUDIO permission."
        }

        val shortBuffer = ShortArray(CHUNK_SAMPLES)
        val floatBuffer = FloatArray(CHUNK_SAMPLES)

        try {
            recorder.startRecording()
            while (currentCoroutineContext().isActive) {
                val read = recorder.read(shortBuffer, 0, shortBuffer.size)
                if (read > 0) {
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val sample = shortBuffer[i] / 32768.0f
                        floatBuffer[i] = sample
                        sumSq += sample * sample
                    }
                    val rms = sqrt(sumSq / read).toFloat().coerceIn(0f, 1f)
                    onAmplitude((rms * 3.5f).coerceIn(0f, 1f))
                    onChunk(floatBuffer, read)
                }
            }
        } finally {
            runCatching {
                if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    recorder.stop()
                }
            }
            recorder.release()
            onAmplitude(0f)
        }
    }
}
