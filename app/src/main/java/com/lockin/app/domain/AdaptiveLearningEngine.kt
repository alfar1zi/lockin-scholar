package com.lockin.app.domain

import com.lockin.app.data.local.MasteryNodeEntity
import com.lockin.app.data.local.OralDrillRecordingEntity
import com.lockin.app.data.local.PracticeAttemptEntity
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Progressive 4-tier mastery ladder earned sequentially per topic/skill.
 * Learners must pass Level L before unlocking Level L+1 (no skipping to Tricky/Master).
 */
enum class MasteryLevel(
    val level: Int,
    val code: String,
    val shortLabel: String,
    val fullLabel: String
) {
    LV1_FOUNDATION(1, "FOUNDATION", "Lv 1", "Lv 1 · Fondasi"),
    LV2_STANDARD(2, "STANDARD", "Lv 2", "Lv 2 · Terapan"),
    LV3_TRICKY(3, "TRICKY", "Lv 3", "Lv 3 · Tricky"),
    LV4_MASTER(4, "OLYMPIC_SPEED", "Lv 4", "Lv 4 · Master");

    companion object {
        fun fromLevel(level: Int): MasteryLevel =
            entries.firstOrNull { it.level == level.coerceIn(1, 4) } ?: LV1_FOUNDATION

        fun fromDifficultyCode(code: String): MasteryLevel = when (code.trim().uppercase()) {
            "ZERO_START", "FOUNDATION", "LV1", "LV1_FOUNDATION" -> LV1_FOUNDATION
            "STANDARD", "LV2", "LV2_STANDARD" -> LV2_STANDARD
            "TRICKY", "LV3", "LV3_TRICKY" -> LV3_TRICKY
            "OLYMPIC_SPEED", "MASTER", "LV4", "LV4_MASTER" -> LV4_MASTER
            else -> LV1_FOUNDATION
        }
    }
}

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
    val status: String, // "BELUM DIUKUR", "PERLU PONDASI", "PERLU REVIEW", "SIAP PUSH", "KUAT", "TERKUNCI"
    val guidanceReason: String,
    val unlockedLevel: Int = 1,
    val recommendedLevel: Int = 1,
    val levelProgressCorrect: Int = 0,
    val levelTargetCorrect: Int = 3,
    val remedialModeActive: Boolean = false,
    val blockClearedForNext: Boolean = false,
    val nextLevelRequirementText: String = "",
    val missingPrerequisiteId: String? = null,
    val needsConceptIntro: Boolean = false,
    val confidenceGapDetected: Boolean = false,
    val hasHiddenMisconception: Boolean = false,
    val hasRealPractice: Boolean = false
)

data class AdaptiveLearningPlan(
    val skillStates: List<SkillMasteryState>,
    val topFocusNode: SkillMasteryState?,
    val reviewDueNodes: List<SkillMasteryState>,
    val pillarScores: Map<String, Int>, // MATH, PHYSICS, SPEAKING, WRITING
    val overallReadinessPercent: Int,
    val headlineGuidance: String
)

private data class LevelTraceSummary(
    val unlockedLevel: Int,
    val recommendedLevel: Int,
    val progressAtCurrent: Int,
    val targetForNext: Int,
    val remedialActive: Boolean,
    val blockCleared: Boolean,
    val requirementText: String
)

/**
 * On-device adaptive cognitive model combining:
 * 1. Bayesian Knowledge Tracing (BKT) for per-skill mastery probability P(L_n)
 * 2. FSRS / Ebbinghaus Exponential Retrievability R(dt) for spaced-repetition scheduling
 * 3. Strict Sequential Block Gating (Blok 1 -> Blok 8) + 4-Level Progressive Difficulty Ladder
 *    (Lv 1 Fondasi -> Lv 2 Terapan -> Lv 3 Tricky -> Lv 4 Master) with auto-remedial scaffolding.
 *
 * Designed specifically for 1-learner cold-start accuracy from attempt #1, with zero cloud dependency.
 */
object AdaptiveLearningEngine {

