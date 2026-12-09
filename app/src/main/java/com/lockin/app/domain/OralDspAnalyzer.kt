package com.lockin.app.domain

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

data class OralDspMetrics(
    val speechDetected: Boolean = false,
    val signalQuality: String = "TIDAK TERDETEKSI", // BAIK, PELAN, CLIPPING, TIDAK TERDETEKSI
    val avgRmsDb: Double = -60.0,
    val peakRmsDb: Double = -60.0,
    val noiseFloorDb: Double = -60.0,
    val adaptiveThresholdDb: Double = -42.0,
    val clippingRatio: Float = 0f,
    val startDelaySec: Double = 0.0,
    val voicedRatio: Float = 0f,
    val activeSpeechSeconds: Double = 0.0,
    val speechRateSps: Float = 0f,
    val pitchVarianceHz: Double = 0.0,
    val medianPitchHz: Double = 0.0,
    val pausesOver3Sec: Int = 0,
    val pausesOver5Sec: Int = 0,
    val longestPauseSec: Double = 0.0,
    val fillerStretchCount: Int = 0,
    val stumbleCount: Int = 0,
    val structureScore: Int = 0,
    val weaknessTags: String = "",
    val coachingAdvice: String = "",
    val suggestedRating: String = "NO_SPEECH"
)

/**
 * Pure offline Digital Signal Processing analyzer for 16-bit mono PCM audio.
 * Computes adaptive noise-floor + harmonic VAD, clipping check, octave-safe normalized
 * autocorrelation F0 with parabolic sub-sample refinement, mid-utterance pauses (excluding
 * pre-speech reading delay), smoothed syllable-nucleus articulation rate, filler plateaus,
 * and active-window 3-part speech structure.
 */
object OralDspAnalyzer {

