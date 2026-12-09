package com.lockin.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "scholarships")
data class ScholarshipEntity(
    @PrimaryKey val id: String,
    val name: String,
    val program: String,
    val country: String,
    val level: String = "S1",
    val fieldTagsJson: String = "[]",
    val priorityRank: Int,
    val fitRank: Int,
    val status: String,
    val openDateEpoch: Long,
    val deadlineEpoch: Long,
    val deadlineApprox: String,
    val portalUrl: String,
    val infoUrl: String,
    val guidelinePdfUrl: String,
    val localGuidelinePath: String? = null,
    val feeText: String,
    val minAvgScore: Double = 70.0,
    val minIelts: Double = 0.0,
    val minToeic: Int = 0,
    val requiresStandardizedTest: Boolean = false,
    val maxAge: Int = 99,
    val gateStatus: String = "",
    val fitSummary: String,
    val acceptanceRateText: String = "",
    val acceptanceRatePct: Double = 0.0,
    val targetTier: String = "REALISTIC",
    val interviewWindowWib: String = "",
    val stagesJson: String,
    val notes: String
)

@Serializable
@Entity(tableName = "scholarship_documents")
data class ScholarshipDocumentEntity(
    @PrimaryKey val id: String,
    val scholarshipId: String?,
    val title: String,
    val category: String,
    val status: String,
    val localFileUri: String? = null,
    val fileHashSha256: String? = null,
    val verificationNote: String = "",
    val extractedScore: Double? = null,
    val dueDateEpoch: Long,
    val notes: String
)

@Serializable
@Entity(tableName = "achievements")
data class AchievementEntity(
    @PrimaryKey val id: String,
    val category: String, // LANGUAGE_IELTS, LANGUAGE_TOEIC, LANGUAGE_TOPIK, LANGUAGE_JLPT, COMPETITION, VOLUNTEERING, COURSE, STANDARDIZED_TEST
    val title: String,
    val extractedScore: Double = 0.0,
    val verifiedPoints: Int = 0,
    val fileUri: String,
    val fileHashSha256: String,
    val verificationSummary: String,
    val createdAtEpoch: Long
)

@Serializable
@Entity(tableName = "mastery_nodes")
data class MasteryNodeEntity(
    @PrimaryKey val id: String,
    val pillar: String,
    val trackType: String,
    val orderIndex: Int,
    val title: String,
    val description: String,
    val targetProblems: Int,
    val completedProblems: Int = 0,
    val targetMinutes: Int,
    val loggedMinutes: Int = 0,
    val stage: String = "UNSTARTED",
    val proofNote: String = "",
    val resourcesJson: String
)

@Serializable
@Entity(tableName = "portfolio_projects")
data class PortfolioProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val domain: String,
    val status: String,
    val repoUrl: String = "",
    val milestonesJson: String,
    val loggedMinutes: Int = 0,
    val essayHookNote: String = ""
)

@Serializable
@Entity(tableName = "study_schedules")
data class StudyScheduleBlockEntity(
    @PrimaryKey val id: String,
    val dayOfWeek: Int,
    val startMinuteOfDay: Int,
    val durationMinutes: Int,
    val category: String,
    val linkedId: String,
    val title: String,
    val autoBlockApps: Boolean = true,
    val reminderMinutesBefore: Int = 10,
    val isEnabled: Boolean = true
)

@Serializable
@Entity(tableName = "focus_sessions")
data class FocusSessionEntity(
    @PrimaryKey val id: String,
    val startedAtEpoch: Long,
    val endedAtEpoch: Long,
    val durationSeconds: Int,
    val category: String,
    val linkedId: String,
    val linkedTitle: String,
    val mode: String,
    val completed: Boolean,
    val notes: String = ""
)

@Serializable
@Entity(tableName = "oral_recordings")
data class OralDrillRecordingEntity(
    @PrimaryKey val id: String,
    val promptTitle: String,
    val promptType: String,
    val filePath: String,
    val durationSeconds: Int,
    val pausesOver5Sec: Int = 0,
    val longestPauseSec: Double = 0.0,
    val avgRmsDb: Double = -60.0,
    val voicedRatio: Float = 0f,
    val speechRateSps: Float = 0f,
    val pitchVarianceHz: Double = 0.0,
    val structureScore: Int = 0,
    val weaknessTags: String = "",
    val coachingAdvice: String = "",
    val selfRating: String,
    val createdAtEpoch: Long,
    val notes: String = "",
    val overallScore: Int = 0,
    val estimatedBand: String = "",
    val fillerStretchCount: Int = 0,
    val stumbleCount: Int = 0,
    val transcript: String = "",
    val primaryWeaknessTag: String = ""
)

@Serializable
@Entity(tableName = "practice_attempts")
data class PracticeAttemptEntity(
    @PrimaryKey val id: String,
    val nodeId: String,
    val topicLabel: String,
    val difficulty: String = "STANDARD",
    val isCorrect: Boolean,
    val durationSeconds: Int,
    val errorTag: String = "",
    val scratchpadStrokes: Int = 0,
    val scratchpadErases: Int = 0,
    val detectedStepsCount: Int = 0,
    val recognizedWorkflowNote: String = "",
    val coachingTip: String = "",
    val createdAtEpoch: Long
)

@Serializable
@Entity(tableName = "blocked_app_rules")
data class BlockedAppRuleEntity(
    @PrimaryKey val packageName: String,
    val appLabel: String,
    val category: String,
    val isBlocked: Boolean,
    val dailyLimitMinutes: Int = 15,
    val isWhitelistedLocked: Boolean = false
)

@Entity(tableName = "blocked_attempts")
data class BlockedAttemptLogEntity(
    @PrimaryKey val id: String,
    val packageName: String,
    val appLabel: String,
    val timestampEpoch: Long,
    val reason: String,
    val bypassed: Boolean = false
)
