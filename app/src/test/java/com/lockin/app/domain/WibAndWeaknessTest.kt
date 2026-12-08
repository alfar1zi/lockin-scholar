package com.lockin.app.domain

import com.lockin.app.data.local.AchievementEntity
import com.lockin.app.data.local.BlockedAppRuleEntity
import com.lockin.app.data.local.FocusSessionEntity
import com.lockin.app.data.local.MasteryNodeEntity
import com.lockin.app.data.local.OralDrillRecordingEntity
import com.lockin.app.data.local.PortfolioProjectEntity
import com.lockin.app.data.local.PracticeAttemptEntity
import com.lockin.app.data.local.ScholarshipDocumentEntity
import com.lockin.app.data.local.ScholarshipEntity
import com.lockin.app.data.local.StudyScheduleBlockEntity
import com.lockin.app.data.model.ScholarshipSeed
import com.lockin.app.data.model.ScholarshipStage
import com.lockin.app.data.preferences.LockInSettings
import com.lockin.app.service.PortableBackupBundle
import com.lockin.app.service.ScholarshipFeedUpdater
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WibAndWeaknessTest {

    @Test
    fun foreignDeadlinesConvertToWib() {
        val cetConverted = WibTimeConverter.convertWindowToWib("~15 Jan 2027, 14:00 CET")
        assertTrue("Expected WIB conversion, got: $cetConverted", cetConverted.contains("20:00 WIB"))

        val kstConverted = WibTimeConverter.convertWindowToWib("14 Jan 2027, 18:00 KST")
        assertTrue("Expected KST->WIB 16:00, got: $kstConverted", kstConverted.contains("16:00 WIB"))

        val estConverted = WibTimeConverter.convertWindowToWib("~5 Jan 2027, 23:59 EST")
        assertTrue("Expected EST->WIB 11:59 next day, got: $estConverted", estConverted.contains("WIB"))
    }

    @Test
    fun goalMatchedScholarshipAcceptsReachProgramsForPerceptionAndAutonomy() {
        val updater = ScholarshipFeedUpdater(OkHttpClient(), Json { ignoreUnknownKeys = true })
        val mitReach = ScholarshipSeed(
            id = "mit_test",
            name = "MIT",
            program = "BSc Electrical Engineering & CS (Robotics & Vision)",
            country = "Amerika Serikat",
            level = "S1",
            fieldTags = listOf("Robotics", "Vision", "Autonomy"),
            priorityRank = 11,
            fitRank = 10,
            status = "OPEN",
            openDateEpoch = 0L,
            deadlineEpoch = 0L,
            deadlineApprox = "~5 Jan 2027, 23:59 EST",
            portalUrl = "https://apply.mitadmissions.org/",
            infoUrl = "https://mitadmissions.org/",
            guidelinePdfUrl = "",
            feeText = "Need-blind",
            minIelts = 7.5,
            acceptanceRateText = "~4.5%",
            acceptanceRatePct = 4.5,
            targetTier = "DREAM_REACH",
            fitSummary = "Robotics & Computer Vision",
            stages = listOf(ScholarshipStage(1, "Apply", "~5 Jan 2027, 23:59 EST", emptyList())),
            notes = ""
        )
        assertTrue(updater.isRelevantForTarget(mitReach))
    }

    @Test
    fun weaknessEngineDetectsRecurringPatternsAndAdaptsDifficulty() {
        val nodes = listOf(
            MasteryNodeEntity("math_b1_algebra", "MATH", "SCHOLARSHIP", 1, "Aljabar", "", 20, 2, 120, 15, "LEARNED", "", "[]"),
            MasteryNodeEntity("math_b4_calculus", "MATH", "SCHOLARSHIP", 4, "Kalkulus", "", 20, 0, 120, 0, "UNSTARTED", "", "[]")
        )
        val attempts = listOf(
            PracticeAttemptEntity("1", "math_b4_calculus", "Kalkulus", "STANDARD", false, 110, "LAMBAT", 12, 5, 2, "", "", 1000L),
            PracticeAttemptEntity("2", "math_b4_calculus", "Kalkulus", "STANDARD", false, 105, "LAMBAT", 14, 4, 1, "", "", 2000L)
        )
        val oral = listOf(
            OralDrillRecordingEntity("o1", "Calc", "ORAL_MATH", "/tmp/a.wav", 24, pausesOver5Sec = 2, pitchVarianceHz = 9.0, structureScore = 45, selfRating = "PAUSED_5S", createdAtEpoch = 1000L)
        )

        val report = WeaknessAndAdaptiveEngine.analyze(oral, attempts, nodes)
        assertEquals("FOUNDATION", report.recommendedDifficulty)
        assertEquals("math_b4_calculus", report.weakestNodeId)
        assertTrue(report.recurringPatterns.isNotEmpty())
        assertTrue(report.coachingRules.isNotEmpty())

        val adapted = PracticeAndPromptGenerator.generateAdaptiveProblem(report, null, seed = 42L)
        assertEquals("math_b4_calculus", adapted.nodeId)
        assertEquals("FOUNDATION", adapted.difficulty)

        val daySchedule = DailySchedulePlanner.buildRecommendedDailyScheduleForDay(1, emptyList(), report)
        assertTrue(daySchedule.size >= 3)
    }

    @Test
    fun portableBackupBundleRoundTripsAcrossDevices() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val original = PortableBackupBundle(
            schemaVersion = 6,
            exportedAtEpoch = 1767225600000L,
            accountEmail = "applicant.perception@gmail.com",
            settings = LockInSettings(
                strictModeEnabled = true,
                mextTrackEnabled = false,
                weeklyGoalHours = 22,
                googleEmail = "applicant.perception@gmail.com",
                googleDisplayName = "applicant.perception",
                googleAuthProvider = "Google Account"
            ),
            scholarships = listOf(
                ScholarshipEntity(
                    id = "sh_debrecen",
                    name = "Debrecen",
                    program = "BSc CS",
                    country = "Hungaria",
                    priorityRank = 1,
                    fitRank = 1,
                    status = "OPEN",
                    openDateEpoch = 1L,
                    deadlineEpoch = 2L,
                    deadlineApprox = "15 Jan 2027, 20:00 WIB",
                    portalUrl = "https://apply.stipendiumhungaricum.hu/",
                    infoUrl = "https://stipendiumhungaricum.hu/",
                    guidelinePdfUrl = "",
                    feeText = "Full Funded",
                    fitSummary = "CS + Robotics",
                    stagesJson = "[]",
                    notes = ""
                )
            ),
            documents = listOf(
                ScholarshipDocumentEntity("doc_ielts", null, "IELTS 5.5", "LANGUAGE", "READY", null, null, "", 5.5, 0L, "")
            ),
            achievements = listOf(
                AchievementEntity("ach_1", "COMPETITION", "Robotics Finalist", 92.0, 15, "/docs/a.pdf", "abc123", "Verified", 100L)
            ),
            masteryNodes = listOf(
                MasteryNodeEntity("math_b1_algebra", "MATH", "SCHOLARSHIP", 1, "Aljabar", "", 20, 10, 120, 45, "PRACTICED", "", "[]")
            ),
            portfolioProjects = listOf(
                PortfolioProjectEntity("proj_1", "Vision Rover", "PERCEPTION", "IN_PROGRESS", "", "[]", 60, "")
            ),
            schedules = listOf(
                StudyScheduleBlockEntity("mon_01", 1, 360, 60, "MATH", "math_b1_algebra", "Aljabar")
            ),
            focusSessions = listOf(
                FocusSessionEntity("fs_1", 100L, 3100L, 3000, "MATH", "math_b1_algebra", "Aljabar", "DEEP_WORK", true)
            ),
            oralRecordings = listOf(
                OralDrillRecordingEntity("or_1", "Linear Independence", "ORAL_MATH", "/tmp/1.wav", 30, selfRating = "SMOOTH", createdAtEpoch = 500L)
            ),
            practiceAttempts = listOf(
                PracticeAttemptEntity("pa_1", "math_b1_algebra", "Aljabar", "STANDARD", true, 40, "", 6, 0, 2, "", "", 600L)
            ),
            blockerRules = listOf(
                BlockedAppRuleEntity("com.instagram.android", "Instagram", "SOCIAL", true, 15, false)
            )
        )

        val encoded = json.encodeToString(original)
        val decoded = json.decodeFromString<PortableBackupBundle>(encoded)
        assertEquals(6, decoded.schemaVersion)
        assertEquals("applicant.perception@gmail.com", decoded.accountEmail)
        assertEquals("applicant.perception@gmail.com", decoded.settings.googleEmail)
        assertEquals(1, decoded.scholarships.size)
        assertEquals(1, decoded.documents.size)
        assertEquals(1, decoded.achievements.size)
        assertEquals(1, decoded.masteryNodes.size)
        assertEquals(1, decoded.portfolioProjects.size)
        assertEquals(1, decoded.schedules.size)
        assertEquals(1, decoded.focusSessions.size)
        assertEquals(1, decoded.oralRecordings.size)
        assertEquals(1, decoded.practiceAttempts.size)
        assertEquals(1, decoded.blockerRules.size)
    }
}
