package com.lockin.app.domain

import com.lockin.app.data.local.MasteryNodeEntity
import com.lockin.app.data.local.OralDrillRecordingEntity
import com.lockin.app.data.local.PracticeAttemptEntity
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt

data class SkillMasteryState(
    val nodeId: String,
    val title: String,
    val pillar: String,
    val bktMasteryPercent: Int,
    val retrievabilityPercent: Int,
    val effectiveMasteryPercent: Int,
    val attemptsCount: Int,
    val needsSpacedReview: Boolean,
    val prerequisitesMet: Boolean,
    val missingPrerequisiteTitle: String?,
    val status: String, // "BELUM DIUKUR", "PERLU PONDASI", "PERLU REVIEW", "SIAP PUSH", "KUAT"
    val guidanceReason: String
)

data class AdaptiveLearningPlan(
    val skillStates: List<SkillMasteryState>,
    val topFocusNode: SkillMasteryState?,
    val reviewDueNodes: List<SkillMasteryState>,
    val pillarScores: Map<String, Int>, // MATH, PHYSICS, SPEAKING, WRITING
    val overallReadinessPercent: Int,
    val headlineGuidance: String
)

/**
 * On-device adaptive cognitive model combining:
 * 1. Bayesian Knowledge Tracing (BKT) for per-skill mastery probability P(L_n)
 * 2. FSRS / Ebbinghaus Exponential Retrievability R(dt) for spaced-repetition scheduling
 * 3. Prerequisite Curriculum Graph + Zone of Proximal Development (ZPD) ranking
 *
 * Designed specifically for 1-learner cold-start accuracy from attempt #1, with zero cloud dependency.
 */
object AdaptiveLearningEngine {

    private val PREREQUISITES: Map<String, List<String>> = mapOf(
        "math_b1_algebra" to emptyList(),
        "math_b2_functions" to listOf("math_b1_algebra"),
        "math_b3_trig" to listOf("math_b1_algebra", "math_b2_functions"),
        "math_b4_calculus" to listOf("math_b1_algebra", "math_b2_functions"),
        "math_b5_sequences" to listOf("math_b1_algebra"),
        "math_b6_combinatorics" to listOf("math_b1_algebra"),
        "math_b7_matrices_vectors" to listOf("math_b1_algebra"),
        "math_b8_logic" to emptyList(),
        "phys_mext_core" to listOf("math_b1_algebra"),
        "eng_oral_math" to emptyList(),
        "eng_interview_academic" to emptyList(),
        "eng_academic_writing" to emptyList()
    )

