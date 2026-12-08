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
}
