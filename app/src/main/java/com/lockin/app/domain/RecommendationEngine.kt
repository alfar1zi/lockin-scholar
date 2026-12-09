package com.lockin.app.domain

import com.lockin.app.data.local.MasteryNodeEntity
import com.lockin.app.data.local.PortfolioProjectEntity
import com.lockin.app.data.local.ScholarshipDocumentEntity
import com.lockin.app.data.local.ScholarshipEntity

data class NextActionRecommendation(
    val title: String,
    val subtitle: String,
    val category: String,
    val linkedId: String,
    val suggestedMinutes: Int,
    val urgencyTag: String
)

object RecommendationEngine {

    fun recommendNextAction(
        nowEpoch: Long,
        scholarships: List<ScholarshipEntity>,
        documents: List<ScholarshipDocumentEntity>,
        masteryNodes: List<MasteryNodeEntity>,
        projects: List<PortfolioProjectEntity>,
        mextEnabled: Boolean,
        adaptivePlan: AdaptiveLearningPlan? = null,
        diagnosticCompleted: Boolean = true
    ): NextActionRecommendation {
        if (!diagnosticCompleted) {
            return NextActionRecommendation(
                title = "Tes Pemetaan Awal (6 Menit)",
                subtitle = "Ukur titik mulai Aljabar, Kalkulus, Fisika, Logika, Writing & Speaking agar jadwalmu akurat.",
                category = "DIAGNOSTIC",
                linkedId = "diagnostic_placement",
                suggestedMinutes = 6,
                urgencyTag = "LANGKAH 1 · PEMETAAN AWAL"
            )
        }

        val nearestOpen = scholarships
            .filter { it.status == "OPEN" && it.deadlineEpoch > nowEpoch }
            .minByOrNull { it.deadlineEpoch }

        val daysToNearest = nearestOpen?.let { ((it.deadlineEpoch - nowEpoch) / 86_400_000L) } ?: 999L

        val urgentDoc = documents
            .filter { it.localFileUri.isNullOrBlank() || (it.status != "READY" && it.status != "SUBMITTED") }
            .filter { it.category in setOf("LEGAL", "REFERENCE", "MEDICAL", "LANGUAGE") || daysToNearest <= 45 }
            .minByOrNull { it.dueDateEpoch }

        if (urgentDoc != null && daysToNearest <= 50) {
            return NextActionRecommendation(
                title = "Siapkan & Unggah: ${urgentDoc.title}",
                subtitle = urgentDoc.notes,
                category = "ADMIN",
                linkedId = urgentDoc.id,
                suggestedMinutes = 45,
                urgencyTag = "DOC KRITIS | ${daysToNearest}H MENUJU ${nearestOpen?.name ?: "DEADLINE"}"
            )
        }

        val activeNodes = masteryNodes.filter { node ->
            mextEnabled || node.pillar != "JAPANESE"
        }

        // BKT + ZPD Adaptive Priority overrides static order whenever cognitive model has a concrete focus
        val adaptiveTarget = adaptivePlan?.topFocusNode
        if (adaptiveTarget != null && adaptiveTarget.attemptsCount > 0 && daysToNearest <= 150) {
            val matchedNode = activeNodes.firstOrNull { it.id == adaptiveTarget.nodeId }
            if (matchedNode != null) {
                val mins = when {
                    adaptiveTarget.needsSpacedReview -> 25
                    matchedNode.pillar == "ENGLISH" -> 30
                    else -> 50
                }
                val tag = if (adaptiveTarget.needsSpacedReview) {
                    "SPACED REVIEW · RETENSI ${adaptiveTarget.retrievabilityPercent}%"
                } else {
                    "ADAPTIF BKT · ${adaptiveTarget.bktMasteryPercent}% (${adaptiveTarget.status})"
                }
                return NextActionRecommendation(
                    title = matchedNode.title,
                    subtitle = adaptiveTarget.guidanceReason,
                    category = matchedNode.pillar,
                    linkedId = matchedNode.id,
                    suggestedMinutes = mins,
                    urgencyTag = tag
                )
            }
        }
        val nextMathOrOral = activeNodes
            .filter { it.trackType == "SCHOLARSHIP" && it.stage != "PROVEN" }
            .sortedWith(compareBy<MasteryNodeEntity> {
                when (it.pillar) {
                    "MATH" -> 0
                    "ENGLISH" -> 1
                    "PHYSICS" -> 2
                    else -> 3
                }
            }.thenBy { it.orderIndex })
            .firstOrNull()

        if (nextMathOrOral != null && daysToNearest <= 120) {
            val mins = if (nextMathOrOral.pillar == "ENGLISH") 30 else 50
            return NextActionRecommendation(
                title = nextMathOrOral.title,
                subtitle = "${nextMathOrOral.completedProblems}/${nextMathOrOral.targetProblems} soal | ${nextMathOrOral.description}",
                category = nextMathOrOral.pillar,
                linkedId = nextMathOrOral.id,
                suggestedMinutes = mins,
                urgencyTag = "PRIORITAS UJIAN & SKILL"
            )
        }

        val activeProject = projects.firstOrNull { it.status == "ACTIVE" }
            ?: projects.firstOrNull { it.status == "PLANNED" }
        val nextMastery = activeNodes
            .filter { it.trackType == "EVERGREEN_MASTERY" && it.stage != "PROVEN" }
            .minByOrNull { it.orderIndex }

        if (activeProject != null && (nextMastery == null || activeProject.loggedMinutes <= nextMastery.loggedMinutes)) {
            return NextActionRecommendation(
                title = "Portofolio: ${activeProject.title}",
                subtitle = activeProject.essayHookNote,
                category = "PROJECT",
                linkedId = activeProject.id,
                suggestedMinutes = 90,
                urgencyTag = "PORTOFOLIO & MASTERY"
            )
        }

        if (nextMastery != null) {
            return NextActionRecommendation(
                title = nextMastery.title,
                subtitle = nextMastery.description,
                category = nextMastery.pillar,
                linkedId = nextMastery.id,
                suggestedMinutes = 60,
                urgencyTag = "PERCEPTION & AUTONOMY MASTERY"
            )
        }

        return NextActionRecommendation(
            title = "Deep Work: Simulasi Soal & Proyek Lanjutan",
            subtitle = "Fokus pertajam portofolio Perception & Autonomy.",
            category = "PROJECT",
            linkedId = "",
            suggestedMinutes = 60,
            urgencyTag = "EXPERTISE LOCK-IN"
        )
    }

    fun recommendMaterials(
        nodes: List<MasteryNodeEntity>,
        mextEnabled: Boolean,
        adaptivePlan: AdaptiveLearningPlan? = null
    ): List<MasteryNodeEntity> {
        val rankById = adaptivePlan?.skillStates
            ?.sortedWith(
                compareBy<SkillMasteryState> { !it.prerequisitesMet }
                    .thenBy { if (it.needsSpacedReview) 0 else 1 }
                    .thenBy { it.effectiveMasteryPercent }
            )
            ?.mapIndexed { idx, s -> s.nodeId to idx }
            ?.toMap()
            .orEmpty()

        return nodes
            .filter { (mextEnabled || it.pillar != "JAPANESE") && it.stage != "PROVEN" }
            .sortedWith(compareBy<MasteryNodeEntity> {
                rankById[it.id] ?: (100 + it.orderIndex)
            }.thenBy { it.orderIndex })
            .take(4)
    }
}
