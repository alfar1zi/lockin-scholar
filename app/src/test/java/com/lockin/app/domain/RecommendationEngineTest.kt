package com.lockin.app.domain

import com.lockin.app.data.local.MasteryNodeEntity
import com.lockin.app.data.local.PortfolioProjectEntity
import com.lockin.app.data.local.ScholarshipDocumentEntity
import com.lockin.app.data.local.ScholarshipEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationEngineTest {

    private val dec5Epoch = 1796428800000L // ~2026-12-05
    private val shJan15Epoch = 1800018000000L

    private val sampleScholarship = ScholarshipEntity(
        id = "sh_debrecen",
        name = "SH Debrecen",
        program = "BSc CS",
        country = "Hungaria",
        priorityRank = 1,
        fitRank = 1,
        status = "OPEN",
        openDateEpoch = 0L,
        deadlineEpoch = shJan15Epoch,
        deadlineApprox = "~15 Jan 2027",
        portalUrl = "",
        infoUrl = "",
        guidelinePdfUrl = "",
        feeText = "Rp0",
        gateStatus = "OK",
        fitSummary = "",
        stagesJson = "[]",
        notes = ""
    )

    @Test
    fun prioritizesUrgentLegalDocWhenDeadlineClose() {
        val docs = listOf(
            ScholarshipDocumentEntity(
                id = "doc_apostille", scholarshipId = null, title = "Apostille", category = "LEGAL",
                status = "MISSING", localFileUri = null, dueDateEpoch = dec5Epoch + 5 * 86_400_000L, notes = "Urus sekarang"
            )
        )
        val rec = RecommendationEngine.recommendNextAction(
            nowEpoch = dec5Epoch,
            scholarships = listOf(sampleScholarship),
            documents = docs,
            masteryNodes = emptyList(),
            projects = emptyList(),
            mextEnabled = false
        )
        assertEquals("ADMIN", rec.category)
        assertTrue(rec.title.contains("Apostille"))
    }

    @Test
    fun fallsBackToPortfolioAndEvergreenMasteryWhenDocsReady() {
        val docs = listOf(
            ScholarshipDocumentEntity(
                id = "doc_apostille", scholarshipId = null, title = "Apostille", category = "LEGAL",
                status = "READY", localFileUri = "/tmp/a.pdf", dueDateEpoch = dec5Epoch, notes = ""
            )
        )
        val nodes = listOf(
            MasteryNodeEntity("math_b1", "MATH", "SCHOLARSHIP", 1, "Aljabar", "desc", 60, 60, 480, 480, "PROVEN", "", "[]"),
            MasteryNodeEntity("mastery_1", "CONTROL_ROBOTICS", "EVERGREEN_MASTERY", 2, "Kalman Filter", "desc", 15, 0, 1200, 0, "UNSTARTED", "", "[]")
        )
        val projects = listOf(
            PortfolioProjectEntity("proj_1", "IMU State Estimator", "CONTROL", "ACTIVE", "", "[]", 0, "Sensor fusion")
        )
        val rec = RecommendationEngine.recommendNextAction(
            nowEpoch = dec5Epoch,
            scholarships = listOf(sampleScholarship),
            documents = docs,
            masteryNodes = nodes,
            projects = projects,
            mextEnabled = false
        )
        assertEquals("PROJECT", rec.category)
        assertTrue(rec.title.contains("IMU State Estimator"))
    }

    @Test
    fun dayOnePrioritizesDiagnosticAndGatesWednesdayBlok4Calculus() {
        val rec = RecommendationEngine.recommendNextAction(
            nowEpoch = dec5Epoch,
            scholarships = listOf(sampleScholarship),
            documents = emptyList(),
            masteryNodes = emptyList(),
            projects = emptyList(),
            mextEnabled = false,
            diagnosticCompleted = false
        )
        assertEquals("DIAGNOSTIC", rec.category)
        assertEquals(6, rec.suggestedMinutes)

        val nodes = listOf(
            MasteryNodeEntity("math_b1_algebra", "MATH", "SCHOLARSHIP", 1, "Blok 1: Aljabar & Persamaan", "", 20, 0, 120, 0, "UNSTARTED", "", "[]"),
            MasteryNodeEntity("math_b4_calculus", "MATH", "SCHOLARSHIP", 4, "Blok 4: Limit, Turunan & Integral", "", 20, 0, 120, 0, "UNSTARTED", "", "[]")
        )
        val plan = AdaptiveLearningEngine.computePlan(dec5Epoch, nodes, emptyList(), emptyList())
        val wedSeed = listOf(
            com.lockin.app.data.local.StudyScheduleBlockEntity("w1", 3, 360, 60, "MATH", "math_b4_calculus", "Belajar Limit, Turunan & Integral", true, 10, true),
            com.lockin.app.data.local.StudyScheduleBlockEntity("w2", 3, 930, 90, "PROJECT", "proj_imu_kalman", "Proyek", true, 10, true),
            com.lockin.app.data.local.StudyScheduleBlockEntity("w3", 3, 1140, 45, "ENGLISH", "eng_oral_math", "Oral Math", true, 10, true)
        )
        val weakness = WeaknessAndAdaptiveEngine.analyze(emptyList(), emptyList(), nodes)
        val today = DailySchedulePlanner.buildRecommendedDailyScheduleForDay(
            dayOfWeek = 3,
            existingForDay = wedSeed,
            weaknessReport = weakness,
            adaptivePlan = plan,
            diagnosticCompleted = false
        )
        assertEquals("First schedule block on Day 1 must be DIAGNOSTIC", "DIAGNOSTIC", today.first().category)
        val firstMath = today.first { it.category == "MATH" }
        assertEquals("Wednesday Blok 4 must be gated down to Blok 1 before Algebra is mastered", "math_b1_algebra", firstMath.linkedId)
        assertEquals("User chosen start time must be preserved", 360, firstMath.startMinuteOfDay)
        assertEquals("System duration must be preserved", 60, firstMath.durationMinutes)
    }
}
