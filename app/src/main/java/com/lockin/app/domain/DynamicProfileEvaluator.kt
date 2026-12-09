package com.lockin.app.domain

import com.lockin.app.data.local.AchievementEntity
import com.lockin.app.data.local.MasteryNodeEntity
import com.lockin.app.data.local.ScholarshipDocumentEntity
import com.lockin.app.data.local.ScholarshipEntity
import com.lockin.app.data.preferences.LockInSettings
import kotlin.math.roundToInt

data class DynamicApplicantProfile(
    val verifiedIelts: Double,
    val verifiedToeic: Int,
    val verifiedTopik: Int,
    val verifiedJlpt: Int?,
    val hasStandardizedTest: Boolean,
    val verifiedDocsCount: Int,
    val totalDocsCount: Int,
    val achievementBonusPoints: Int,
    val githubTechRepos: Int
)

data class EvaluatedScholarship(
    val scholarship: ScholarshipEntity,
    val isEligibleNow: Boolean,
    val dynamicGateMessage: String,
    val daysRemaining: Long,
    val readinessPercent: Int,
    val docsReadyCount: Int,
    val docsTotalCount: Int
)

object DynamicProfileEvaluator {

    fun buildProfile(
        documents: List<ScholarshipDocumentEntity>,
        achievements: List<AchievementEntity>,
        settings: LockInSettings
    ): DynamicApplicantProfile {
        val uploadedDocs = documents.filter {
            !it.localFileUri.isNullOrBlank() && (it.status == "READY" || it.status == "SUBMITTED")
        }

        val ieltsScores = buildList {
            achievements.filter { it.category == "LANGUAGE_IELTS" }.forEach { add(it.extractedScore) }
            uploadedDocs.filter { it.category == "LANGUAGE" && it.extractedScore != null && it.extractedScore <= 9.0 }
                .forEach { add(it.extractedScore!!) }
        }
        val maxIelts = ieltsScores.maxOrNull() ?: 0.0

        val toeicScores = buildList {
            achievements.filter { it.category == "LANGUAGE_TOEIC" }.forEach { add(it.extractedScore.toInt()) }
            uploadedDocs.filter { it.category == "LANGUAGE" && it.extractedScore != null && it.extractedScore >= 100.0 }
                .forEach { add(it.extractedScore!!.toInt()) }
        }
        val maxToeic = toeicScores.maxOrNull() ?: 0

        val maxTopik = achievements.filter { it.category == "LANGUAGE_TOPIK" }
            .maxOfOrNull { it.extractedScore.toInt() } ?: 0

        val bestJlpt = achievements.filter { it.category == "LANGUAGE_JLPT" }
            .minOfOrNull { it.extractedScore.toInt() }

        val hasStdTest = achievements.any { it.category == "STANDARDIZED_TEST" } ||
            uploadedDocs.any { it.category == "STANDARDIZED_TEST" }

        val achievementPoints = achievements.sumOf { it.verifiedPoints }
        val githubBonus = (settings.githubTechRepoCount * 6).coerceAtMost(24)

        return DynamicApplicantProfile(
            verifiedIelts = maxIelts,
            verifiedToeic = maxToeic,
            verifiedTopik = maxTopik,
            verifiedJlpt = bestJlpt,
            hasStandardizedTest = hasStdTest,
            verifiedDocsCount = uploadedDocs.size,
            totalDocsCount = documents.size,
            achievementBonusPoints = (achievementPoints + githubBonus).coerceAtMost(100),
            githubTechRepos = settings.githubTechRepoCount
        )
    }

    // IELTS baseline certificate expiry: 29 March 2027 23:59 WIB
    private const val BASELINE_IELTS_EXPIRY_EPOCH = 1806339540000L

