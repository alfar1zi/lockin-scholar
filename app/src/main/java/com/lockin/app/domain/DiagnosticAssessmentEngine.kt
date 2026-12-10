package com.lockin.app.domain

import com.lockin.app.data.local.OralDrillRecordingEntity
import com.lockin.app.data.local.PracticeAttemptEntity
import java.util.UUID

data class DiagnosticStemProbe(
    val id: String,
    val sectionTitle: String,
    val nodeId: String,
    val problem: PracticeProblem
)

data class DiagnosticResultSummary(
    val stemResults: List<Pair<DiagnosticStemProbe, AnswerEvaluation>>,
    val writingEval: AcademicWritingEvaluation,
    val speakingLevelLabel: String,
    val speakingScore: Int,
    val practiceSeeds: List<PracticeAttemptEntity>,
    val oralSeed: OralDrillRecordingEntity,
    val startingFocusTitle: String,
    val startingFocusNote: String,
    val microFindings: List<String> = emptyList(),
    val targetGapAdvice: List<String> = emptyList()
)

/**
 * Focused 5-pillar Diagnostic Placement Assessment (~6 minutes) measuring:
 * 1) Math Foundation (Algebra) & Advanced Math (Calculus)
 * 2) Physics & Control Fundamentals
 * 3) Mathematical Logic
 * 4) Academic Writing (8-factor IELTS/Research check)
 * 5) English Speaking Readiness
 *
 * Seeds Bayesian Knowledge Tracing (BKT) priors accurately from attempt #1 so the app
 * knows exactly where the user should start and which sub-skills need guided scaffolding.
 */
object DiagnosticAssessmentEngine {

    val stemProbes: List<DiagnosticStemProbe> = listOf(
        DiagnosticStemProbe(
            id = "diag_alg",
            sectionTitle = "1/6 · Matematika Dasar (Aljabar)",
            nodeId = "math_b1_algebra",
            problem = PracticeProblem(
                id = "diag_alg",
                nodeId = "math_b1_algebra",
                topicLabel = "Diagnostik Aljabar",
                question = "Selesaikan persamaan linear berikut untuk x: 3x - 7 = 14",
                expectedNumericAnswer = 7.0,
                solutionSteps = listOf("3x = 14 + 7 = 21", "x = 21 / 3 = 7"),
                oralEnglishHint = "Add 7 to both sides to get 3x = 21, then divide by 3."
            )
        ),
        DiagnosticStemProbe(
            id = "diag_calc",
            sectionTitle = "2/6 · Matematika Lanjut (Kalkulus)",
            nodeId = "math_b4_calculus",
            problem = PracticeProblem(
                id = "diag_calc",
                nodeId = "math_b4_calculus",
                topicLabel = "Diagnostik Kalkulus",
                question = "Diberikan f(x) = x^3 + 2x. Hitung nilai turunan pertama f'(2).",
                expectedNumericAnswer = 14.0,
                solutionSteps = listOf("f'(x) = 3x^2 + 2", "f'(2) = 3(4) + 2 = 14"),
                oralEnglishHint = "Apply the power rule to get f'(x) = 3x^2 + 2, then evaluate at x = 2."
            )
        ),
        DiagnosticStemProbe(
            id = "diag_phys",
            sectionTitle = "3/6 · Fisika & Sistem Gerak",
            nodeId = "phys_mext_core",
            problem = PracticeProblem(
                id = "diag_phys",
                nodeId = "phys_mext_core",
                topicLabel = "Diagnostik Fisika",
                question = "Sebuah drone bermassa 4 kg bergerak dengan kecepatan 6 m/s. Berapa energi kinetiknya (dalam Joule)?",
                expectedNumericAnswer = 72.0,
                solutionSteps = listOf("Ek = 1/2 * m * v^2", "Ek = 0.5 * 4 * 36 = 72 J"),
                oralEnglishHint = "Kinetic energy is one-half mass times velocity squared."
            )
        ),
        DiagnosticStemProbe(
            id = "diag_logic",
            sectionTitle = "4/6 · Logika & Pembuktian",
            nodeId = "math_b8_logic",
            problem = PracticeProblem(
                id = "diag_logic",
                nodeId = "math_b8_logic",
                topicLabel = "Diagnostik Logika",
                question = "Pernyataan: 'Jika sistem stabil, maka error menuju nol' (P -> Q). Apa bentuk kontraposisinya? (boleh tulis '~Q -> ~P' atau kalimat)",
                expectedNumericAnswer = null,
                acceptedTextAnswers = listOf("jika error tidak menuju nol maka sistem tidak stabil", "~q -> ~p", "not q implies not p"),
                solutionSteps = listOf("Kontraposisi P -> Q adalah ~Q -> ~P: jika error tidak menuju nol maka sistem tidak stabil."),
                oralEnglishHint = "The contrapositive of P implies Q is not Q implies not P."
            )
        )
    )

