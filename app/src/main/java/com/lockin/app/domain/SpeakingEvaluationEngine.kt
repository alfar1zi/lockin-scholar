package com.lockin.app.domain

import kotlin.math.roundToInt

data class SpeakingSubSkillDiagnosis(
    val code: String,
    val title: String,
    val status: String,      // "KUAT", "CUKUP", "KURANG"
    val metricLabel: String,
    val diagnosis: String,
    val howToFix: String
)

data class SpeakingFullAudit(
    val overallScore: Int,
    val estimatedBand: Double,
    val signalQuality: String,
    val transcriptWordCount: Int,
    val detectedSpokenFillers: List<String>,
    val detectedTransitions: List<String>,
    val matchedTopicKeywords: List<String>,
    val subSkills: List<SpeakingSubSkillDiagnosis>,
    val primaryWeaknessTag: String,
    val summaryAdvice: String,
    val microInefficiencies: List<String> = emptyList(),
    val targetBandRoadmap: List<String> = emptyList()
)

/**
 * 8-Factor Speaking Audit combining raw PCM Acoustic DSP (OralDspMetrics)
 * with optional English spoken transcript analysis (from Android SpeechRecognizer or notes):
 * 1) Kejernihan & Level Mikrofon (SNR / Clipping)
 * 2) Kelancaran & Anti-Jeda Panjang (>3d / >5d)
 * 3) Anti-Filler & Anti-Terbata-bata (Akustik hmm/eee + Stumble + Transkrip um/uh/like)
 * 4) Intonasi & Penekanan Vokal (F0 Variance)
 * 5) Tempo Artikulasi (Syllables/sec & WPM)
 * 6) Struktur 3 Bagian (Pembuka -> Inti -> Penutup)
 * 7) Respons Mulai Bicara (Start Delay)
 * 8) Isi, Relevansi & Penanda Transisi Inggris (Diskursus)
 */
object SpeakingEvaluationEngine {

    private val spokenFillerPatterns = listOf(
        "uh", "uhh", "um", "umm", "hmm", "hmmm", "erm", "eee", "ehh",
        "like", "basically", "actually", "you know", "i mean", "sort of", "kind of"
    )

    private val spokenTransitions = listOf(
        "first", "firstly", "second", "secondly", "next", "then", "because", "since",
        "however", "although", "whereas", "for example", "for instance",
        "therefore", "consequently", "so that", "finally", "to conclude", "overall"
    )

