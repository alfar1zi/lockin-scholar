package com.lockin.app.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SpeechTranscriptState(
    val isListening: Boolean = false,
    val isAvailable: Boolean = true,
    val livePartialText: String = "",
    val finalTranscript: String = "",
    val statusNote: String = ""
)

/**
 * Lifecycle-safe wrapper over Android on-device SpeechRecognizer (en-US).
 * Kept strictly separate from AudioRecord WAV capture so there is zero hardware mic contention.
 */
class EnglishSpeechTranscriber(private val context: Context) {

    private var recognizer: SpeechRecognizer? = null
    private val _state = MutableStateFlow(
        SpeechTranscriptState(isAvailable = SpeechRecognizer.isRecognitionAvailable(context))
    )
    val state: StateFlow<SpeechTranscriptState> = _state.asStateFlow()

    fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _state.value = _state.value.copy(
                isListening = false,
                isAvailable = false,
                statusNote = "Layanan pengenal suara (Google Speech) tidak aktif di perangkat ini. Rekaman DSP tetap berjalan penuh dan kamu bisa ketik ringkasan ucapan secara manual."
            )
            return
        }
        stopListening()
        runCatching {
            val sr = SpeechRecognizer.createSpeechRecognizer(context)
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.value = _state.value.copy(isListening = true, statusNote = "Mendengarkan Bahasa Inggris (en-US)...")
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    _state.value = _state.value.copy(isListening = false)
                }
                override fun onError(error: Int) {
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "Ucapan bahasa Inggris belum tertangkap jelas. Bicara lebih pelan & jelas."
                        SpeechRecognizer.ERROR_AUDIO -> "Mikrofon sedang digunakan proses lain."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "ASR membutuhkan paket suara offline en-US atau koneksi internet."
                        else -> "Pengenal suara berhenti (kode $error)."
                    }
                    _state.value = _state.value.copy(isListening = false, statusNote = msg)
                }
                override fun onResults(results: Bundle?) {
                    val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    val merged = listOf(_state.value.finalTranscript, best).filter { it.isNotBlank() }.joinToString(" ")
                    _state.value = _state.value.copy(
                        isListening = false,
                        livePartialText = "",
                        finalTranscript = merged,
                        statusNote = if (best.isNotBlank()) "Transkrip tertangkap." else "Tidak ada teks tertangkap."
                    )
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val part = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (part.isNotBlank()) {
                        _state.value = _state.value.copy(livePartialText = part)
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-US")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            recognizer = sr
            _state.value = _state.value.copy(isListening = true, livePartialText = "", statusNote = "Menyiapkan transkrip Inggris...")
            sr.startListening(intent)
        }.onFailure { err ->
            _state.value = _state.value.copy(
                isListening = false,
                statusNote = err.message ?: "Gagal memulai pengenal suara."
            )
        }
    }

    fun stopListening() {
        runCatching {
            recognizer?.stopListening()
            recognizer?.destroy()
        }
        recognizer = null
        _state.value = _state.value.copy(isListening = false)
    }

    fun setManualTranscript(text: String) {
        _state.value = _state.value.copy(finalTranscript = text, livePartialText = "")
    }

    fun clear() {
        stopListening()
        _state.value = SpeechTranscriptState(isAvailable = SpeechRecognizer.isRecognitionAvailable(context))
    }
}