    /**
     * Strict sequential prerequisite curriculum graph.
     * Ordered with immediate predecessor first so the UI always points the learner to the exact block to clear next.
     */
    private val PREREQUISITES: Map<String, List<String>> = mapOf(
        "math_b1_algebra" to emptyList(),
        "math_b2_functions" to listOf("math_b1_algebra"),
        "math_b3_trig" to listOf("math_b2_functions", "math_b1_algebra"),
        "math_b4_calculus" to listOf("math_b3_trig", "math_b2_functions", "math_b1_algebra"),
        "math_b5_sequences" to listOf("math_b4_calculus", "math_b1_algebra"),
        "math_b6_combinatorics" to listOf("math_b5_sequences", "math_b1_algebra"),
        "math_b7_matrices_vectors" to listOf("math_b6_combinatorics", "math_b1_algebra"),
        "math_b8_logic" to listOf("math_b7_matrices_vectors", "math_b1_algebra"),
        "phys_mext_core" to listOf("math_b1_algebra"),
        "eng_oral_math" to emptyList(),
        "eng_interview_academic" to emptyList(),
        "eng_academic_writing" to emptyList()
    )

    fun canPracticeNode(plan: AdaptiveLearningPlan, nodeId: String): Boolean {
        val state = plan.skillStates.firstOrNull { it.nodeId == nodeId } ?: return true
        return state.prerequisitesMet
    }

    fun isLevelUnlocked(plan: AdaptiveLearningPlan, nodeId: String, requestedLevel: Int): Boolean {
        val state = plan.skillStates.firstOrNull { it.nodeId == nodeId } ?: return requestedLevel <= 1
        return state.prerequisitesMet && requestedLevel.coerceIn(1, 4) <= state.unlockedLevel
    }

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

        val nodeIdSet = examNodes.map { it.id }.toSet()
        val attemptsByNode = practiceAttempts.groupBy {
            if (it.nodeId == "eng_writing_academic") "eng_academic_writing" else it.nodeId
        }
        val oralMathRecs = oralRecordings.filter { it.promptType == "ORAL_MATH" }.sortedBy { it.createdAtEpoch }
        val interviewAndIeltsRecs = oralRecordings.filter { it.promptType != "ORAL_MATH" }.sortedBy { it.createdAtEpoch }

        // First pass: compute raw BKT + Retrievability + Earned Level Progression per node
        val rawBktMap = mutableMapOf<String, Double>()
        val rawRetMap = mutableMapOf<String, Double>()
        val rawCountMap = mutableMapOf<String, Int>()
        val realCountMap = mutableMapOf<String, Int>()
        val reviewDueMap = mutableMapOf<String, Boolean>()
        val levelSummaryMap = mutableMapOf<String, LevelTraceSummary>()

        for (node in examNodes) {
            when (node.id) {
                "eng_oral_math" -> {
                    val (pL, ret, due) = traceOralNode(nowEpoch, oralMathRecs)
                    rawBktMap[node.id] = pL
                    rawRetMap[node.id] = ret
                    rawCountMap[node.id] = oralMathRecs.size
                    realCountMap[node.id] = oralMathRecs.count { it.filePath.isNotBlank() || !it.id.startsWith("diag_") }
                    reviewDueMap[node.id] = due
                    levelSummaryMap[node.id] = traceOralLevelProgress(oralMathRecs, (pL * 100.0).roundToInt(), node.stage == "PROVEN")
                }
                "eng_interview_academic" -> {
                    val (pL, ret, due) = traceOralNode(nowEpoch, interviewAndIeltsRecs)
                    rawBktMap[node.id] = pL
                    rawRetMap[node.id] = ret
                    rawCountMap[node.id] = interviewAndIeltsRecs.size
                    realCountMap[node.id] = interviewAndIeltsRecs.count { it.filePath.isNotBlank() || !it.id.startsWith("diag_") }
                    reviewDueMap[node.id] = due
                    levelSummaryMap[node.id] = traceOralLevelProgress(interviewAndIeltsRecs, (pL * 100.0).roundToInt(), node.stage == "PROVEN")
                }
                "eng_academic_writing" -> {
                    val atts = attemptsByNode[node.id].orEmpty().sortedBy { it.createdAtEpoch }
                    val (pL, ret, due) = tracePracticeNode(nowEpoch, node, atts)
                    rawBktMap[node.id] = pL
                    rawRetMap[node.id] = ret
                    rawCountMap[node.id] = atts.size
                    realCountMap[node.id] = atts.count { it.difficulty != "DIAGNOSTIC" }
                    reviewDueMap[node.id] = due
                    levelSummaryMap[node.id] = traceWritingLevelProgress(atts, (pL * 100.0).roundToInt(), node.stage == "PROVEN")
                }
                else -> {
                    val atts = attemptsByNode[node.id].orEmpty().sortedBy { it.createdAtEpoch }
                    val (pL, ret, due) = tracePracticeNode(nowEpoch, node, atts)
                    rawBktMap[node.id] = pL
                    rawRetMap[node.id] = ret
                    rawCountMap[node.id] = atts.size
                    realCountMap[node.id] = atts.count { it.difficulty != "DIAGNOSTIC" }
                    reviewDueMap[node.id] = due
                    levelSummaryMap[node.id] = traceStemLevelProgress(atts, (pL * 100.0).roundToInt(), node.stage == "PROVEN")
                }
            }
        }

