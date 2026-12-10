package com.lockin.app.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
 * Lifecycle-safe continuous-listening wrapper over Android on-device SpeechRecognizer (en-US).
 * Tolerates long thinking pauses ("hmmm...", "eeee...") via extended silence thresholds and
 * automatic re-arming until the user explicitly stops, and commits livePartialText on stop so
 * trailing phrases are never dropped.
 */
class EnglishSpeechTranscriber(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    @Volatile private var wantContinuousListening = false
    private var busyRetryCount = 0
    private var restartRunnable: Runnable? = null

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
        wantContinuousListening = true
        busyRetryCount = 0
        launchSession()
    }

    private fun launchSession() {
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        restartRunnable = null
        destroyRecognizerOnly()
        runCatching {
            val sr = SpeechRecognizer.createSpeechRecognizer(context)
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    busyRetryCount = 0
                    _state.value = _state.value.copy(
                        isListening = true,
                        statusNote = "Mendengarkan Bahasa Inggris (en-US, toleran jeda berpikir)..."
                    )
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    // Keep active state if continuous mode will auto-rearm after results
                    if (!wantContinuousListening) {
                        _state.value = _state.value.copy(isListening = false)
                    }
                }
                override fun onError(error: Int) {
                    val isTransientPause = error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_NO_MATCH
                    if (wantContinuousListening && isTransientPause) {
                        commitLivePartialIfAny()
                        _state.value = _state.value.copy(
                            isListening = true,
                            statusNote = "Menunggu kalimat lanjutanmu... (ambil napas, lanjutkan)"
                        )
                        scheduleRearm(320L)
                        return
                    }
                    if (wantContinuousListening && error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                        busyRetryCount++
                        if (busyRetryCount <= 4) {
                            _state.value = _state.value.copy(
                                isListening = true,
                                statusNote = "Layanan suara sedang sibuk, mencoba ulang ($busyRetryCount/4)..."
                            )
                            scheduleRearm(650L * busyRetryCount)
                            return
                        }
                        wantContinuousListening = false
                        _state.value = _state.value.copy(
                            isListening = false,
                            statusNote = "Pengenal suara sibuk. Tutup aplikasi perekam lain atau ketik ringkasan ucapan secara manual."
                        )
                        return
                    }
                    wantContinuousListening = false
                    commitLivePartialIfAny()
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "Ucapan bahasa Inggris belum tertangkap jelas. Bicara lebih pelan & jelas."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Belum ada ucapan terdengar. Tekan Tangkap lagi saat siap."
                        SpeechRecognizer.ERROR_AUDIO -> "Mikrofon sedang digunakan proses lain."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "ASR membutuhkan paket suara offline en-US atau koneksi internet."
                        else -> "Pengenal suara berhenti (kode $error)."
                    }
                    _state.value = _state.value.copy(isListening = false, statusNote = msg)
                }
                override fun onResults(results: Bundle?) {
                    val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
                    val cur = _state.value
                    val addition = best.ifBlank { cur.livePartialText.trim() }
                    val merged = listOf(cur.finalTranscript, addition).filter { it.isNotBlank() }.joinToString(" ")
                    _state.value = cur.copy(
                        isListening = wantContinuousListening,
                        livePartialText = "",
                        finalTranscript = merged,
                        statusNote = if (wantContinuousListening) "Transkrip tertangkap · terus mendengarkan..." else if (addition.isNotBlank()) "Transkrip tertangkap." else "Tidak ada teks tertangkap."
                    )
                    if (wantContinuousListening) {
                        scheduleRearm(280L)
                    }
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
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 5000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3800L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 15000L)
            }
            recognizer = sr
            _state.value = _state.value.copy(isListening = true, livePartialText = "", statusNote = "Menyiapkan transkrip Inggris...")
            sr.startListening(intent)
        }.onFailure { err ->
            wantContinuousListening = false
            _state.value = _state.value.copy(
                isListening = false,
                statusNote = err.message ?: "Gagal memulai pengenal suara."
            )
        }
    }

    private fun scheduleRearm(delayMs: Long) {
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            if (wantContinuousListening) launchSession()
        }
        restartRunnable = r
        mainHandler.postDelayed(r, delayMs)
    }

    private fun commitLivePartialIfAny() {
        val cur = _state.value
        val partial = cur.livePartialText.trim()
        if (partial.isNotBlank()) {
            val merged = listOf(cur.finalTranscript, partial).filter { it.isNotBlank() }.joinToString(" ")
            _state.value = cur.copy(finalTranscript = merged, livePartialText = "")
        }
    }

    private fun destroyRecognizerOnly() {
        runCatching {
            recognizer?.stopListening()
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }

    fun stopListening() {
        wantContinuousListening = false
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        restartRunnable = null
        commitLivePartialIfAny()
        destroyRecognizerOnly()
        _state.value = _state.value.copy(isListening = false)
    }

    fun setManualTranscript(text: String) {
        _state.value = _state.value.copy(finalTranscript = text, livePartialText = "")
    }

    fun clear() {
        wantContinuousListening = false
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        restartRunnable = null
        destroyRecognizerOnly()
        _state.value = SpeechTranscriptState(isAvailable = SpeechRecognizer.isRecognitionAvailable(context))
    }
}