    fun computePlan(
        nowEpoch: Long,
        masteryNodes: List<MasteryNodeEntity>,
        practiceAttempts: List<PracticeAttemptEntity>,
        oralRecordings: List<OralDrillRecordingEntity>,
        mextEnabled: Boolean = false
    ): AdaptiveLearningPlan {
        val examNodes = masteryNodes
            .filter { it.trackType == "SCHOLARSHIP" && (mextEnabled || it.pillar != "JAPANESE") }
            .sortedBy { it.orderIndex }

        if (examNodes.isEmpty()) {
            return AdaptiveLearningPlan(
                skillStates = emptyList(),
                topFocusNode = null,
                reviewDueNodes = emptyList(),
                pillarScores = mapOf("MATH" to 0, "PHYSICS" to 0, "SPEAKING" to 0, "WRITING" to 0),
                overallReadinessPercent = 0,
                headlineGuidance = "Selesaikan Tes Pemetaan Awal agar jalur belajar adaptif terbentuk."
            )
        }

        val attemptsByNode = practiceAttempts.groupBy {
            if (it.nodeId == "eng_writing_academic") "eng_academic_writing" else it.nodeId
        }
        val oralMathRecs = oralRecordings.filter { it.promptType == "ORAL_MATH" }.sortedBy { it.createdAtEpoch }
        val interviewAndIeltsRecs = oralRecordings.filter { it.promptType != "ORAL_MATH" }.sortedBy { it.createdAtEpoch }

        // First pass: compute raw BKT + Retrievability per node
        val rawBktMap = mutableMapOf<String, Double>()
        val rawRetMap = mutableMapOf<String, Double>()
        val rawCountMap = mutableMapOf<String, Int>()
        val reviewDueMap = mutableMapOf<String, Boolean>()

        for (node in examNodes) {
            when (node.id) {
                "eng_oral_math" -> {
                    val (pL, ret, due) = traceOralNode(nowEpoch, oralMathRecs)
                    rawBktMap[node.id] = pL
                    rawRetMap[node.id] = ret
                    rawCountMap[node.id] = oralMathRecs.size
                    reviewDueMap[node.id] = due
                }
                "eng_interview_academic" -> {
                    val (pL, ret, due) = traceOralNode(nowEpoch, interviewAndIeltsRecs)
                    rawBktMap[node.id] = pL
                    rawRetMap[node.id] = ret
                    rawCountMap[node.id] = interviewAndIeltsRecs.size
                    reviewDueMap[node.id] = due
                }
                else -> {
                    val atts = attemptsByNode[node.id].orEmpty().sortedBy { it.createdAtEpoch }
                    val (pL, ret, due) = tracePracticeNode(nowEpoch, node, atts)
                    rawBktMap[node.id] = pL
                    rawRetMap[node.id] = ret
                    rawCountMap[node.id] = atts.size
                    reviewDueMap[node.id] = due
                }
            }
        }

        val titleById = examNodes.associate { it.id to it.title.substringBefore("(").trim() }

        // Second pass: evaluate prerequisite readiness and assign ZPD status
        val states = examNodes.map { node ->
            val pL = rawBktMap[node.id] ?: 0.20
            val ret = rawRetMap[node.id] ?: 1.0
            val count = rawCountMap[node.id] ?: 0
            val due = reviewDueMap[node.id] ?: false
            val effective = (pL * (0.45 + 0.55 * ret)).coerceIn(0.05, 0.99)

            val prereqs = PREREQUISITES[node.id].orEmpty()
            val weakPrereq = prereqs.firstOrNull { pid ->
                val pMastery = rawBktMap[pid] ?: 0.20
                pMastery < 0.42
            }
            val prereqsMet = weakPrereq == null
            val missingPrereqTitle = weakPrereq?.let { titleById[it] ?: it }

            val bktPct = (pL * 100.0).roundToInt().coerceIn(5, 99)
            val retPct = (ret * 100.0).roundToInt().coerceIn(25, 100)
            val effPct = (effective * 100.0).roundToInt().coerceIn(5, 99)

            val status = when {
                count == 0 -> "BELUM DIUKUR"
                due -> "PERLU REVIEW"
                effPct < 48 -> "PERLU PONDASI"
                effPct < 78 -> "SIAP PUSH"
                else -> "KUAT"
            }

            val reason = when {
                !prereqsMet -> "Perkuat prasyarat ($missingPrereqTitle) dulu ke >=42% sebelum naik ke topik ini."
                status == "BELUM DIUKUR" -> "Belum ada data ujian pada topik ini. Kerjakan 2 soal awal untuk kalibrasi BKT."
                status == "PERLU REVIEW" -> "Retensi memori turun ke $retPct% (lupa berkala). Ulang 2 soal agar stabilitas naik."
                status == "PERLU PONDASI" -> "Penguasaan BKT $bktPct%. Gunakan tangga Hint bertahap dan Canvas 1 baris per langkah."
                status == "SIAP PUSH" -> "Penguasaan $bktPct% di zona berkembang (ZPD). Dorong akurasi & kecepatan ke >=80%."
                else -> "Penguasaan kuat ($bktPct%, retensi $retPct%). Pertahankan lewat review mingguan."
            }

            SkillMasteryState(
                nodeId = node.id,
                title = titleById[node.id] ?: node.title,
                pillar = node.pillar,
                bktMasteryPercent = bktPct,
                retrievabilityPercent = retPct,
                effectiveMasteryPercent = effPct,
                attemptsCount = count,
                needsSpacedReview = due,
                prerequisitesMet = prereqsMet,
                missingPrerequisiteTitle = missingPrereqTitle,
                status = status,
                guidanceReason = reason
            )
        }

        // Zone of Proximal Development (ZPD) ranking: unlocked & weakest / review-due first
        val topFocus = states
            .sortedWith(
                compareBy<SkillMasteryState> { !it.prerequisitesMet }
                    .thenBy {
                        when (it.status) {
                            "PERLU PONDASI" -> 0
                            "PERLU REVIEW" -> 1
                            "BELUM DIUKUR" -> 2
                            "SIAP PUSH" -> 3
                            else -> 4
                        }
                    }
                    .thenBy { it.effectiveMasteryPercent }
            )
            .firstOrNull()

        val reviewDue = states.filter { it.needsSpacedReview }

        // Pillar summary scores: blend measured nodes with conservative 12% baseline for unmeasured nodes
        // so passing 1 easy diagnostic question never falsely inflates overall readiness to 83%.
        fun pillarAvg(predicate: (SkillMasteryState) -> Boolean): Int {
            val allInPillar = states.filter(predicate)
            val measured = allInPillar.filter { it.attemptsCount > 0 }
            if (measured.isEmpty()) return 0
            val sum = allInPillar.sumOf { if (it.attemptsCount > 0) it.effectiveMasteryPercent else 12 }
            return (sum.toDouble() / allInPillar.size).roundToInt()
        }

        val mathAvg = pillarAvg { it.pillar == "MATH" }
        val physAvg = pillarAvg { it.pillar == "PHYSICS" }
        val speakAvg = pillarAvg { it.nodeId == "eng_oral_math" || it.nodeId == "eng_interview_academic" }
        val writeAvg = pillarAvg { it.nodeId == "eng_academic_writing" }
        val pillarScores = mapOf(
            "MATH" to mathAvg,
            "PHYSICS" to physAvg,
            "SPEAKING" to speakAvg,
            "WRITING" to writeAvg
        )
        val hasAnyMeasurement = states.any { it.attemptsCount > 0 }
        val overall = if (!hasAnyMeasurement) 0 else pillarScores.values.average().roundToInt()

        val headline = when {
            states.all { it.attemptsCount == 0 } ->
                "Mulai dengan Tes Pemetaan Awal (5 section, ~6 menit) agar sistem BKT memetakan titik awalmu di Math, Fisika, Logika, Speaking, dan Writing."
            topFocus != null && topFocus.status == "PERLU PONDASI" ->
                "Prioritas #1: ${topFocus.title} (BKT ${topFocus.bktMasteryPercent}%). ${topFocus.guidanceReason}"
            topFocus != null && topFocus.status == "PERLU REVIEW" ->
                "Waktunya Spaced Review: ${topFocus.title} (retensi ${topFocus.retrievabilityPercent}%). Kerjakan 2 soal cepat agar tidak lupa."
            topFocus != null ->
                "Dorong level berikutnya pada ${topFocus.title} (${topFocus.effectiveMasteryPercent}%). ${topFocus.guidanceReason}"
            else ->
                "Seluruh pilar terkalibrasi. Pertahankan siklus Soal -> Speaking -> Academic Writing."
        }

        return AdaptiveLearningPlan(
            skillStates = states,
            topFocusNode = topFocus,
            reviewDueNodes = reviewDue,
            pillarScores = pillarScores,
            overallReadinessPercent = overall,
            headlineGuidance = headline
        )
    }

