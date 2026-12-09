package com.lockin.app.service

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import com.lockin.app.domain.OralDspAnalyzer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.log10
import kotlin.math.sqrt

data class OralMeterState(
    val isRecording: Boolean = false,
    val elapsedSec: Int = 0,
    val currentRmsDb: Double = -60.0,
    val currentSilenceSec: Double = 0.0,
    val stallCueIndex: Int = 0,
    val isStallRescueActive: Boolean = false,
    val pausesOver5Sec: Int = 0,
    val longestPauseSec: Double = 0.0,
    val liveSignalLabel: String = "SIAP", // TERDENGAR, TERLALU PELAN, CLIPPING, JEDA
    val waveformBars: List<Float> = List(24) { 0.05f }
)

data class OralRecordingResult(
    val filePath: String,
    val durationSeconds: Int,
    val pausesOver5Sec: Int,
    val longestPauseSec: Double,
    val avgRmsDb: Double,
    val voicedRatio: Float = 0f,
    val speechRateSps: Float = 0f,
    val pitchVarianceHz: Double = 0.0,
    val structureScore: Int = 0,
    val weaknessTags: String = "",
    val coachingAdvice: String = "",
    val suggestedRating: String,
    val speechDetected: Boolean,
    val dspMetrics: com.lockin.app.domain.OralDspMetrics = com.lockin.app.domain.OralDspMetrics()
)