    val writingDiagnosticPrompt = WritingPrompt(
        id = "diag_writing",
        track = "RESEARCH",
        label = "5/6 · Academic Writing Mini-Check",
        prompt = "In 3 to 5 English sentences (around 45-70 words), explain why combining camera and IMU sensors helps an autonomous robot navigate more reliably than using a single sensor.",
        targetWords = 60,
        starterWords = 45,
        topicKeywords = listOf("camera", "imu", "sensor", "robot", "autonomous", "drift", "fusion", "reliable", "navigate", "accuracy"),
        structureSlots = listOf(
            "1. Kalimat klaim utama: sebutkan masalah sensor tunggal (mis. IMU drift).",
            "2. Kalimat mekanisme (pakai complex sentence 'Although / Because / Which').",
            "3. Kalimat kesimpulan singkat ('Therefore, ...')."
        ),
        phraseBank = listOf(
            "Although a standalone IMU tends to drift over time,...",
            "Consequently, combining visual features with inertial data...",
            "Therefore, sensor fusion significantly improves..."
        ),
        modelOpening = "Although a standalone IMU tends to drift over time, combining it with camera odometry significantly improves navigation accuracy."
    )

    fun evaluateDiagnostic(
        stemAnswers: Map<String, String>,
        writingDraft: String,
        speakingLevelIndex: Int, // 0: belum pernah/no clue, 1: tahu tapi grogi/hmm, 2: pelan dengan kerangka, 3: lancar
        nowEpoch: Long = System.currentTimeMillis(),
        stemConfidences: Map<String, LearnerConfidence> = emptyMap(),
        stemDurationsSec: Map<String, Int> = emptyMap()
    ): DiagnosticResultSummary {
        val stemResults = stemProbes.map { probe ->
            val ans = stemAnswers[probe.id].orEmpty()
            val dur = (stemDurationsSec[probe.id] ?: 35).coerceIn(3, 600)
            val conf = stemConfidences[probe.id] ?: if (ans.isBlank()) LearnerConfidence.SKIPPED else LearnerConfidence.CONFIDENT
            val eval = AnswerEvaluator.evaluate(
                problem = probe.problem,
                userAnswer = ans,
                durationSeconds = dur,
                canvasErases = 0,
                confidence = conf
            )
            probe to eval
        }

        val writingEval = AcademicWritingEvaluator.evaluate(
            prompt = writingDiagnosticPrompt,
            rawText = writingDraft,
            isZeroStart = true
        )

        val practiceSeeds = mutableListOf<PracticeAttemptEntity>()
        stemResults.forEachIndexed { idx, (probe, eval) ->
            val dur = (stemDurationsSec[probe.id] ?: 35).coerceIn(3, 600)
            practiceSeeds.add(
                PracticeAttemptEntity(
                    id = "diag_${probe.id}_${UUID.randomUUID().toString().take(6)}",
                    nodeId = probe.nodeId,
                    topicLabel = probe.problem.topicLabel,
                    difficulty = "DIAGNOSTIC",
                    isCorrect = eval.isCorrect,
                    durationSeconds = dur,
                    errorTag = eval.errorTag,
                    scratchpadStrokes = 0,
                    scratchpadErases = 0,
                    detectedStepsCount = if (eval.confidenceQuad in setOf("BELUM_PERNAH", "KOSONG")) 0 else 1,
                    recognizedWorkflowNote = "Tes Pemetaan Awal | QUAD:${eval.confidenceQuad}",
                    coachingTip = eval.diagnosticFeedback,
                    createdAtEpoch = nowEpoch - (stemProbes.size - idx) * 1000L
                )
            )
        }

        if (writingEval.wordCount > 0) {
            practiceSeeds.add(
                PracticeAttemptEntity(
                    id = "diag_wr_${UUID.randomUUID().toString().take(6)}",
                    nodeId = "eng_academic_writing",
                    topicLabel = writingDiagnosticPrompt.label,
                    difficulty = "DIAGNOSTIC",
                    isCorrect = writingEval.passedTarget,
                    durationSeconds = 120,
                    errorTag = writingEval.primaryWeaknessTag.ifBlank { "WR_DIAGNOSTIC" },
                    scratchpadStrokes = writingEval.overallScore.coerceIn(20, 96),
                    scratchpadErases = writingEval.informalFlags.size,
                    detectedStepsCount = writingEval.paragraphCount,
                    recognizedWorkflowNote = "Diagnostik Writing: ${writingEval.wordCount} kata | Band ~${writingEval.estimatedBand} | ${writingEval.weakTagCodes.joinToString(",")}",
                    coachingTip = writingEval.revisionActions.firstOrNull().orEmpty(),
                    createdAtEpoch = nowEpoch
                )
            )
        } else {
            practiceSeeds.add(
                PracticeAttemptEntity(
                    id = "diag_wr_${UUID.randomUUID().toString().take(6)}",
                    nodeId = "eng_academic_writing",
                    topicLabel = writingDiagnosticPrompt.label,
                    difficulty = "DIAGNOSTIC",
                    isCorrect = false,
                    durationSeconds = 30,
                    errorTag = "BELUM_PERNAH",
                    scratchpadStrokes = 25,
                    scratchpadErases = 0,
                    detectedStepsCount = 0,
                    recognizedWorkflowNote = "Diagnostik Writing: belum menulis | WR_PARAGRAPH_STRUCTURE | QUAD:BELUM_PERNAH",
                    coachingTip = "Mulai dari kerangka 3 kalimat di tab Writing dengan bantuan phrasebank.",
                    createdAtEpoch = nowEpoch
                )
            )
        }

        val sp = when (speakingLevelIndex) {
            3 -> SpeakingPreset("Lancar Terstruktur", 82, "7.0", "SMOOTH", 0, 82, 24.0, "SPK_SOLID", "Pertahankan dinamika intonasi dan uji di IELTS Part 3 & Oral STEM tanpa panduan.")
            2 -> SpeakingPreset("Pelan dengan Kerangka", 60, "6.0", "NEEDS_POLISH", 0, 62, 15.0, "SPK_PACE", "Gunakan kerangka 3 baris dan frasa jembatan agar tempo bicara mengalir natural.")
            1 -> SpeakingPreset("Tahu tapi Grogi / Banyak Hmm", 44, "5.0", "PAUSED_5S", 1, 50, 12.0, "SPK_FILLER_STUMBLE", "Paham materi tapi belum pede bicara. Latih Silent Breath Reset + 3 frasa jembatan anti-hmm.")
            else -> SpeakingPreset("Belum Terbiasa / No Clue", 30, "4.5", "PAUSED_5S", 2, 38, 10.0, "SPK_ZERO_EXPOSURE", "Mulai dari Mode Terpandu di Speaking Lab: baca lantang 3 baris kerangka 15-20 detik dulu agar otot bicara terbiasa.")
        }

        val oralSeed = OralDrillRecordingEntity(
            id = "diag_oral_${UUID.randomUUID().toString().take(6)}",
            promptTitle = "Kalibrasi Awal Speaking",
            promptType = "ORAL_MATH",
            filePath = "",
            durationSeconds = 20,
            pausesOver5Sec = sp.pausesOver5,
            longestPauseSec = if (speakingLevelIndex <= 1) 5.2 else 1.8,
            avgRmsDb = -26.0,
            voicedRatio = if (speakingLevelIndex == 0) 0.36f else if (speakingLevelIndex == 1) 0.48f else if (speakingLevelIndex == 2) 0.64f else 0.78f,
            speechRateSps = if (speakingLevelIndex <= 1) 1.7f else if (speakingLevelIndex == 2) 2.3f else 3.0f,
            pitchVarianceHz = sp.pitchVarHz,
            structureScore = sp.structureScore,
            weaknessTags = "Kalibrasi Awal: ${sp.label}",
            coachingAdvice = sp.advice,
            selfRating = sp.rating,
            createdAtEpoch = nowEpoch,
            overallScore = sp.score,
            estimatedBand = sp.bandLabel,
            primaryWeaknessTag = sp.primaryTag
        )

        // Detailed micro-findings across all diagnostic probes (Zero-Clue, Confidence Gap, Hidden Misconceptions, Writing & Speaking)
        val microFindings = buildList {
            val zeroClueNames = stemResults.filter { it.second.confidenceQuad in setOf("BELUM_PERNAH", "KOSONG") }
                .map { it.first.problem.topicLabel.removePrefix("Diagnostik ").trim() }
            if (zeroClueNames.isNotEmpty()) {
                add("Belum pernah / No clue pada ${zeroClueNames.joinToString(", ")}: sistem mengaktifkan Mode Fondasi Nol (buka konsep dasar + Hint 1-3 penuh).")
            }
            val unsureRight = stemResults.filter { it.second.confidenceQuad == "RAGU_TAPI_BENAR" }
                .map { it.first.problem.topicLabel.removePrefix("Diagnostik ").trim() }
            if (unsureRight.isNotEmpty()) {
                add("Tahu tapi kurang pede pada ${unsureRight.joinToString(", ")}: jawabanmu sebenarnya BENAR! Latih refleks mandiri tanpa Hint agar percaya diri.")
            }
            val hiddenMiscon = stemResults.filter { it.second.confidenceQuad == "YAKIN_TAPI_SALAH" }
                .map { "${it.first.problem.topicLabel.removePrefix("Diagnostik ").trim()} (${it.second.errorTag.replace('_', ' ')})" }
            if (hiddenMiscon.isNotEmpty()) {
                add("Miskonsepsi tersembunyi (yakin tapi salah): ${hiddenMiscon.joinToString(", ")}. Ini diprioritaskan pertama agar tidak terbawa ke ujian.")
            }
            stemResults.filter { it.second.isCorrect && it.second.processInefficiencies.isNotEmpty() }.forEach { (probe, eval) ->
                add("${probe.problem.topicLabel.removePrefix("Diagnostik ").trim()}: ${eval.processInefficiencies.first()}")
            }
            if (writingEval.wordCount == 0) {
                add("Academic Writing belum diisi: sistem membuka kerangka 3 kalimat + phrasebank siap ketuk di tab Writing.")
            } else if (writingEval.microInefficiencies.isNotEmpty()) {
                add("Writing (Band ~${writingEval.estimatedBand}): ${writingEval.microInefficiencies.first()}")
            }
        }

        val targetGapAdvice = buildList {
            val stemCorrect = stemResults.count { it.second.isCorrect }
            add(
                if (stemCorrect <= 1) {
                    "Debrecen / MEXT STEM: mulai terstruktur dari Blok 1 (Aljabar) Lv 1 Fondasi. Untuk lolos >=60%, tuntaskan Blok 1-3 Lv 1-2; untuk >75% (Tahun 1 langsung), kejar Blok 1-4 Lv 3 Tricky."
                } else {
                    "Debrecen / MEXT STEM ($stemCorrect/4 tepat): kunci Lv 1-2 Blok 1 dulu agar blok lanjut terbuka, lalu dorong Lv 3 Tricky + kecepatan <=45d/soal untuk tembus >75%."
                }
            )
            add("Speaking (${sp.label}, ~Band ${sp.bandLabel}): ${sp.advice}")
            writingEval.targetBandRoadmap.firstOrNull()?.let { add("Writing: $it") }
        }

        // Pick clearest starting recommendation (always respects sequential Blok 1 progression!)
        val algEval = stemResults[0].second
        val physOk = stemResults[2].second.isCorrect
        val calcOk = stemResults[1].second.isCorrect
        val (startTitle, startNote) = when {
            !algEval.isCorrect -> "Mulai dari Blok 1 (Aljabar Lv 1 Fondasi) + Speaking Terpandu" to
                "Aljabar adalah pintu pembuka seluruh blok lanjut & Fisika. Sistem membuka tangga Hint 3 tingkat di tab Soal dan kerangka bicara 3 baris di Speaking."
            algEval.confidenceQuad == "RAGU_TAPI_BENAR" -> "Kuatkan Percaya Diri Blok 1 (Aljabar) + Oral 15 Detik" to
                "Jawaban Aljabarmu benar meski sempat ragu. Selesaikan 3 soal Lv 1 tanpa ragu untuk membuka Fisika & Lv 2, lalu jelaskan lisan 15 detik."
            !physOk -> "Tuntaskan Blok 1 Lv 1 -> Buka Fisika Dasar + Writing" to
                "Dasar Aljabar sudah bagus. Selesaikan 3 soal Lv 1 Aljabar agar Fisika langsung terbuka sambil melatih complex sentences di tab Writing."
            !calcOk -> "Naik Bertahap Blok 1 -> 2 -> 3 -> 4 (Kalkulus) + Oral STEM" to
                "Aljabar dan Fisika sudah aman. Sistem membimbing bertahap per level agar saat masuk Kalkulus fondasi fungsi & trigonometrimu tidak bolong."
            writingEval.overallScore < 65 -> "Prioritas Academic Writing & Speaking IELTS + Push Lv 3 Tricky" to
                "Pondasi STEM sudah kuat. Dorong Writing (${writingEval.subSkills.firstOrNull { it.status == "KURANG" }?.title ?: "Struktur"}) dan Speaking untuk menaikkan IELTS ke 7.0."
            else -> "Siap Push Lv 3 Tricky, Lv 4 Master & IELTS Band 7+" to
                "Semua pondasi awal kuat. Selesaikan gerbang Lv 1-2 cepat untuk masuk soal Tricky/Master (<45d/soal) dan esai riset Band 7+."
        }

        return DiagnosticResultSummary(
            stemResults = stemResults,
            writingEval = writingEval,
            speakingLevelLabel = sp.label,
            speakingScore = sp.score,
            practiceSeeds = practiceSeeds,
            oralSeed = oralSeed,
            startingFocusTitle = startTitle,
            startingFocusNote = startNote,
            microFindings = microFindings,
            targetGapAdvice = targetGapAdvice
        )
    }

    private data class SpeakingPreset(
        val label: String,
        val score: Int,
        val bandLabel: String,
        val rating: String,
        val pausesOver5: Int,
        val structureScore: Int,
        val pitchVarHz: Double,
        val primaryTag: String,
        val advice: String
    )
}