    fun analyzePcmSamples(samples: ShortArray, sampleRate: Int): OralDspMetrics {
        if (samples.size < sampleRate / 4 || sampleRate <= 0) {
            return OralDspMetrics(
                weaknessTags = "Rekaman terlalu singkat (<0.25d)",
                coachingAdvice = "Tekan Rekam dan bicara minimal 5-15 detik dengan jelas."
            )
        }

        val frameSize = (sampleRate / 40).coerceAtLeast(320) // ~25ms frames
        val frameCount = samples.size / frameSize
        if (frameCount < 6) {
            return OralDspMetrics(
                weaknessTags = "Frame audio kurang",
                coachingAdvice = "Pastikan mikrofon tidak tertutup dan rekam minimal beberapa kalimat."
            )
        }

        val frameDb = DoubleArray(frameCount)
        val frameZcr = DoubleArray(frameCount)
        var clippedSamples = 0

        for (f in 0 until frameCount) {
            val off = f * frameSize
            var mean = 0.0
            for (i in 0 until frameSize) {
                val raw = samples[off + i].toInt()
                if (abs(raw) >= 32400) clippedSamples++
                mean += raw.toDouble()
            }
            mean /= frameSize

            var sumSq = 0.0
            var zcr = 0
            var prev = samples[off].toDouble() - mean
            for (i in 0 until frameSize) {
                val centered = samples[off + i].toDouble() - mean
                sumSq += centered * centered
                if ((centered >= 0.0 && prev < 0.0) || (centered < 0.0 && prev >= 0.0)) zcr++
                prev = centered
            }
            val rms = sqrt(sumSq / frameSize).coerceAtLeast(1.0)
            frameDb[f] = 20.0 * log10(rms / 32768.0)
            frameZcr[f] = zcr.toDouble() / frameSize.toDouble()
        }

        val clippingRatio = clippedSamples.toFloat() / samples.size.toFloat()
        val sortedDb = frameDb.sortedArray()
        val p10Db = sortedDb[(frameCount * 0.10).toInt().coerceIn(0, frameCount - 1)]
        val veryQuiet = frameDb.filter { it < -48.0 }.sorted()
        val minQuietFrames = (frameCount * 0.08).toInt().coerceAtLeast(6)
        val noiseFloorDb = if (veryQuiet.size >= minQuietFrames) {
            veryQuiet[(veryQuiet.size * 0.25).toInt().coerceIn(0, veryQuiet.size - 1)]
        } else if (p10Db > -28.0) {
            // Continuous speech with no silent gap in the clip: do not mistake speech energy for room noise
            (p10Db - 14.0).coerceIn(-56.0, -34.0)
        } else {
            p10Db.coerceIn(-62.0, -30.0)
        }
        val peakRmsDb = sortedDb[(frameCount * 0.98).toInt().coerceIn(0, frameCount - 1)]
        val avgRmsDb = frameDb.average()

        // Adaptive threshold above true room floor + harmonic bypass for quiet mics in quiet rooms
        val adaptiveThreshDb = (noiseFloorDb + 8.5).coerceIn(-52.0, -18.0)

        val isVoiced = BooleanArray(frameCount)
        val rawPitches = DoubleArray(frameCount)
        var voicedFrames = 0

        for (f in 0 until frameCount) {
            val off = f * frameSize
            val frameLevel = frameDb[f]
            if (frameLevel >= -51.0) {
                val (f0, clarity) = estimateNormalizedPitch(samples, off, frameSize, sampleRate)
                val isClearHarmonic = clarity >= 0.44 && f0 in 65.0..400.0 && frameLevel >= maxOf(-50.0, noiseFloorDb + 4.5)
                val isEnergyVoice = frameLevel >= adaptiveThreshDb &&
                    ((clarity >= 0.36 && f0 in 65.0..400.0) || (frameLevel >= noiseFloorDb + 12.0 && frameZcr[f] in 0.02..0.30))
                if (isClearHarmonic || isEnergyVoice) {
                    isVoiced[f] = true
                    voicedFrames++
                    if (clarity >= 0.34 && f0 in 65.0..400.0) {
                        rawPitches[f] = f0
                    }
                }
            }
        }

        val frameMs = (frameSize.toDouble() / sampleRate.toDouble()) * 1000.0
        val activeSpeechSec = (voicedFrames * frameSize.toDouble()) / sampleRate.toDouble()
        val speechDetected = voicedFrames >= 4 && activeSpeechSec >= 0.35 && peakRmsDb > -50.0

        if (!speechDetected) {
            return OralDspMetrics(
                speechDetected = false,
                signalQuality = "TIDAK TERDETEKSI",
                avgRmsDb = avgRmsDb,
                peakRmsDb = peakRmsDb,
                noiseFloorDb = noiseFloorDb,
                adaptiveThresholdDb = adaptiveThreshDb,
                clippingRatio = clippingRatio,
                voicedRatio = (voicedFrames.toFloat() / frameCount.toFloat()).coerceIn(0f, 1f),
                suggestedRating = "NO_SPEECH",
                weaknessTags = "Suara tidak terdengar (Peak ${peakRmsDb.toInt()} dB, Floor ${noiseFloorDb.toInt()} dB)",
                coachingAdvice = "Dekatkan mikrofon atau periksa izin rekam; hanya terdengar suara latar/hening."
            )
        }

        val signalQuality = when {
            clippingRatio > 0.02f || peakRmsDb > -1.5 -> "CLIPPING"
            peakRmsDb < -35.0 -> "PELAN"
            else -> "BAIK"
        }

        val firstVoicedIdx = isVoiced.indexOfFirst { it }.coerceAtLeast(0)
        val lastVoicedIdx = isVoiced.indexOfLast { it }.coerceAtLeast(firstVoicedIdx)
        val startDelaySec = (firstVoicedIdx * frameMs) / 1000.0
        val activeSpanFrames = (lastVoicedIdx - firstVoicedIdx + 1).coerceAtLeast(1)
        val utteranceSpanSec = (activeSpanFrames * frameMs) / 1000.0
        val voicedRatio = (voicedFrames.toFloat() / activeSpanFrames.toFloat()).coerceIn(0f, 1f)

        // Mid-utterance pause measurement strictly inside [firstVoicedIdx..lastVoicedIdx]
        // so pre-speech prompt reading time never falsely triggers PAUSED_5S!
        var silentMs = 0.0
        var pausesOver3 = 0
        var pausesOver5 = 0
        var flag3 = false
        var flag5 = false
        var longestPause = 0.0
        for (f in firstVoicedIdx..lastVoicedIdx) {
            if (!isVoiced[f]) {
                silentMs += frameMs
                val silSec = silentMs / 1000.0
                if (silSec > longestPause) longestPause = silSec
                if (silSec >= 3.0 && !flag3) {
                    pausesOver3++
                    flag3 = true
                }
                if (silSec >= 5.0 && !flag5) {
                    pausesOver5++
                    flag5 = true
                }
            } else {
                silentMs = 0.0
                flag3 = false
                flag5 = false
            }
        }

        // 3-point median filter on valid harmonic F0 to eliminate octave glitches
        val validIdx = (firstVoicedIdx..lastVoicedIdx).filter { rawPitches[it] > 0.0 }
        val smoothedPitches = if (validIdx.size >= 3) {
            validIdx.mapIndexed { i, fIdx ->
                val window = listOfNotNull(
                    validIdx.getOrNull(i - 1)?.let { rawPitches[it] },
                    rawPitches[fIdx],
                    validIdx.getOrNull(i + 1)?.let { rawPitches[it] }
                ).sorted()
                window[window.size / 2]
            }
        } else {
            validIdx.map { rawPitches[it] }
        }

        val medianPitch = if (smoothedPitches.isNotEmpty()) {
            val s = smoothedPitches.sorted()
            s[s.size / 2]
        } else 0.0

        val pitchVarianceHz = if (smoothedPitches.size >= 4) {
            val meanP = smoothedPitches.average()
            sqrt(smoothedPitches.sumOf { (it - meanP) * (it - meanP) } / smoothedPitches.size)
        } else 0.0

        // Build per-frame median-smoothed F0 array for glitch-free filler plateau detection
        val smoothPitchArr = DoubleArray(frameCount)
        validIdx.forEachIndexed { i, fIdx ->
            smoothPitchArr[fIdx] = smoothedPitches[i]
        }
        val smoothDbForFiller = DoubleArray(frameCount) { f ->
            val a = frameDb[(f - 1).coerceAtLeast(0)]
            val b = frameDb[f]
            val c = frameDb[(f + 1).coerceAtMost(frameCount - 1)]
            (a + 2.0 * b + c) / 4.0
        }

        // Detect prolonged flat-pitch & flat-energy vowel filler plateaus (>= 520ms steady smoothed F0 & <5dB energy spread)
        var fillerStretches = 0
        var runFrames = 0
        var runPitchSum = 0.0
        var runMinDb = 0.0
        var runMaxDb = -99.0
        for (f in firstVoicedIdx..lastVoicedIdx) {
            val p = smoothPitchArr[f]
            val d = smoothDbForFiller[f]
            if (p > 0.0) {
                if (runFrames == 0) {
                    runPitchSum = p
                    runMinDb = d
                    runMaxDb = d
                    runFrames = 1
                } else {
                    val runMean = runPitchSum / runFrames
                    val nextMin = minOf(runMinDb, d)
                    val nextMax = maxOf(runMaxDb, d)
                    if (abs(p - runMean) <= 5.5 && (nextMax - nextMin) <= 5.5) {
                        runPitchSum += p
                        runMinDb = nextMin
                        runMaxDb = nextMax
                        runFrames++
                    } else {
                        if (runFrames * frameMs >= 520.0) fillerStretches++
                        runPitchSum = p
                        runMinDb = d
                        runMaxDb = d
                        runFrames = 1
                    }
                }
            } else {
                if (runFrames * frameMs >= 520.0) fillerStretches++
                runFrames = 0
            }
        }
        if (runFrames * frameMs >= 520.0) fillerStretches++

        // Detect micro-stumbles ("terbata-bata"): short speech fragments (120..550ms) interrupted by 450..2200ms stalls
        var stumbleCount = 0
        var curVoiceMs = 0.0
        var curGapMs = 0.0
        var hadShortFragment = false
        for (f in firstVoicedIdx..lastVoicedIdx) {
            if (isVoiced[f]) {
                if (curGapMs in 450.0..2200.0 && hadShortFragment) {
                    stumbleCount++
                    hadShortFragment = false
                }
                curGapMs = 0.0
                curVoiceMs += frameMs
            } else {
                if (curVoiceMs in 120.0..550.0) {
                    hadShortFragment = true
                } else if (curVoiceMs > 550.0) {
                    hadShortFragment = false
                }
                curVoiceMs = 0.0
                curGapMs += frameMs
            }
        }

        // Smoothed 3-frame energy envelope for syllable-nucleus peaks (min 120ms = ~5 frames separation)
        val smoothDb = DoubleArray(frameCount) { f ->
            val a = frameDb[(f - 1).coerceAtLeast(0)]
            val b = frameDb[f]
            val c = frameDb[(f + 1).coerceAtMost(frameCount - 1)]
            (a + 2.0 * b + c) / 4.0
        }
        var syllablePeaks = 0
        var lastPeakFrame = -10
        val minPeakGapFrames = (120.0 / frameMs).toInt().coerceAtLeast(3)
        val sylGateDb = (adaptiveThreshDb + 2.5).coerceAtMost(-20.0)
        for (f in (firstVoicedIdx + 1) until lastVoicedIdx) {
            if (isVoiced[f] &&
                (f - lastPeakFrame) >= minPeakGapFrames &&
                smoothDb[f] >= sylGateDb &&
                smoothDb[f] >= smoothDb[f - 1] &&
                smoothDb[f] >= smoothDb[f + 1]
            ) {
                val localValley = minOf(
                    smoothDb[(f - 2).coerceAtLeast(firstVoicedIdx)],
                    smoothDb[(f + 2).coerceAtMost(lastVoicedIdx)]
                )
                if (smoothDb[f] - localValley >= 1.8 || f == firstVoicedIdx + 1) {
                    syllablePeaks++
                    lastPeakFrame = f
                }
            }
        }
        val activeTimeForSps = activeSpeechSec.coerceAtLeast(0.8)
        val sps = (syllablePeaks.coerceAtLeast(1).toDouble() / activeTimeForSps).toFloat().coerceIn(0.6f, 8.0f)

        // 3-part structural contour strictly across active utterance [firstVoicedIdx..lastVoicedIdx]
        val q1End = firstVoicedIdx + (activeSpanFrames * 0.24).toInt().coerceAtLeast(1)
        val q3Start = firstVoicedIdx + (activeSpanFrames * 0.76).toInt().coerceAtMost(activeSpanFrames - 1)
        val openVoiced = (firstVoicedIdx until q1End).count { isVoiced[it] }.toDouble() / (q1End - firstVoicedIdx).coerceAtLeast(1)
        val bodyVoiced = (q1End until q3Start).count { isVoiced[it] }.toDouble() / (q3Start - q1End).coerceAtLeast(1)
        val closeVoiced = (q3Start..lastVoicedIdx).count { isVoiced[it] }.toDouble() / (lastVoicedIdx - q3Start + 1).coerceAtLeast(1)

        val closeRms = (q3Start..lastVoicedIdx).filter { isVoiced[it] }.map { frameDb[it] }.average().takeIf { !it.isNaN() } ?: -60.0
        val bodyRms = (q1End until q3Start).filter { isVoiced[it] }.map { frameDb[it] }.average().takeIf { !it.isNaN() } ?: avgRmsDb
        val fadingEndingPenalty = if (closeRms < bodyRms - 8.5) 10 else 0

        val structureScore = (
            ((openVoiced.coerceAtMost(0.75) / 0.75) * 30.0) +
                ((bodyVoiced.coerceAtMost(0.80) / 0.80) * 40.0) +
                ((closeVoiced.coerceAtMost(0.70) / 0.70) * 30.0) -
                fadingEndingPenalty -
                (pausesOver5 * 8)
            ).toInt().coerceIn(15, 98)

        val tags = mutableListOf<String>()
        val tips = mutableListOf<String>()
        if (signalQuality == "CLIPPING") {
            tags.add("Mikrofon clipping")
            tips.add("Jauhkan mikrofon sedikit 10-15 cm agar suara tidak pecah.")
        } else if (signalQuality == "PELAN") {
            tags.add("Volume pelan (${peakRmsDb.toInt()} dB)")
            tips.add("Dekatkan mikrofon atau proyeksikan suara lebih lantang saat presentasi.")
        }
        if (startDelaySec >= 4.0) {
            tags.add("Lambat memulai (${"%.1f".format(startDelaySec)}d)")
            tips.add("Langsung mulai dalam 2 detik pertama: 'First, identify the given constraint...'.")
        }
        if (smoothedPitches.size >= 4 && pitchVarianceHz < 11.5) {
            tags.add("Intonasi datar (${pitchVarianceHz.toInt()} Hz)")
            tips.add("Naikkan nada saat menyebut kata penghubung ('Therefore', 'Because') dan turunkan tegas pada angka akhir.")
        }
        if (pausesOver5 > 0) {
            tags.add("Jeda >5d (${pausesOver5}x, maks ${"%.1f".format(longestPause)}d)")
            tips.add("Hindari hening >5 detik di tengah penjelasan dengan frasa jembatan 'Let me check the boundary condition...' sambil menulis.")
        } else if (pausesOver3 > 0) {
            tags.add("Jeda berpikir ${pausesOver3}x >3d")
            tips.add("Kurangi jeda ragu >3 detik dengan membaca kondisi awal soal secara lisan.")
        }
        if (fillerStretches >= 2) {
            tags.add("Gumaman/filler panjang (${fillerStretches}x)")
            tips.add("Ganti 'hmm/eee' dengan jeda napas diam 0.5 detik lalu baca frasa jembatan di layar ('Let me organize the next step...').")
        }
        if (stumbleCount >= 3) {
            tags.add("Terbata-bata (${stumbleCount}x)")
            tips.add("Pelankan tempo dan ikuti 3 baris kerangka (1. Buka -> 2. Langkah -> 3. Hasil) agar kalimat tidak terputus.")
        }
        if (closeVoiced < 0.25 || fadingEndingPenalty > 0) {
            tags.add("Penutup melemah")
            tips.add("Akhiri dengan volume mantap: 'Therefore, the solution is...' sebelum menekan Selesai.")
        }
        if (sps < 1.8f) {
            tags.add("Artikulasi lambat (${"%.1f".format(sps)} sps)")
            tips.add("Latih pelafalan frasa transisi Inggris agar alur tidak tersendat.")
        } else if (sps > 5.4f) {
            tags.add("Terlalu cepat (${"%.1f".format(sps)} sps)")
            tips.add("Perlambat pada simbol matematika dan indeks variabel agar mudah dipahami pewawancara.")
        }

        if (tips.isEmpty()) {
            tips.add("Artikulasi jelas (${"%.1f".format(sps)} sps), intonasi hidup (${pitchVarianceHz.toInt()} Hz), struktur 3 bagian terjaga.")
        }

        val rating = when {
            pausesOver5 > 0 -> "PAUSED_5S"
            utteranceSpanSec < 8.0 || activeSpeechSec < 4.5 -> "TOO_SHORT"
            structureScore < 58 || (smoothedPitches.size >= 4 && pitchVarianceHz < 11.5) || fillerStretches >= 3 || stumbleCount >= 4 -> "NEEDS_POLISH"
            else -> "SMOOTH"
        }

        return OralDspMetrics(
            speechDetected = true,
            signalQuality = signalQuality,
            avgRmsDb = avgRmsDb,
            peakRmsDb = peakRmsDb,
            noiseFloorDb = noiseFloorDb,
            adaptiveThresholdDb = adaptiveThreshDb,
            clippingRatio = clippingRatio,
            startDelaySec = startDelaySec,
            voicedRatio = voicedRatio,
            activeSpeechSeconds = activeSpeechSec,
            speechRateSps = sps,
            pitchVarianceHz = pitchVarianceHz,
            medianPitchHz = medianPitch,
            pausesOver3Sec = pausesOver3,
            pausesOver5Sec = pausesOver5,
            longestPauseSec = longestPause,
            fillerStretchCount = fillerStretches,
            stumbleCount = stumbleCount,
            structureScore = structureScore,
            weaknessTags = tags.joinToString(" | ").ifBlank { "Stabil & jelas" },
            coachingAdvice = tips.joinToString(" "),
            suggestedRating = rating
        )
    }

