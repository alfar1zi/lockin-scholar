package com.lockin.app.data.model

import kotlinx.serialization.Serializable

@Serializable
data class SeedBundle(
    val profile: ApplicantProfileSeed,
    val scholarships: List<ScholarshipSeed>,
    val documents: List<DocumentSeed>,
    val masteryNodes: List<MasteryNodeSeed>,
    val portfolioProjects: List<PortfolioProjectSeed>,
    val schedules: List<ScheduleSeed>
)

@Serializable
data class ApplicantProfileSeed(
    val birthDate: String,
    val schoolTrack: String,
    val transcriptAvg: Double,
    val fiveSemAvg: Double,
    val physicsSem3: Double,
    val baselineIelts: Double,
    val ieltsIssuedDate: String,
    val ieltsExpiryEpoch: Long,
    val targetLevel: String,
    val targetField: String
)

@Serializable
data class ScholarshipStage(
    val order: Int,
    val title: String,
    val date: String,
    val steps: List<String>,
    val completed: Boolean = false
)

@Serializable
data class ScholarshipSeed(
    val id: String,
    val name: String,
    val program: String,
    val country: String,
    val level: String = "S1",
    val fieldTags: List<String> = emptyList(),
    val priorityRank: Int,
    val fitRank: Int,
    val status: String,
    val openDateEpoch: Long,
    val deadlineEpoch: Long,
    val deadlineApprox: String,
    val portalUrl: String,
    val infoUrl: String,
    val guidelinePdfUrl: String,
    val feeText: String,
    val minAvgScore: Double = 70.0,
    val minIelts: Double = 0.0,
    val minToeic: Int = 0,
    val requiresStandardizedTest: Boolean = false,
    val maxAge: Int = 99,
    val fitSummary: String,
    val acceptanceRateText: String = "",
    val acceptanceRatePct: Double = 0.0,
    val targetTier: String = "REALISTIC", // "REALISTIC" or "DREAM_REACH"
    val interviewWindowWib: String = "",
    val stages: List<ScholarshipStage>,
    val notes: String
)

@Serializable
data class DocumentSeed(
    val id: String,
    val scholarshipId: String? = null,
    val title: String,
    val category: String,
    val status: String,
    val dueDateEpoch: Long,
    val notes: String
)

@Serializable
data class LearningResource(
    val title: String,
    val url: String
)

@Serializable
data class MasteryNodeSeed(
    val id: String,
    val pillar: String,
    val trackType: String,
    val orderIndex: Int,
    val title: String,
    val description: String,
    val targetProblems: Int,
    val targetMinutes: Int,
    val resources: List<LearningResource>
)

@Serializable
data class ProjectMilestone(
    val title: String,
    val done: Boolean = false
)

@Serializable
data class PortfolioProjectSeed(
    val id: String,
    val title: String,
    val domain: String,
    val status: String,
    val repoUrl: String,
    val essayHookNote: String,
    val milestones: List<ProjectMilestone>
)

@Serializable
data class ScheduleSeed(
    val id: String,
    val dayOfWeek: Int,
    val startMinuteOfDay: Int,
    val durationMinutes: Int,
    val category: String,
    val linkedId: String,
    val title: String,
    val autoBlockApps: Boolean,
    val reminderMinutesBefore: Int
)

@Serializable
data class RemoteFeedResponse(
    val updatedAt: String = "",
    val scholarships: List<ScholarshipSeed> = emptyList()
)