    fun evaluateAll(
        nowEpoch: Long,
        scholarships: List<ScholarshipEntity>,
        documents: List<ScholarshipDocumentEntity>,
        achievements: List<AchievementEntity>,
        masteryNodes: List<MasteryNodeEntity>,
        settings: LockInSettings,
        adaptiveReadinessPercent: Int? = null
    ): List<EvaluatedScholarship> {
        val profile = buildProfile(documents, achievements, settings)
        val hasFreshIeltsAchievement = achievements.any { it.category == "LANGUAGE_IELTS" && it.createdAtEpoch > 1774742400000L }
        val ieltsExpired = profile.verifiedIelts > 0.0 && !hasFreshIeltsAchievement && nowEpoch > BASELINE_IELTS_EXPIRY_EPOCH
        val effectiveIelts = if (ieltsExpired) 0.0 else profile.verifiedIelts

        val mathNodes = masteryNodes.filter { it.pillar == "MATH" }
        val mathProgress = if (mathNodes.isEmpty()) 0.0 else mathNodes.map { node ->
            val pRatio = if (node.targetProblems > 0) node.completedProblems.toDouble() / node.targetProblems else 0.0
            val mRatio = if (node.targetMinutes > 0) node.loggedMinutes.toDouble() / node.targetMinutes else 0.0
            maxOf(pRatio, mRatio).coerceIn(0.0, 1.0)
        }.average()
        val academicReadinessRatio = if (adaptiveReadinessPercent != null && adaptiveReadinessPercent > 0) {
            maxOf(mathProgress, adaptiveReadinessPercent / 100.0)
        } else mathProgress

        return scholarships.map { sch ->
            val relDocs = documents.filter { it.scholarshipId == null || it.scholarshipId == sch.id }
            val readyDocs = relDocs.count {
                !it.localFileUri.isNullOrBlank() && (it.status == "READY" || it.status == "SUBMITTED")
            }
            val docRatio = if (relDocs.isEmpty()) 0.0 else readyDocs.toDouble() / relDocs.size
            val hasPendingApostille = relDocs.any {
                it.category == "LEGAL" &&
                    it.title.contains("apostille", ignoreCase = true) &&
                    (it.localFileUri.isNullOrBlank() || (it.status != "READY" && it.status != "SUBMITTED"))
            }

            // Verified applicant 5-semester baseline avg is 89.2 (90.0 if final diploma transcript verified in Vault)
            val hasVerifiedDiploma = documents.any {
                it.category == "ACADEMIC" &&
                    (it.title.contains("ijazah", ignoreCase = true) || it.title.contains("diploma", ignoreCase = true)) &&
                    !it.localFileUri.isNullOrBlank() && (it.status == "READY" || it.status == "SUBMITTED")
            }
            val applicantAvg = if (hasVerifiedDiploma) 90.0 else 89.2
            val avgScoreOk = sch.minAvgScore <= 0.0 || applicantAvg >= sch.minAvgScore

            val langOk = when {
                sch.minIelts <= 0.0 && sch.minToeic <= 0 -> true
                sch.minIelts > 0.0 && effectiveIelts >= sch.minIelts -> true
                sch.minToeic > 0 && profile.verifiedToeic >= sch.minToeic -> true
                else -> false
            }
            val stdTestOk = !sch.requiresStandardizedTest || profile.hasStandardizedTest
            val eligibleNow = langOk && stdTestOk && avgScoreOk

            val missingReasons = mutableListOf<String>()
            if (!avgScoreOk) {
                missingReasons.add("Rata-rata rapor < ${sch.minAvgScore}")
            }
            if (!langOk) {
                val reqParts = mutableListOf<String>()
                if (sch.minIelts > 0.0) reqParts.add(if (ieltsExpired) "IELTS baru (skor lama kedaluwarsa)" else "IELTS >= ${sch.minIelts}")
                if (sch.minToeic > 0) reqParts.add("TOEIC >= ${sch.minToeic}")
                missingReasons.add("Belum unggah bukti ${reqParts.joinToString(" atau ")}")
            }
            if (!stdTestOk) {
                missingReasons.add("Butuh unggah skor Standardized Test (SAT/UTBK)")
            }

            val gateMessage = if (eligibleNow) {
                val extra = buildList {
                    if (effectiveIelts > 0.0) add("IELTS $effectiveIelts terunggah")
                    if (profile.verifiedToeic > 0) add("TOEIC ${profile.verifiedToeic} terunggah")
                    if (profile.achievementBonusPoints > 0) add("+${profile.achievementBonusPoints} poin holistik")
                    if (hasPendingApostille) add("Perlu Apostille di Vault")
                }
                if (extra.isEmpty()) "MEMENUHI GATE AKADEMIK (Unggah dokumen ke Vault untuk naikkan readiness)"
                else "MEMENUHI GATE: ${extra.joinToString(" | ")}"
            } else if (sch.targetTier == "DREAM_REACH") {
                "TARGET IMPIAN (COCOK TUJUAN): ${missingReasons.joinToString(" + ")}"
            } else {
                "TERKUNCI SEMENTARA: ${missingReasons.joinToString(" + ")}"
            }

            val holisticRatio = (profile.achievementBonusPoints / 40.0).coerceIn(0.0, 1.0)
            val readiness = ((docRatio * 0.50) + (academicReadinessRatio * 0.35) + (holisticRatio * 0.15)) * 100.0
            val days = if (sch.deadlineEpoch > 0L) ((sch.deadlineEpoch - nowEpoch) / 86_400_000L) else -1L

            EvaluatedScholarship(
                scholarship = sch,
                isEligibleNow = eligibleNow,
                dynamicGateMessage = gateMessage,
                daysRemaining = days,
                readinessPercent = readiness.roundToInt().coerceIn(0, 100),
                docsReadyCount = readyDocs,
                docsTotalCount = relDocs.size
            )
        }
    }
}