    /**
     * Fast two-stage McLeod-style normalized autocorrelation (coarse step=2 + local fine refinement
     * + parabolic peak interpolation) with first-peak octave protection.
     * Returns Pair(f0Hz, normalizedClarity [0..1]).
     */
    fun estimateNormalizedPitch(samples: ShortArray, off: Int, len: Int, sampleRate: Int): Pair<Double, Double> {
        val minLag = (sampleRate / 380).coerceAtLeast(16)
        val maxLag = (sampleRate / 70).coerceAtMost(len - 4)
        if (maxLag <= minLag) return 0.0 to 0.0

        var mean = 0.0
        for (i in 0 until len) mean += samples[off + i].toDouble()
        mean /= len

        val centered = DoubleArray(len) { samples[off + it].toDouble() - mean }
        fun nsdfAt(lag: Int): Double {
            var cross = 0.0
            var sqA = 0.0
            var sqB = 0.0
            val limit = len - lag
            for (i in 0 until limit) {
                val a = centered[i]
                val b = centered[i + lag]
                cross += a * b
                sqA += a * a
                sqB += b * b
            }
            val denom = sqA + sqB
            return if (denom > 1e-6) (2.0 * cross) / denom else 0.0
        }

        // Coarse pass (step = 2) halves CPU cost on long recordings
        val nsdf = DoubleArray(maxLag + 1)
        var maxPeak = 0.0
        var lag = minLag
        while (lag <= maxLag) {
            val v = nsdfAt(lag)
            nsdf[lag] = v
            if (v > maxPeak) maxPeak = v
            lag += 2
        }
        if (maxPeak < 0.34) return 0.0 to maxPeak

        val threshold = maxPeak * 0.85
        var chosenCoarse = -1
        var c = minLag + 2
        while (c <= maxLag - 2) {
            val cur = nsdf[c]
            if (cur >= threshold && cur >= nsdf[c - 2] && cur >= nsdf[c + 2]) {
                chosenCoarse = c
                break
            }
            c += 2
        }
        if (chosenCoarse < 0) {
            chosenCoarse = (minLag..maxLag step 2).maxByOrNull { nsdf[it] } ?: return 0.0 to 0.0
        }

        // Fine local pass around chosenCoarse (-2..+2) + parabolic sub-sample interpolation
        val lo = (chosenCoarse - 2).coerceAtLeast(minLag)
        val hi = (chosenCoarse + 2).coerceAtMost(maxLag)
        var bestLag = chosenCoarse
        var bestVal = nsdf[chosenCoarse]
        for (k in lo..hi) {
            val v = if (nsdf[k] != 0.0) nsdf[k] else nsdfAt(k).also { nsdf[k] = it }
            if (v > bestVal) {
                bestVal = v
                bestLag = k
            }
        }

        var refinedLag = bestLag.toDouble()
        if (bestLag > minLag && bestLag < maxLag) {
            val left = if (nsdf[bestLag - 1] != 0.0) nsdf[bestLag - 1] else nsdfAt(bestLag - 1)
            val right = if (nsdf[bestLag + 1] != 0.0) nsdf[bestLag + 1] else nsdfAt(bestLag + 1)
            val denom = (left - 2.0 * bestVal + right)
            if (abs(denom) > 1e-6) {
                val shift = (0.5 * (left - right) / denom).coerceIn(-0.5, 0.5)
                refinedLag += shift
            }
        }
        return (sampleRate.toDouble() / refinedLag) to bestVal
    }
}