    /**
     * Runs exact sequential Bayesian Knowledge Tracing (BKT) + FSRS exponential retrievability
     * over a single skill's chronological attempts.
     */
    fun tracePracticeNode(
        nowEpoch: Long,
        node: MasteryNodeEntity,
        attemptsOldestFirst: List<PracticeAttemptEntity>
    ): Triple<Double, Double, Boolean> {
        if (attemptsOldestFirst.isEmpty()) {
            val basePrior = if (node.targetProblems > 0 && node.completedProblems > 0) {
                (0.22 + (node.completedProblems.toDouble() / node.targetProblems) * 0.35).coerceIn(0.20, 0.55)
            } else 0.20
            return Triple(basePrior, 1.0, false)
        }

        var pL = 0.22
        var spacedStreak = 0
        var prevEpoch = 0L
        var hasNonDiagnosticAttempt = false
        for (att in attemptsOldestFirst) {
            val isDiagnostic = att.difficulty == "DIAGNOSTIC"
            val isSkipped = att.errorTag == "BELUM_TAHU" || att.errorTag == "KOSONG"
            val isWriting = att.nodeId == "eng_writing_academic" || att.nodeId == "eng_academic_writing"
            if (!isDiagnostic) hasNonDiagnosticAttempt = true

            if (isDiagnostic && isSkipped) {
                // Skipped diagnostic probe sets cold-start foundation prior without counting as a streak relapse
                if (!hasNonDiagnosticAttempt) pL = minOf(pL, 0.14)
                prevEpoch = att.createdAtEpoch
                continue
            }

            val pGuess = when {
                isDiagnostic -> 0.25
                isWriting -> 0.05
                else -> 0.08
            }
            val pSlip = when {
                isDiagnostic -> 0.12
                att.errorTag == "SALAH_TANDA" || att.errorTag == "TERBURU_BURU" -> 0.18
                att.errorTag == "SELISIH_HITUNG" -> 0.15
                else -> 0.10
            }
            val pLearn = when {
                isDiagnostic -> 0.0
                isSkipped -> 0.0
                isWriting -> if (att.isCorrect) 0.18 else 0.06
                att.isCorrect && att.durationSeconds <= 55 && att.scratchpadErases < 3 -> 0.20
                att.isCorrect -> 0.13
                else -> 0.03
            }

            val pPosterior = if (att.isCorrect) {
                val num = pL * (1.0 - pSlip)
                val den = num + (1.0 - pL) * pGuess
                if (den > 1e-9) num / den else pL
            } else {
                val num = pL * pSlip
                val den = num + (1.0 - pL) * (1.0 - pGuess)
                if (den > 1e-9) num / den else pL
            }

            val updated = pPosterior + (1.0 - pPosterior) * pLearn
            pL = when {
                isWriting && att.scratchpadStrokes in 15..100 ->
                    (updated * 0.55 + (att.scratchpadStrokes / 100.0) * 0.45).coerceIn(0.08, 0.98)
                isDiagnostic && !hasNonDiagnosticAttempt ->
                    // Single diagnostic probe calibrates into SIAP PUSH (<= 56%), never instant KUAT (83%)
                    updated.coerceIn(0.10, 0.56)
                else -> updated.coerceIn(0.05, 0.98)
            }

            if (att.isCorrect) {
                val dtDays = if (prevEpoch > 0L) (att.createdAtEpoch - prevEpoch) / 86_400_000.0 else 1.0
                if (dtDays >= 0.5 || spacedStreak == 0) {
                    spacedStreak = (spacedStreak + 1).coerceAtMost(6)
                }
            } else if (!isDiagnostic) {
                spacedStreak = (spacedStreak - 2).coerceAtLeast(0)
            }
            prevEpoch = att.createdAtEpoch
        }

        val lastEpoch = attemptsOldestFirst.last().createdAtEpoch
        val daysSince = ((nowEpoch - lastEpoch).coerceAtLeast(0L) / 86_400_000.0)
        val stabilityDays = (2.2 * 1.85.pow(spacedStreak.coerceAtMost(6))).coerceIn(1.8, 45.0)
        val retrievability = exp(-daysSince / stabilityDays).coerceIn(0.25, 1.0)
        // Flag Spaced Review once retrievability drops below ~75% (daysSince >= 0.29 * S)
        val due = daysSince >= stabilityDays * 0.29 && pL >= 0.45 && hasNonDiagnosticAttempt
        return Triple(pL, retrievability, due)
    }

