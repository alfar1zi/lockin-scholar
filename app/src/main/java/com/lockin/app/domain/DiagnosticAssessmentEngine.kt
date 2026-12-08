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
    val startingFocusNote: String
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
        speakingLevelIndex: Int, // 0: terbata-bata/pemula, 1: pelan dengan kerangka, 2: lancar
        nowEpoch: Long = System.currentTimeMillis()
    ): DiagnosticResultSummary {
        val stemResults = stemProbes.map { probe ->
            val ans = stemAnswers[probe.id].orEmpty()
            val eval = if (ans.isBlank()) {
                AnswerEvaluation(false, null, "BELUM_TAHU", "Belum dijawab; sistem menjadwalkan dari pondasi awal.")
            } else {
                AnswerEvaluator.evaluate(probe.problem, ans, durationSeconds = 35)
            }
            probe to eval
        }

        val writingEval = AcademicWritingEvaluator.evaluate(
            prompt = writingDiagnosticPrompt,
            rawText = writingDraft,
            isZeroStart = true
        )

        val practiceSeeds = mutableListOf<PracticeAttemptEntity>()
        stemResults.forEachIndexed { idx, (probe, eval) ->
            practiceSeeds.add(
                PracticeAttemptEntity(
                    id = "diag_${probe.id}_${UUID.randomUUID().toString().take(6)}",
                    nodeId = probe.nodeId,
                    topicLabel = probe.problem.topicLabel,
                    difficulty = "DIAGNOSTIC",
                    isCorrect = eval.isCorrect,
                    durationSeconds = 35,
                    errorTag = eval.errorTag,
                    scratchpadStrokes = 0,
                    scratchpadErases = 0,
                    detectedStepsCount = 1,
                    recognizedWorkflowNote = "Tes Pemetaan Awal",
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
                    recognizedWorkflowNote = "Diagnostik Writing: ${writingEval.wordCount} kata | Band ~${writingEval.estimatedBand}",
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
                    errorTag = "WR_PARAGRAPH_STRUCTURE",
                    scratchpadStrokes = 25,
                    scratchpadErases = 0,
                    detectedStepsCount = 0,
                    recognizedWorkflowNote = "Diagnostik Writing: belum menulis",
                    coachingTip = "Mulai dari kerangka 3 kalimat di tab Writing.",
                    createdAtEpoch = nowEpoch
                )
            )
        }

        val sp = when (speakingLevelIndex) {
            2 -> SpeakingPreset("Lancar Terstruktur", 82, "SMOOTH", 0, 82, 24.0, "Pertahankan dinamika intonasi dan uji di IELTS Part 3 & Oral STEM.")
            1 -> SpeakingPreset("Pelan dengan Kerangka", 58, "NEEDS_POLISH", 0, 62, 15.0, "Gunakan kerangka 3 baris dan frasa jembatan agar jeda ragu hilang.")
            else -> SpeakingPreset("Pemula (Sering Terbata / Hmm)", 35, "PAUSED_5S", 2, 42, 10.0, "Mulai di Speaking Lab mode Terpandu: baca pelan kerangka 3 baris dan tahan 'hmm' dengan jeda napas 0.5 detik.")
        }

        val oralSeed = OralDrillRecordingEntity(
            id = "diag_oral_${UUID.randomUUID().toString().take(6)}",
            promptTitle = "Kalibrasi Awal Speaking",
            promptType = "ORAL_MATH",
            filePath = "",
            durationSeconds = 20,
            pausesOver5Sec = sp.pausesOver5,
            longestPauseSec = if (speakingLevelIndex == 0) 5.2 else 1.8,
            avgRmsDb = -26.0,
            voicedRatio = if (speakingLevelIndex == 0) 0.42f else if (speakingLevelIndex == 1) 0.62f else 0.78f,
            speechRateSps = if (speakingLevelIndex == 0) 1.7f else if (speakingLevelIndex == 1) 2.3f else 3.0f,
            pitchVarianceHz = sp.pitchVarHz,
            structureScore = sp.structureScore,
            weaknessTags = "Kalibrasi Awal: ${sp.label}",
            coachingAdvice = sp.advice,
            selfRating = sp.rating,
            createdAtEpoch = nowEpoch
        )

        // Pick clearest starting recommendation
        val algOk = stemResults[0].second.isCorrect
        val physOk = stemResults[2].second.isCorrect
        val calcOk = stemResults[1].second.isCorrect
        val (startTitle, startNote) = when {
            !algOk -> "Mulai dari Aljabar Dasar + Speaking Terpandu" to
                "Aljabar adalah prasyarat utama Kalkulus & Fisika. Sistem membuka tangga Hint 3 tingkat di tab Soal dan kerangka bicara 3 baris di Speaking."
            !physOk -> "Perkuat Fisika Dasar & Kontrol + Writing" to
                "Pondasi Aljabar sudah bagus. Fokuskan latihan awal ke Fisika Mekanika/Kontrol sambil melatih complex sentences di tab Writing."
            !calcOk -> "Masuk ke Kalkulus & Fungsi + Oral STEM" to
                "Aljabar dan Fisika sudah aman. Dorong Kalkulus di tab Soal lalu jelaskan langkah turunanmu di Speaking Lab."
            writingEval.overallScore < 65 -> "Prioritas Academic Writing & Speaking IELTS" to
                "Pondasi STEM sudah kuat. Dorong Writing (${writingEval.subSkills.firstOrNull { it.status == "KURANG" }?.title ?: "Struktur"}) dan Speaking untuk menaikkan IELTS."
            else -> "Siap Speed Drill STEM & Riset Akademik" to
                "Semua pondasi awal kuat. Fokus ke kecepatan <45 detik/soal, Oral STEM tanpa kerangka, dan esai IELTS Band 7+."
        }

        return DiagnosticResultSummary(
            stemResults = stemResults,
            writingEval = writingEval,
            speakingLevelLabel = sp.label,
            speakingScore = sp.score,
            practiceSeeds = practiceSeeds,
            oralSeed = oralSeed,
            startingFocusTitle = startTitle,
            startingFocusNote = startNote
        )
    }

    private data class SpeakingPreset(
        val label: String,
        val score: Int,
        val rating: String,
        val pausesOver5: Int,
        val structureScore: Int,
        val pitchVarHz: Double,
        val advice: String
    )
}