class OralAudioRecorder(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var recordJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var player: MediaPlayer? = null

    private val _meter = MutableStateFlow(OralMeterState())
    val meter: StateFlow<OralMeterState> = _meter.asStateFlow()

    @Volatile private var currentFile: File? = null
    @Volatile private var startEpoch: Long = 0L
    @Volatile private var activeSampleRate: Int = 16000
    private val recordingActive = AtomicBoolean(false)

    private fun audioDir(): File = File(context.filesDir, "audio").apply { mkdirs() }

    @SuppressLint("MissingPermission")
    fun startRecording(): String {
        stopPlayback()
        // Probe universally hardware-supported sample rates (16kHz -> 44.1kHz -> 22.05kHz) and both VOICE_RECOGNITION & MIC sources
        var rec: AudioRecord? = null
        var chosenRate = 16000
        var chosenMinBuf = 4096
        val rates = intArrayOf(16000, 44100, 22050)
        val sources = intArrayOf(MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC)
        outer@ for (rate in rates) {
            val minBuf = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) continue
            val bufSize = minBuf.coerceAtLeast(4096)
            for (src in sources) {
                val candidate = runCatching {
                    AudioRecord(src, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufSize * 2)
                }.getOrNull()
                if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                    rec = candidate
                    chosenRate = rate
                    chosenMinBuf = bufSize
                    break@outer
                } else {
                    runCatching { candidate?.release() }
                }
            }
        }
        val activeRec = rec ?: error("Mikrofon gagal diinisialisasi pada semua sample rate.")
        val sampleRate = chosenRate
        val minBuf = chosenMinBuf
        activeSampleRate = sampleRate

        val outFile = File(audioDir(), "oral_${UUID.randomUUID()}.wav")
        currentFile = outFile
        startEpoch = System.currentTimeMillis()
        recordingActive.set(true)
        _meter.value = OralMeterState(isRecording = true, liveSignalLabel = "MENDENGARKAN")

        audioRecord = activeRec
        activeRec.startRecording()

        recordJob = scope.launch {
            val shortBuf = ShortArray(minBuf / 2)
            val pcmOut = FileOutputStream(outFile)
            pcmOut.write(ByteArray(44))

            var totalAudioBytes = 0L
            var hasSpokenOnce = false
            var preSpeechSilentMs = 0.0
            var silentMs = 0.0
            var flatFillerMs = 0.0
            var prevSpeakingDb = -60.0
            var stallCueIndex = 0
            var wasRescuing = false
            var pausesOver5 = 0
            var pauseFlagged = false
            var longestPause = 0.0
            var dynamicFloorDb = -52.0
            val recentDbWindow = ArrayDeque<Double>(40)
            val bars = MutableList(24) { 0.05f }

            try {
                while (recordingActive.get() && isActive && activeRec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    val read = activeRec.read(shortBuf, 0, shortBuf.size)
                    if (read > 0) {
                        val byteBuf = ByteBuffer.allocate(read * 2).order(ByteOrder.LITTLE_ENDIAN)
                        var sumSq = 0.0
                        var clipped = 0
                        for (i in 0 until read) {
                            val s = shortBuf[i]
                            if (kotlin.math.abs(s.toInt()) >= 32400) clipped++
                            byteBuf.putShort(s)
                            sumSq += s.toDouble() * s.toDouble()
                        }
                        pcmOut.write(byteBuf.array())
                        totalAudioBytes += read * 2

                        val rms = sqrt(sumSq / read).coerceAtLeast(1.0)
                        val db = 20.0 * log10(rms / 32768.0)

                        // Rolling 15th-percentile ambient room floor adapts cleanly even in AC/fan rooms (> -36 dB)
                        if (recentDbWindow.size >= 40) recentDbWindow.removeFirst()
                        recentDbWindow.addLast(db)
                        if (recentDbWindow.size >= 8) {
                            val sorted = recentDbWindow.sorted()
                            val p15 = sorted[(sorted.size * 0.15).toInt().coerceIn(0, sorted.lastIndex)]
                            dynamicFloorDb = ((dynamicFloorDb * 0.85) + (p15 * 0.15)).coerceIn(-60.0, -20.0)
                        } else if (db < dynamicFloorDb) {
                            dynamicFloorDb = (dynamicFloorDb * 0.72) + (db * 0.28)
                        }
                        val vadThreshold = (dynamicFloorDb + 7.5).coerceIn(-48.0, -14.0)

                        val chunkMs = (read.toDouble() / sampleRate.toDouble()) * 1000.0
                        val speakingNow = db >= vadThreshold
                        if (!speakingNow) {
                            flatFillerMs = 0.0
                            if (hasSpokenOnce) {
                                silentMs += chunkMs
                                val silSec = silentMs / 1000.0
                                if (silSec > longestPause) longestPause = silSec
                                if (silSec >= 5.0 && !pauseFlagged) {
                                    pausesOver5++
                                    pauseFlagged = true
                                }
                            } else {
                                preSpeechSilentMs += chunkMs
                            }
                        } else {
                            // Detect prolonged flat RMS vocal-filler stalls ("hmmm...", "eeee...") with <2.5 dB modulation
                            if (kotlin.math.abs(db - prevSpeakingDb) <= 2.5 && prevSpeakingDb >= vadThreshold) {
                                flatFillerMs += chunkMs
                            } else {
                                flatFillerMs = 0.0
                            }
                            prevSpeakingDb = db
                            hasSpokenOnce = true
                            preSpeechSilentMs = 0.0
                            silentMs = 0.0
                            pauseFlagged = false
                        }

                        val rescueNow = (silentMs >= 2000.0) || (!hasSpokenOnce && preSpeechSilentMs >= 3000.0) || (flatFillerMs >= 1600.0)
                        if (rescueNow && !wasRescuing) {
                            stallCueIndex++
                        }
                        wasRescuing = rescueNow

                        val signalLbl = when {
                            clipped > read / 25 -> "CLIPPING"
                            flatFillerMs >= 1600.0 -> "GUMAMAN (HMM/EEE)"
                            speakingNow && db >= dynamicFloorDb + 10.0 -> "TERDENGAR ✓"
                            speakingNow -> "PELAN"
                            silentMs >= 3000.0 -> "JEDA PANJANG"
                            else -> "MENDENGARKAN"
                        }

                        val normBar = ((db + 55.0) / 45.0).toFloat().coerceIn(0.05f, 1.0f)
                        bars.removeAt(0)
                        bars.add(normBar)

                        _meter.value = OralMeterState(
                            isRecording = true,
                            elapsedSec = ((System.currentTimeMillis() - startEpoch) / 1000L).toInt(),
                            currentRmsDb = db,
                            currentSilenceSec = maxOf(silentMs, if (!hasSpokenOnce) preSpeechSilentMs else 0.0) / 1000.0,
                            stallCueIndex = stallCueIndex,
                            isStallRescueActive = rescueNow,
                            pausesOver5Sec = pausesOver5,
                            longestPauseSec = longestPause,
                            liveSignalLabel = signalLbl,
                            waveformBars = bars.toList()
                        )
                    }
                }
            } finally {
                pcmOut.flush()
                pcmOut.close()
                writeWavHeader(outFile, totalAudioBytes, sampleRate, 1, 16)
            }
        }
        return outFile.absolutePath
    }

    fun discardRecording() {
        val file = currentFile
        val rec = audioRecord
        val job = recordJob
        audioRecord = null
        recordJob = null
        currentFile = null
        recordingActive.set(false)
        runCatching { rec?.stop() }
        runCatching { rec?.release() }
        job?.cancel()
        _meter.value = OralMeterState(isRecording = false)
        if (file != null) {
            scope.launch { runCatching { file.delete() } }
        }
    }

    suspend fun stopRecording(): OralRecordingResult? = withContext(Dispatchers.Default) {
        val file = currentFile ?: return@withContext null
        val rec = audioRecord
        val job = recordJob
        audioRecord = null
        recordJob = null
        recordingActive.set(false)

        runCatching { rec?.stop() }
        runCatching { rec?.release() }
        withTimeoutOrNull(1800L) { job?.join() }

        val durSec = ((System.currentTimeMillis() - startEpoch) / 1000L).toInt().coerceAtLeast(1)
        val dsp = analyzeWavFile(file, activeSampleRate)

        _meter.value = OralMeterState(isRecording = false)
        currentFile = null

        OralRecordingResult(
            filePath = file.absolutePath,
            durationSeconds = durSec,
            pausesOver5Sec = dsp.pausesOver5Sec,
            longestPauseSec = dsp.longestPauseSec,
            avgRmsDb = dsp.avgRmsDb,
            voicedRatio = dsp.voicedRatio,
            speechRateSps = dsp.speechRateSps,
            pitchVarianceHz = dsp.pitchVarianceHz,
            structureScore = dsp.structureScore,
            weaknessTags = dsp.weaknessTags,
            coachingAdvice = dsp.coachingAdvice,
            suggestedRating = dsp.suggestedRating,
            speechDetected = dsp.speechDetected,
            dspMetrics = dsp
        )
    }

    private fun analyzeWavFile(file: File, fallbackRate: Int): com.lockin.app.domain.OralDspMetrics {
        if (!file.exists() || file.length() <= 44L) return com.lockin.app.domain.OralDspMetrics()
        return runCatching {
            val bytes = file.readBytes()
            val headerRate = ByteBuffer.wrap(bytes, 24, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val sampleRate = if (headerRate in 8000..48000) headerRate else fallbackRate
            val sampleCount = (bytes.size - 44) / 2
            val bb = ByteBuffer.wrap(bytes, 44, sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
            val samples = ShortArray(sampleCount) { bb.short }
            OralDspAnalyzer.analyzePcmSamples(samples, sampleRate)
        }.getOrDefault(com.lockin.app.domain.OralDspMetrics())
    }

    fun play(path: String, onCompleted: () -> Unit) {
        stopPlayback()
        runCatching {
            player = MediaPlayer().apply {
                setDataSource(path)
                prepare()
                setOnCompletionListener {
                    stopPlayback()
                    onCompleted()
                }
                start()
            }
        }.onFailure { onCompleted() }
    }

    fun stopPlayback() {
        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
    }

    companion object {
        fun buildWavHeaderBytes(totalAudioLen: Long, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
            val byteRate = sampleRate * channels * bitsPerSample / 8
            val totalDataLen = totalAudioLen + 36
            val out = ByteArrayOutputStream(44)
            out.write("RIFF".toByteArray())
            out.write(intToLittleEndian(totalDataLen.toInt()))
            out.write("WAVE".toByteArray())
            out.write("fmt ".toByteArray())
            out.write(intToLittleEndian(16))
            out.write(shortToLittleEndian(1))
            out.write(shortToLittleEndian(channels.toShort()))
            out.write(intToLittleEndian(sampleRate))
            out.write(intToLittleEndian(byteRate))
            out.write(shortToLittleEndian((channels * bitsPerSample / 8).toShort()))
            out.write(shortToLittleEndian(bitsPerSample.toShort()))
            out.write("data".toByteArray())
            out.write(intToLittleEndian(totalAudioLen.toInt()))
            return out.toByteArray()
        }

        private fun intToLittleEndian(v: Int): ByteArray =
            ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()

        private fun shortToLittleEndian(v: Short): ByteArray =
            ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v).array()

        private fun writeWavHeader(file: File, totalAudioBytes: Long, sampleRate: Int, channels: Int, bitsPerSample: Int) {
            if (!file.exists()) return
            runCatching {
                RandomAccessFile(file, "rw").use { raf ->
                    raf.seek(0)
                    raf.write(buildWavHeaderBytes(totalAudioBytes, sampleRate, channels, bitsPerSample))
                }
            }
        }
    }
}