    private fun traceOralNode(
        nowEpoch: Long,
        recsOldestFirst: List<OralDrillRecordingEntity>
    ): Triple<Double, Double, Boolean> {
        if (recsOldestFirst.isEmpty()) return Triple(0.20, 1.0, false)
        var pL = 0.24
        var spacedStreak = 0
        var prevEpoch = 0L
        var hasRealRecording = false
        for (rec in recsOldestFirst) {
            val isDiagSeed = rec.filePath.isBlank() && rec.id.startsWith("diag_")
            if (!isDiagSeed) hasRealRecording = true
            val goodSession = if (rec.overallScore > 0) {
                rec.overallScore >= 68 && rec.pausesOver5Sec == 0
            } else {
                rec.selfRating == "SMOOTH" || (rec.pausesOver5Sec == 0 && rec.structureScore >= 65)
            }
            val pSlip = 0.14
            val pGuess = if (isDiagSeed) 0.26 else 0.08
            val pPosterior = if (goodSession) {
                val num = pL * (1.0 - pSlip)
                num / (num + (1.0 - pL) * pGuess)
            } else {
                val num = pL * pSlip
                num / (num + (1.0 - pL) * (1.0 - pGuess))
            }
            val pLearn = if (isDiagSeed) 0.0 else if (goodSession) 0.18 else 0.04
            val updated = pPosterior + (1.0 - pPosterior) * pLearn
            pL = if (isDiagSeed && !hasRealRecording) {
                updated.coerceIn(0.14, 0.56)
            } else {
                updated.coerceIn(0.08, 0.96)
            }
            if (goodSession) {
                val dtDays = if (prevEpoch > 0L) (rec.createdAtEpoch - prevEpoch) / 86_400_000.0 else 1.0
                if (dtDays >= 0.5 || spacedStreak == 0) spacedStreak = (spacedStreak + 1).coerceAtMost(6)
            } else if (!isDiagSeed) {
                spacedStreak = (spacedStreak - 2).coerceAtLeast(0)
            }
            prevEpoch = rec.createdAtEpoch
        }
        val lastEpoch = recsOldestFirst.last().createdAtEpoch
        val daysSince = ((nowEpoch - lastEpoch).coerceAtLeast(0L) / 86_400_000.0)
        val stabilityDays = (2.0 * 1.75.pow(spacedStreak.coerceAtMost(6))).coerceIn(1.6, 35.0)
        val retrievability = exp(-daysSince / stabilityDays).coerceIn(0.25, 1.0)
        val due = daysSince >= stabilityDays * 0.29 && pL >= 0.45 && hasRealRecording
        return Triple(pL, retrievability, due)
    }
}