        val titleById = examNodes.associate { it.id to it.title.substringBefore(" (").trim() }

        // Second pass: evaluate strict sequential prerequisite gates & ZPD status
        val states = examNodes.map { node ->
            val pL = rawBktMap[node.id] ?: 0.20
            val ret = rawRetMap[node.id] ?: 1.0
            val count = rawCountMap[node.id] ?: 0
            val realCount = realCountMap[node.id] ?: 0
            val due = reviewDueMap[node.id] ?: false
            val lvl = levelSummaryMap[node.id] ?: LevelTraceSummary(1, 1, 0, 3, false, false, "")
            val effective = (pL * (0.45 + 0.55 * ret)).coerceIn(0.05, 0.99)

            val activePrereqs = PREREQUISITES[node.id].orEmpty().filter { it in nodeIdSet }
            val blockingPrereqId = activePrereqs.firstOrNull { pid ->
                val pSummary = levelSummaryMap[pid]
                val pBkt = rawBktMap[pid] ?: 0.20
                if (node.id == "phys_mext_core") {
                    val clearedLv1 = (pSummary?.unlockedLevel ?: 1) >= 2
                    !clearedLv1 && pBkt < 0.50
                } else {
                    !(pSummary?.blockCleared ?: false)
                }
            }
            val prereqsMet = blockingPrereqId == null
            val missingPrereqTitle = blockingPrereqId?.let { titleById[it] ?: it }

            // Never display misleading non-zero mastery percentages on a locked block with zero real practice
            // (e.g., Blok 4 Calculus right after Diagnostic Placement).
            val hideLockedDiagPct = !prereqsMet && realCount == 0
            val bktPct = if (hideLockedDiagPct) 0 else (pL * 100.0).roundToInt().coerceIn(5, 99)
            val retPct = (ret * 100.0).roundToInt().coerceIn(25, 100)
            val effPct = if (hideLockedDiagPct) 0 else (effective * 100.0).roundToInt().coerceIn(5, 99)

            val status = when {
                due -> "PERLU REVIEW"
                !prereqsMet -> "TERKUNCI"
                count == 0 -> "BELUM DIUKUR"
                lvl.remedialActive || effPct < 48 -> "PERLU PONDASI"
                lvl.unlockedLevel < 4 && effPct < 78 -> "SIAP PUSH"
                lvl.unlockedLevel >= 3 && effPct >= 78 -> "KUAT"
                else -> "SIAP PUSH"
            }

            val nodeAtts = attemptsByNode[node.id].orEmpty().sortedBy { it.createdAtEpoch }
            val latestNonDiag = nodeAtts.filter { it.difficulty != "DIAGNOSTIC" }
            val needsConceptIntro = nodeAtts.any { it.errorTag == "BELUM_PERNAH" } &&
                latestNonDiag.count { it.isCorrect } < 2
            val confidenceGap = nodeAtts.takeLast(4).any {
                it.errorTag == "RAGU_TAPI_BENAR" || it.errorTag == "BENAR_PAKAI_HINT" || it.recognizedWorkflowNote.contains("QUAD:RAGU_TAPI_BENAR")
            }
            val hiddenMiscon = nodeAtts.takeLast(3).any {
                !it.isCorrect && it.recognizedWorkflowNote.contains("QUAD:YAKIN_TAPI_SALAH")
            }

            val reason = when {
                !prereqsMet && node.id == "phys_mext_core" ->
                    "Terkunci: selesaikan Lv 1 (Fondasi) pada $missingPrereqTitle dulu agar aljabar fisika lancar."
                !prereqsMet ->
                    "Terkunci: luluskan $missingPrereqTitle sampai Lv 2 (Terapan, BKT >=65%) dulu untuk naik blok."
                needsConceptIntro ->
                    "Mode Fondasi Nol: materi ini ditandai 'Belum Pernah / No Clue'. Buka Hint 1-3 + baca langkah dasar sebelum mengerjakan mandiri."
                hiddenMiscon ->
                    "Miskonsepsi Tersembunyi: kamu sempat yakin tapi salah di sini. Ulang 2 soal pola ini dengan cek tanda/rumus eksplisit."
                confidenceGap && effPct >= 48 ->
                    "Confidence Gap (Tahu tapi Ga Pede): jawabanmu benar namun masih ragu/pakai Hint. Kerjakan 2 soal mandiri tanpa Hint + jelaskan lisan 15d."
                lvl.remedialActive ->
                    "Mode Remedial Aktif: 2 kesalahan berturut terdeteksi. Kuatkan 2 soal di ${MasteryLevel.fromLevel(lvl.recommendedLevel).fullLabel} dulu."
                status == "BELUM DIUKUR" ->
                    "Mulai dari Lv 1 (Fondasi): kerjakan 3 soal benar agar Lv 2 (Terapan) terbuka."
                status == "PERLU REVIEW" ->
                    "Retensi memori turun ke $retPct%. Ulang 2 soal agar stabilitas memori naik."
                status == "PERLU PONDASI" ->
                    "${MasteryLevel.fromLevel(lvl.unlockedLevel).fullLabel} · BKT $bktPct%. ${lvl.requirementText}"
                status == "SIAP PUSH" ->
                    "${MasteryLevel.fromLevel(lvl.unlockedLevel).fullLabel} · ${lvl.requirementText}"
                else ->
                    "${MasteryLevel.fromLevel(lvl.unlockedLevel).fullLabel} · Penguasaan kuat ($bktPct%, retensi $retPct%). ${lvl.requirementText}"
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
                guidanceReason = reason,
                unlockedLevel = if (prereqsMet) lvl.unlockedLevel else 1,
                recommendedLevel = if (prereqsMet) lvl.recommendedLevel else 1,
                levelProgressCorrect = lvl.progressAtCurrent,
                levelTargetCorrect = lvl.targetForNext,
                remedialModeActive = prereqsMet && (lvl.remedialActive || hiddenMiscon),
                blockClearedForNext = lvl.blockCleared,
                nextLevelRequirementText = if (!prereqsMet) {
                    if (node.id == "phys_mext_core") "Buka dengan lulus Lv 1 $missingPrereqTitle"
                    else "Buka dengan lulus Lv 1-2 $missingPrereqTitle"
                } else lvl.requirementText,
                missingPrerequisiteId = blockingPrereqId,
                needsConceptIntro = needsConceptIntro,
                confidenceGapDetected = confidenceGap,
                hasHiddenMisconception = hiddenMiscon,
                hasRealPractice = realCount > 0
            )
        }