    fun evaluate(
        dsp: OralDspMetrics,
        promptText: String = "",
        transcript: String = "",
        durationSeconds: Int = dsp.activeSpeechSeconds.roundToInt().coerceAtLeast(1),
        expectedNumericAnswer: Double? = null,
        solutionSteps: List<String> = emptyList()
    ): SpeakingFullAudit {
        val cleanTx = transcript.trim()
        val lowerTx = cleanTx.lowercase()
        val txWords = if (cleanTx.isBlank()) emptyList() else Regex("[a-zA-Z0-9']+").findAll(lowerTx).map { it.value }.toList()
        val txWordCount = txWords.size

        val foundFillers = if (txWordCount == 0) emptyList() else {
            spokenFillerPatterns.mapNotNull { pat ->
                val count = Regex("\\b${Regex.escape(pat)}\\b").findAll(lowerTx).count()
                if (count > 0) "$pat (${count}x)" else null
            }
        }
        val totalTxFillers = if (txWordCount == 0) 0 else {
            spokenFillerPatterns.sumOf { pat -> Regex("\\b${Regex.escape(pat)}\\b").findAll(lowerTx).count() }
        }

        val foundTransitions = if (txWordCount == 0) emptyList() else {
            spokenTransitions.filter { tr -> Regex("\\b${Regex.escape(tr)}\\b").containsMatchIn(lowerTx) }
        }

        val promptKeywords = Regex("[a-zA-Z]{4,}").findAll(promptText.lowercase())
            .map { it.value }
            .filter { it !in setOf("that", "this", "with", "from", "what", "your", "have", "about", "into", "explain", "describe", "should", "solve", "find", "calculate", "compute", "determine", "untuk", "dengan", "yang", "dari", "pada", "hitung", "tentukan", "jelaskan") }
            .distinct()
            .take(10)
            .toList()
        val matchedKeywords = if (txWordCount == 0) emptyList() else {
            promptKeywords.filter { kw -> Regex("\\b${Regex.escape(kw)}\\w*\\b").containsMatchIn(lowerTx) }
        }

        // Verify Oral Math final answer or key step alignment when transcript & expectedNumericAnswer are provided
        // Require matched number to appear near a conclusion cue or in the final half of the transcript so echoing prompt numbers isn't falsely accepted
        val oralMathAnswerChecked = expectedNumericAnswer != null && txWordCount > 0
        val oralMathAnswerMatched = if (expectedNumericAnswer != null && txWordCount > 0) {
            val normalizedTx = AnswerEvaluator.spokenMathToSymbolic(cleanTx)
            val tol = maxOf(0.05, kotlin.math.abs(expectedNumericAnswer) * 0.02)
            val parsedTail = AnswerEvaluator.parseMathNumber(cleanTx)
            val tailMatches = parsedTail != null && kotlin.math.abs(parsedTail - expectedNumericAnswer) <= tol
            val tailHalf = normalizedTx.substring((normalizedTx.length / 2).coerceAtMost(normalizedTx.length))
            val conclusionCue = Regex("(?i)\\b(is|equals|equal|gives|answer|result|therefore|thus|so|get|final|becomes|value)\\b").containsMatchIn(lowerTx)
            val tailNumberMatches = Regex("-?\\d+(?:\\.\\d+)?(?:/\\d+)?").findAll(tailHalf).any { m ->
                val v = AnswerEvaluator.parseMathNumber(m.value)
                v != null && kotlin.math.abs(v - expectedNumericAnswer) <= tol
            }
            val anyCueNumberMatches = conclusionCue && Regex("-?\\d+(?:\\.\\d+)?(?:/\\d+)?").findAll(normalizedTx).any { m ->
                val v = AnswerEvaluator.parseMathNumber(m.value)
                v != null && kotlin.math.abs(v - expectedNumericAnswer) <= tol
            }
            val stepTokens = solutionSteps.flatMap { Regex("[a-zA-Z]{4,}").findAll(it.lowercase()).map { m -> m.value }.toList() }.distinct()
            val stepHit = stepTokens.any { tok -> Regex("\\b${Regex.escape(tok)}\\w*\\b").containsMatchIn(lowerTx) }
            tailMatches || tailNumberMatches || anyCueNumberMatches || (stepHit && matchedKeywords.isNotEmpty() && txWordCount >= 12)
        } else true

        val snrDb = (dsp.peakRmsDb - dsp.noiseFloorDb).coerceAtLeast(0.0)
        val totalFillersAndStumbles = dsp.fillerStretchCount + dsp.stumbleCount + totalTxFillers

        val subSkills = buildList {
            // 1. Signal & Mic Clarity
            val micStatus = when {
                !dsp.speechDetected || dsp.signalQuality == "TIDAK TERDETEKSI" -> "KURANG"
                dsp.signalQuality == "CLIPPING" || dsp.signalQuality == "PELAN" || snrDb < 10.0 -> "KURANG"
                snrDb >= 16.0 -> "KUAT"
                else -> "CUKUP"
            }
            add(
                SpeakingSubSkillDiagnosis(
                    code = "SPK_SIGNAL",
                    title = "Kejernihan & Level Mikrofon",
                    status = micStatus,
                    metricLabel = "${dsp.signalQuality} · SNR ${snrDb.roundToInt()} dB",
                    diagnosis = when {
                        dsp.signalQuality == "CLIPPING" -> "Suara pecah/clipping (terlalu dekat mikrofon)."
                        dsp.signalQuality == "PELAN" -> "Volume suara pelan (puncak ${dsp.peakRmsDb.roundToInt()} dB); pewawancara daring bisa kesulitan mendengar."
                        snrDb < 12.0 -> "Suara latar ruangan cukup keras dibanding vokal (SNR ${snrDb.roundToInt()} dB)."
                        else -> "Sinyal vokal bersih (SNR ${snrDb.roundToInt()} dB), aman untuk wawancara online."
                    },
                    howToFix = if (dsp.signalQuality == "CLIPPING") "Jauhkan ponsel 15-20 cm dan bicara sedikit miring dari lubang mikrofon."
                    else "Posisikan mikrofon 12-18 cm di depan mulut dengan proyeksi suara seperti berbicara ke ruang kelas."
                )
            )

            // 2. Fluency & Long Pauses
            val pauseStatus = when {
                dsp.pausesOver5Sec > 0 -> "KURANG"
                dsp.pausesOver3Sec >= 2 -> "CUKUP"
                else -> "KUAT"
            }
            add(
                SpeakingSubSkillDiagnosis(
                    code = "SPK_LONG_PAUSE",
                    title = "Kelancaran & Anti-Jeda Panjang",
                    status = pauseStatus,
                    metricLabel = ">5d: ${dsp.pausesOver5Sec}x · maks ${"%.1f".format(dsp.longestPauseSec)}d",
                    diagnosis = when {
                        dsp.pausesOver5Sec > 0 -> "Terjadi ${dsp.pausesOver5Sec}x hening >5 detik di tengah penjelasan (maks ${"%.1f".format(dsp.longestPauseSec)}d)."
                        dsp.pausesOver3Sec > 0 -> "Ada ${dsp.pausesOver3Sec}x jeda berpikir 3-5 detik; cukup wajar tapi masih bisa diperhalus."
                        else -> "Aliran bicara lancar tanpa jeda mati panjang di tengah kalimat."
                    },
                    howToFix = "Saat butuh waktu berpikir, ucapkan jembatan aktif: 'Let me check the given constraint first...' daripada diam membeku >3 detik."
                )
            )

            // 3. Anti-Filler & Anti-Stumble
            val fillerStatus = when {
                dsp.fillerStretchCount >= 2 || dsp.stumbleCount >= 3 || totalTxFillers >= 3 -> "KURANG"
                dsp.fillerStretchCount == 1 || dsp.stumbleCount in 1..2 || totalTxFillers in 1..2 -> "CUKUP"
                else -> "KUAT"
            }
            val fillerDetail = buildList {
                if (dsp.fillerStretchCount > 0) add("gumaman datar ${dsp.fillerStretchCount}x")
                if (dsp.stumbleCount > 0) add("terbata ${dsp.stumbleCount}x")
                if (foundFillers.isNotEmpty()) add("kata filler: ${foundFillers.take(3).joinToString()}")
            }.joinToString(" · ").ifBlank { "Bersih" }
            add(
                SpeakingSubSkillDiagnosis(
                    code = "SPK_FILLER_STUMBLE",
                    title = "Anti-Filler (Hmm/Eee) & Anti-Terbata",
                    status = fillerStatus,
                    metricLabel = fillerDetail,
                    diagnosis = if (fillerStatus == "KURANG") {
                        "Terdeteksi pola filler/tersendat ($fillerDetail) yang menurunkan skor Fluency IELTS & kesan percaya diri."
                    } else if (fillerStatus == "CUKUP") {
                        "Masih ada sedikit keraguan ringan ($fillerDetail), tetapi alur tetap dapat diikuti."
                    } else {
                        "Minim gumaman panjang dan tidak terputus-putus."
                    },
                    howToFix = "Latih 'Silent Breath Reset': begitu terasa mau bilang 'hmm/eee', tutup mulut 0.5 detik, ambil napas, lalu mulai klausa baru dengan 'Next,' atau 'Because of this,'."
                )
            )

            // 4. Vocal Intonation (F0 Pitch Dynamics)
            val pitchStatus = when {
                dsp.pitchVarianceHz in 15.0..45.0 -> "KUAT"
                dsp.pitchVarianceHz in 11.5..15.0 || dsp.pitchVarianceHz > 45.0 -> "CUKUP"
                else -> "KURANG"
            }
            add(
                SpeakingSubSkillDiagnosis(
                    code = "SPK_MONOTONE",
                    title = "Intonasi & Dinamika Nada (F0)",
                    status = pitchStatus,
                    metricLabel = "Variasi ${dsp.pitchVarianceHz.roundToInt()} Hz",
                    diagnosis = if (pitchStatus == "KURANG") {
                        "Intonasi cenderung datar/monoton (${dsp.pitchVarianceHz.roundToInt()} Hz; ideal 16-38 Hz) sehingga kata kunci tidak menonjol."
                    } else {
                        "Dinamika nada vokal hidup (${dsp.pitchVarianceHz.roundToInt()} Hz), terdengar yakin dan komunikatif."
                    },
                    howToFix = "Naikkan nada sedikit pada kata transisi ('First', 'However', 'Because') lalu turunkan mantap pada angka/kesimpulan akhir."
                )
            )

            // 5. Articulation Pace (SPS & WPM)
            val wpm = if (txWordCount > 0 && durationSeconds > 0) ((txWordCount * 60.0) / durationSeconds).roundToInt() else 0
            val paceStatus = when {
                dsp.speechRateSps in 2.2f..4.2f -> "KUAT"
                dsp.speechRateSps in 1.7f..2.2f || dsp.speechRateSps in 4.2f..5.0f -> "CUKUP"
                else -> "KURANG"
            }
            add(
                SpeakingSubSkillDiagnosis(
                    code = "SPK_PACE",
                    title = "Tempo Artikulasi Inggris",
                    status = paceStatus,
                    metricLabel = if (wpm > 0) "${"%.1f".format(dsp.speechRateSps)} sps · $wpm WPM" else "${"%.1f".format(dsp.speechRateSps)} suku kata/dtk",
                    diagnosis = when {
                        dsp.speechRateSps < 1.8f -> "Tempo terlalu lambat (${"%.1f".format(dsp.speechRateSps)} sps; ideal 2.3-4.0 sps), terkesan menerjemahkan kata per kata."
                        dsp.speechRateSps > 4.9f -> "Tempo terlalu cepat (${"%.1f".format(dsp.speechRateSps)} sps); angka dan istilah teknis rawan tertelan."
                        else -> "Kecepatan bicara nyaman dan jelas untuk ujian lisan / IELTS Speaking."
                    },
                    howToFix = if (dsp.speechRateSps < 2.2f) "Latih membaca 3 frasa jembatan berulang-ulang sampai otomatis tanpa menerjemahkan dari bahasa Indonesia."
                    else "Beri jeda mikro 0.3 detik sebelum menyebut angka hasil atau istilah teknis utama."
                )
            )

            // 6. 3-Part Structure (Opening -> Body -> Closing)
            val structStatus = when {
                dsp.structureScore >= 74 -> "KUAT"
                dsp.structureScore >= 58 -> "CUKUP"
                else -> "KURANG"
            }
            add(
                SpeakingSubSkillDiagnosis(
                    code = "SPK_STRUCTURE",
                    title = "Struktur 3 Bagian (Buka-Inti-Tutup)",
                    status = structStatus,
                    metricLabel = "Skor ${dsp.structureScore}/100",
                    diagnosis = if (structStatus == "KURANG") {
                        "Struktur penjelasan belum seimbang (${dsp.structureScore}/100); bagian penutup melemah atau berhenti mendadak."
                    } else {
                        "Proporsi pembuka, langkah isi, dan penutup terjaga dengan volume konsisten."
                    },
                    howToFix = "Wajib tutup setiap rekaman dengan 1 kalimat verifikasi tegas: 'Therefore, this confirms the final result is...'."
                )
            )

            // 7. Start Latency (Pre-Speech Delay)
            val startStatus = when {
                dsp.startDelaySec <= 2.5 -> "KUAT"
                dsp.startDelaySec <= 4.5 -> "CUKUP"
                else -> "KURANG"
            }
            add(
                SpeakingSubSkillDiagnosis(
                    code = "SPK_START_DELAY",
                    title = "Respons Mulai Bicara",
                    status = startStatus,
                    metricLabel = "Mulai di ${"%.1f".format(dsp.startDelaySec)}d",
                    diagnosis = if (startStatus == "KURANG") {
                        "Menunggu ${"%.1f".format(dsp.startDelaySec)} detik sebelum kata pertama (jeda awal tidak dihitung PAUSED_5S, tapi terlalu lama untuk wawancara)."
                    } else {
                        "Langsung masuk ke kalimat pembuka dengan sigap (${"%.1f".format(dsp.startDelaySec)}d)."
                    },
                    howToFix = "Dalam 2 detik pertama langsung ucapkan: 'To answer this, let me first outline...' sambil pikiranmu menyusun langkah."
                )
            )

            // 8. Discourse Content, Topic Relevance & Oral Math Verification
            val discourseStatus = when {
                txWordCount == 0 -> "CUKUP"
                oralMathAnswerChecked && !oralMathAnswerMatched -> "KURANG"
                foundTransitions.size >= 2 && ((oralMathAnswerChecked && oralMathAnswerMatched) || promptKeywords.isEmpty() || matchedKeywords.isNotEmpty()) -> "KUAT"
                foundTransitions.isEmpty() || txWordCount < 18 || (!oralMathAnswerChecked && promptKeywords.isNotEmpty() && matchedKeywords.isEmpty()) -> "KURANG"
                else -> "CUKUP"
            }
            add(
                SpeakingSubSkillDiagnosis(
                    code = "SPK_DISCOURSE",
                    title = "Isi, Relevansi & Penanda Transisi",
                    status = discourseStatus,
                    metricLabel = if (txWordCount == 0) "Audio saja (ASR opsional)" else "$txWordCount kata · ${foundTransitions.size} transisi",
                    diagnosis = when {
                        txWordCount == 0 -> "Dinilai dari akustik WAV. Aktifkan 'Uji Transkrip Inggris (ASR)' untuk audit isi kata, filler verbal, dan relevansi topik."
                        oralMathAnswerChecked && !oralMathAnswerMatched -> "Hasil akhir atau langkah kunci matematika belum terdengar cocok di transkrip lisan ($txWordCount kata)."
                        foundTransitions.isEmpty() -> "Belum terdeteksi penanda struktur Inggris (First, Because, However, Therefore) dalam ucapanmu."
                        matchedKeywords.isEmpty() && promptKeywords.isNotEmpty() -> "Kata kunci inti soal belum terdengar jelas di transkrip ($txWordCount kata)."
                        else -> "Transkrip memuat ${foundTransitions.size} transisi (${foundTransitions.take(3).joinToString()}) dan isi relevan dengan soal."
                    },
                    howToFix = if (oralMathAnswerChecked && !oralMathAnswerMatched) {
                        "Sebutkan langkah substitusi dan hasil akhir angka dengan jelas dalam bahasa Inggris (mis. 'Therefore, the final value is...')."
                    } else {
                        "Masukkan minimal 2 penanda arah: 'Firstly... Because... Therefore...' serta sebutkan istilah teknis inti soal."
                    }
                )
            )
        }

        // Compute overall score (0-100) and realistic IELTS Speaking Band estimate (4.0..8.0)
        // Exclude unmeasured SPK_DISCOURSE when txWordCount == 0 so enabling ASR never scores worse than skipping ASR!
        val scoredSkills = if (txWordCount == 0) subSkills.filter { it.code != "SPK_DISCOURSE" } else subSkills
        val dimPoints = scoredSkills.map {
            when (it.status) {
                "KUAT" -> 90.0
                "CUKUP" -> 68.0
                else -> 38.0
            }
        }
        val overall = dimPoints.average().roundToInt().coerceIn(20, 96)
        val rawBand = 3.5 + (overall / 100.0) * 4.5
        val band = ((rawBand * 2.0).roundToInt() / 2.0).coerceIn(4.0, 8.0)

        val primaryWeak = subSkills.firstOrNull { it.status == "KURANG" }
        val microIneffs = buildList {
            // Catch micro-flaws EVEN when speaking is broadly solid ("benar/lancar tapi masih ada detail kurang efektif")
            subSkills.filter { it.status == "CUKUP" }.forEach { s ->
                add("${s.title} (${s.metricLabel}): ${s.diagnosis}")
            }
            if (dsp.pausesOver3Sec > 0 && dsp.pausesOver5Sec == 0) {
                add("Tidak ada jeda mati >5d, tapi masih ada ${dsp.pausesOver3Sec}x jeda ragu 3-5d; isi dengan frasa jembatan.")
            }
            if (dsp.startDelaySec in 2.6..4.5) {
                add("Mulai bicara agak lambat (${"%.1f".format(dsp.startDelaySec)}d); biasakan buka kalimat dalam <=2 detik.")
            }
            if (dsp.pitchVarianceHz in 12.0..17.0) {
                add("Nada cukup aman (${dsp.pitchVarianceHz.roundToInt()} Hz), tapi naikkan aksen ke >20 Hz pada angka & kesimpulan agar terdengar lebih yakin.")
            }
        }.distinct().take(4)

        val roadmap = buildList {
            if (band < 6.5) {
                add("Untuk naik ke Band 6.5 (Lolos Kampus): nol jeda mati >5d, mulai bicara <=3d, dan wajib pakai 2 penanda arah ('First... Therefore...').")
            } else {
                add("Band 6.5 sudah terlampaui (~Band $band). Jaga konsistensi tanpa panduan kerangka.")
            }
            if (band < 7.5) {
                val blockers = subSkills.filter { it.status != "KUAT" }.take(2).joinToString(" & ") { it.title }
                    .ifBlank { "variasi intonasi F0 >22 Hz & 0 filler panjang" }
                add("Untuk tembus Band 7.0-7.5 (Kompetitif Beasiswa): naikkan $blockers + jelaskan contoh teknis tanpa terbata.")
            } else {
                add("Level Band 7.5+ tercapai! Tantang dirimu di pertanyaan jebakan wawancara (Part 3 / Debrecen Oral) dengan durasi 60-90 detik penuh.")
            }
        }

        val advice = primaryWeak?.let { "${it.title}: ${it.howToFix}" }
            ?: microIneffs.firstOrNull()?.let { "Sudah solid (~Band $band), tetapi masih bisa dipoles: $it" }
            ?: "Performa Speaking sangat kuat (~Band $band). Tantang dirimu menjawab tanpa membuka panduan."

        return SpeakingFullAudit(
            overallScore = overall,
            estimatedBand = band,
            signalQuality = dsp.signalQuality,
            transcriptWordCount = txWordCount,
            detectedSpokenFillers = foundFillers,
            detectedTransitions = foundTransitions,
            matchedTopicKeywords = matchedKeywords,
            subSkills = subSkills,
            primaryWeaknessTag = primaryWeak?.code ?: "SPK_SOLID",
            summaryAdvice = advice,
            microInefficiencies = microIneffs,
            targetBandRoadmap = roadmap
        )
    }
}
