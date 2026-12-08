package com.lockin.app.domain

import com.lockin.app.data.local.AchievementEntity
import com.lockin.app.data.local.ScholarshipDocumentEntity
import com.lockin.app.data.local.ScholarshipEntity
import com.lockin.app.data.preferences.LockInSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicProfileEvaluatorTest {

    private val asean = ScholarshipEntity(
        id = "asean_sg", name = "ASEAN NUS/NTU", program = "BEng Robotics", country = "Singapura",
        priorityRank = 10, fitRank = 2, status = "LOCKED_CONDITIONAL", openDateEpoch = 0L,
        deadlineEpoch = 1805414400000L, deadlineApprox = "~Mar 2027", portalUrl = "", infoUrl = "",
        guidelinePdfUrl = "", feeText = "Full", minAvgScore = 85.0, minIelts = 6.5, minToeic = 0,
        requiresStandardizedTest = false, maxAge = 99, fitSummary = "Robotics", stagesJson = "[]", notes = ""
    )

    private val kaist = ScholarshipEntity(
        id = "kaist_regular", name = "KAIST", program = "BSc Robotics", country = "Korea",
        priorityRank = 9, fitRank = 1, status = "LOCKED_CONDITIONAL", openDateEpoch = 0L,
        deadlineEpoch = 1799917200000L, deadlineApprox = "14 Jan 2027", portalUrl = "", infoUrl = "",
        guidelinePdfUrl = "", feeText = "Full", minAvgScore = 85.0, minIelts = 6.5, minToeic = 720,
        requiresStandardizedTest = true, maxAge = 99, fitSummary = "Robotics", stagesJson = "[]", notes = ""
    )

    @Test
    fun zeroDocsUploadedMeansZeroReadyAndLockedGatesRemainLocked() {
        val docs = listOf(
            ScholarshipDocumentEntity("d1", null, "Apostille", "LEGAL", "MISSING", null, null, "", null, 0L, ""),
            ScholarshipDocumentEntity("d2", null, "IELTS", "LANGUAGE", "MISSING", null, null, "", null, 0L, "")
        )
        val evaluated = DynamicProfileEvaluator.evaluateAll(
            nowEpoch = 1796428800000L,
            scholarships = listOf(asean, kaist),
            documents = docs,
            achievements = emptyList(),
            masteryNodes = emptyList(),
            settings = LockInSettings()
        )
        assertEquals(0, evaluated[0].docsReadyCount)
        assertEquals(0, evaluated[0].readinessPercent)
        assertFalse(evaluated[0].isEligibleNow)
        assertFalse(evaluated[1].isEligibleNow)
    }

    @Test
    fun uploadingVerifiedIeltsAndSatDynamicallyUnlocksAseanAndKaist() {
        val docs = listOf(
            ScholarshipDocumentEntity("d1", null, "Apostille", "LEGAL", "READY", "/tmp/a.pdf", "h1", "OK", null, 0L, "")
        )
        val achievements = listOf(
            AchievementEntity("a1", "LANGUAGE_IELTS", "IELTS Retake", 6.5, 15, "/tmp/i.pdf", "h2", "IELTS 6.5", 0L),
            AchievementEntity("a2", "STANDARDIZED_TEST", "SAT 1420", 1420.0, 20, "/tmp/s.pdf", "h3", "SAT", 0L)
        )
        val evaluated = DynamicProfileEvaluator.evaluateAll(
            nowEpoch = 1796428800000L,
            scholarships = listOf(asean, kaist),
            documents = docs,
            achievements = achievements,
            masteryNodes = emptyList(),
            settings = LockInSettings(githubTechRepoCount = 2)
        )
        assertTrue(evaluated[0].isEligibleNow)
        assertTrue(evaluated[1].isEligibleNow)
        assertTrue(evaluated[0].readinessPercent > 50)
    }
}