        // Zone of Proximal Development (ZPD) ranking: unlocked & active frontier first, NEVER recommend a locked block
        val topFocus = states
            .sortedWith(
                compareBy<SkillMasteryState> { !it.prerequisitesMet }
                    .thenBy {
                        when (it.status) {
                            "PERLU PONDASI" -> 0
                            "PERLU REVIEW" -> 1
                            "BELUM DIUKUR" -> 2
                            "SIAP PUSH" -> 3
                            "KUAT" -> 4
                            else -> 5
                        }
                    }
                    .thenBy { it.unlockedLevel }
                    .thenBy { it.effectiveMasteryPercent }
            )
            .firstOrNull()

        val reviewDue = states.filter { it.prerequisitesMet && it.needsSpacedReview }

        fun pillarAvg(predicate: (SkillMasteryState) -> Boolean): Int {
            val allInPillar = states.filter(predicate)
            val measured = allInPillar.filter { it.attemptsCount > 0 && it.effectiveMasteryPercent > 0 }
            if (measured.isEmpty()) return 0
            val sum = allInPillar.sumOf {
                if (it.attemptsCount > 0 && it.effectiveMasteryPercent > 0) it.effectiveMasteryPercent else 0
            }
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
                "Mulai dengan Tes Pemetaan Awal (~6 menit), lalu bangun level bertahap dari Blok 1 Lv 1 (Fondasi)."
            topFocus != null && topFocus.remedialModeActive ->
                "Remedial ${topFocus.title}: kuatkan 2 soal pondasi dulu sebelum lanjut ke ${MasteryLevel.fromLevel(topFocus.unlockedLevel).shortLabel}."
            topFocus != null && topFocus.status == "PERLU PONDASI" ->
                "Prioritas #1: ${topFocus.title} (${MasteryLevel.fromLevel(topFocus.unlockedLevel).shortLabel} · BKT ${topFocus.bktMasteryPercent}%). ${topFocus.nextLevelRequirementText}"
            topFocus != null && topFocus.status == "PERLU REVIEW" ->
                "Spaced Review: ${topFocus.title} (retensi ${topFocus.retrievabilityPercent}%). Kerjakan 2 soal agar stabilitas naik."
            topFocus != null ->
                "Fokus Aktif: ${topFocus.title} (${MasteryLevel.fromLevel(topFocus.unlockedLevel).fullLabel}). ${topFocus.nextLevelRequirementText}"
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
     * Deterministic sequential 4-level ladder for Math & Physics nodes.
     * Enforces strict earned progression: Lv 1 -> Lv 2 -> Lv 3 (Tricky) -> Lv 4 (Master).
     * Never jumps levels from a single diagnostic probe.
     */
    private fun traceStemLevelProgress(
        attemptsOldestFirst: List<PracticeAttemptEntity>,
        bktPct: Int,
        isStageProven: Boolean
    ): LevelTraceSummary {
        val realAttempts = attemptsOldestFirst.filter { it.difficulty != "DIAGNOSTIC" }
        if (isStageProven && realAttempts.isEmpty()) {
            return LevelTraceSummary(
                unlockedLevel = 3,
                recommendedLevel = 3,
                progressAtCurrent = 0,
                targetForNext = 3,
                remedialActive = false,
                blockCleared = true,
                requirementText = "Blok lulus · 0/3 benar Lv 3 (Tricky) menuju Lv 4"
            )
        }

        // Count attempts & recent accuracy per difficulty level sequentially
        val byLevel = mutableMapOf<Int, MutableList<PracticeAttemptEntity>>()
        for (att in realAttempts) {
            val lvl = MasteryLevel.fromDifficultyCode(att.difficulty).level
            byLevel.getOrPut(lvl) { mutableListOf() }.add(att)
        }

        fun levelPassed(lvl: Int, minCorrect: Int, minAcc: Double, minBkt: Int, maxAvgSec: Double = 999.0): Boolean {
            // Credit attempts done at level >= lvl so practicing a higher unlocked level still counts cleanly
            val pool = realAttempts.filter { MasteryLevel.fromDifficultyCode(it.difficulty).level >= lvl }
            val atThisLevel = byLevel[lvl].orEmpty()
            val targetPool = if (atThisLevel.isNotEmpty()) atThisLevel else pool
            val correctCount = targetPool.count { it.isCorrect }
            if (correctCount < minCorrect) return false
            val recent = targetPool.takeLast(5)
            val recentAcc = recent.count { it.isCorrect }.toDouble() / recent.size.coerceAtLeast(1)
            val avgSec = recent.map { it.durationSeconds }.average()
            return recentAcc >= minAcc && bktPct >= minBkt && avgSec <= maxAvgSec
        }

        var unlocked = 1
        val lv1Passed = levelPassed(1, minCorrect = 3, minAcc = 0.68, minBkt = 50)
        if (lv1Passed) unlocked = 2

        val lv2Passed = unlocked >= 2 && levelPassed(2, minCorrect = 3, minAcc = 0.72, minBkt = 65)
        if (lv2Passed) unlocked = 3

        val lv3Passed = unlocked >= 3 && levelPassed(3, minCorrect = 3, minAcc = 0.75, minBkt = 80, maxAvgSec = 85.0)
        if (lv3Passed) unlocked = 4

        val blockCleared = isStageProven || (unlocked >= 3 && bktPct >= 65)

        // Adaptive auto-remedial detection: last 2 attempts failed OR >=2 wrong in last 3 with latest wrong
        val last3 = realAttempts.takeLast(3)
        val last2 = realAttempts.takeLast(2)
        val remedialActive = (last2.size == 2 && last2.all { !it.isCorrect }) ||
            (last3.size == 3 && last3.count { !it.isCorrect } >= 2 && !last3.last().isCorrect)

        val recommended = if (remedialActive) (unlocked - 1).coerceAtLeast(1) else unlocked
        val currentPool = byLevel[unlocked].orEmpty()
        val progressCurrent = currentPool.count { it.isCorrect }.coerceAtMost(3)

        val reqText = when (unlocked) {
            1 -> "$progressCurrent/3 benar di Lv 1 (Fondasi) + BKT >=50% untuk buka Lv 2"
            2 -> "$progressCurrent/3 benar di Lv 2 (Terapan) + BKT >=65% untuk buka Lv 3 Tricky & Blok Berikutnya"
            3 -> "$progressCurrent/3 benar di Lv 3 (Tricky, <=85d) + BKT >=80% untuk buka Lv 4 Master"
            else -> "Level maksimal terbuka (Lv 4 Master · BKT $bktPct%). Pertahankan tempo <50d."
        }

        return LevelTraceSummary(
            unlockedLevel = unlocked,
            recommendedLevel = recommended,
            progressAtCurrent = if (unlocked == 4) 3 else progressCurrent,
            targetForNext = 3,
            remedialActive = remedialActive,
            blockCleared = blockCleared,
            requirementText = reqText
        )
    }

    private fun traceOralLevelProgress(
        recsOldestFirst: List<OralDrillRecordingEntity>,
        bktPct: Int,
        isStageProven: Boolean
    ): LevelTraceSummary {
        val realRecs = recsOldestFirst.filter { it.filePath.isNotBlank() || !it.id.startsWith("diag_") }
        fun scoreOf(r: OralDrillRecordingEntity): Int = when {
            r.overallScore > 0 -> r.overallScore
            r.structureScore > 0 -> r.structureScore
            r.selfRating == "SMOOTH" -> 74
            else -> 48
        }
        val passLv1 = realRecs.count { scoreOf(it) >= 52 && it.pausesOver5Sec <= 1 }
        val passLv2 = realRecs.count { scoreOf(it) >= 65 && it.pausesOver5Sec == 0 }
        val passLv3 = realRecs.count { scoreOf(it) >= 76 && it.pausesOver5Sec == 0 && it.fillerStretchCount <= 1 }

        var unlocked = 1
        if (passLv1 >= 2 && bktPct >= 48) unlocked = 2
        if (unlocked >= 2 && passLv2 >= 2 && bktPct >= 65) unlocked = 3
        if (unlocked >= 3 && passLv3 >= 2 && bktPct >= 78) unlocked = 4

        val last2 = realRecs.takeLast(2)
        val remedial = last2.size == 2 && last2.all { scoreOf(it) < 55 || it.pausesOver5Sec >= 2 }
        val recommended = if (remedial) (unlocked - 1).coerceAtLeast(1) else unlocked
        val progressCurrent = when (unlocked) {
            1 -> passLv1.coerceAtMost(2)
            2 -> passLv2.coerceAtMost(2)
            3 -> passLv3.coerceAtMost(2)
            else -> 2
        }
        val reqText = when (unlocked) {
            1 -> "$progressCurrent/2 rekaman >=52 tanpa macet >5d untuk buka Lv 2"
            2 -> "$progressCurrent/2 rekaman terstruktur >=65 (0 jeda >5d) untuk buka Lv 3"
            3 -> "$progressCurrent/2 rekaman lancar >=76 (minim filler) untuk buka Lv 4"
            else -> "Lv 4 Speaking Master tercapai (BKT $bktPct%)."
        }
        return LevelTraceSummary(
            unlockedLevel = unlocked,
            recommendedLevel = recommended,
            progressAtCurrent = progressCurrent,
            targetForNext = 2,
            remedialActive = remedial,
            blockCleared = isStageProven || unlocked >= 3,
            requirementText = reqText
        )
    }

    private fun traceWritingLevelProgress(
        attemptsOldestFirst: List<PracticeAttemptEntity>,
        bktPct: Int,
        isStageProven: Boolean
    ): LevelTraceSummary {
        val realEssays = attemptsOldestFirst.filter { it.difficulty != "DIAGNOSTIC" }
        val passLv1 = realEssays.count { it.scratchpadStrokes >= 55 }
        val passLv2 = realEssays.count { it.scratchpadStrokes >= 66 }
        val passLv3 = realEssays.count { it.scratchpadStrokes >= 76 && it.scratchpadErases == 0 }

        var unlocked = 1
        if (passLv1 >= 2 && bktPct >= 48) unlocked = 2
        if (unlocked >= 2 && passLv2 >= 2 && bktPct >= 65) unlocked = 3
        if (unlocked >= 3 && passLv3 >= 2 && bktPct >= 78) unlocked = 4

        val last2 = realEssays.takeLast(2)
        val remedial = last2.size == 2 && last2.all { it.scratchpadStrokes < 52 }
        val recommended = if (remedial) (unlocked - 1).coerceAtLeast(1) else unlocked
        val progressCurrent = when (unlocked) {
            1 -> passLv1.coerceAtMost(2)
            2 -> passLv2.coerceAtMost(2)
            3 -> passLv3.coerceAtMost(2)
            else -> 2
        }
        val reqText = when (unlocked) {
            1 -> "$progressCurrent/2 esai skor >=55 untuk buka Lv 2"
            2 -> "$progressCurrent/2 esai skor >=66 (kohesi utuh) untuk buka Lv 3"
            3 -> "$progressCurrent/2 esai skor >=76 (0 informal, complex sentences) untuk buka Lv 4"
            else -> "Lv 4 Academic Writing Master tercapai (BKT $bktPct%)."
        }
        return LevelTraceSummary(
            unlockedLevel = unlocked,
            recommendedLevel = recommended,
            progressAtCurrent = progressCurrent,
            targetForNext = 2,
            remedialActive = remedial,
            blockCleared = isStageProven || unlocked >= 3,
            requirementText = reqText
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
            val isZeroExposure = att.errorTag == "BELUM_PERNAH"
            val isSkipped = att.errorTag == "BELUM_TAHU" || att.errorTag == "KOSONG" || isZeroExposure
            val isUnsureCorrect = att.errorTag == "RAGU_TAPI_BENAR" || att.errorTag == "BENAR_PAKAI_HINT"
            val isHiddenMiscon = !att.isCorrect && att.recognizedWorkflowNote.contains("QUAD:YAKIN_TAPI_SALAH")
            val isWriting = att.nodeId == "eng_writing_academic" || att.nodeId == "eng_academic_writing"

            if (isZeroExposure && !hasNonDiagnosticAttempt) {
                pL = minOf(pL, 0.12)
                prevEpoch = att.createdAtEpoch
                continue
            }
            if (isDiagnostic && isSkipped) {
                if (!hasNonDiagnosticAttempt) pL = minOf(pL, 0.14)
                prevEpoch = att.createdAtEpoch
                continue
            }
            if (!isDiagnostic) hasNonDiagnosticAttempt = true

            val pGuess = when {
                isDiagnostic -> 0.25
                isUnsureCorrect -> 0.18
                isWriting -> 0.05
                else -> 0.08
            }
            val pSlip = when {
                isHiddenMiscon -> 0.05 // Confident-yet-wrong is a true misconception, not a careless slip
                isDiagnostic -> 0.12
                att.errorTag == "SALAH_TANDA" || att.errorTag == "TERBURU_BURU" -> 0.18
                att.errorTag == "SELISIH_HITUNG" -> 0.15
                else -> 0.10
            }
            val pLearn = when {
                isDiagnostic -> 0.0
                isSkipped -> 0.0
                isWriting -> if (att.isCorrect) 0.18 else 0.06
                isUnsureCorrect -> 0.09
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
                rec.overallScore >= 65 && rec.pausesOver5Sec == 0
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
