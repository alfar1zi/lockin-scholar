package com.lockin.app.domain

import com.lockin.app.data.model.ScholarshipSeed
import com.lockin.app.service.GitHubSyncManager
import com.lockin.app.service.OralAudioRecorder
import com.lockin.app.service.ScholarshipFeedUpdater
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeAndSyncTest {

    @Test
    fun proceduralGeneratorCoversAllBlocksAndVariesWithSeed() {
        val blocks = listOf(
            "math_b1_algebra", "math_b2_functions", "math_b3_trig", "math_b4_calculus",
            "math_b5_sequences", "math_b6_combinatorics", "math_b7_matrices_vectors",
            "math_b8_logic", "phys_mext_core"
        )
        for (b in blocks) {
            val p1 = PracticeAndPromptGenerator.generateMathOrPhysicsProblem(b, seed = 101L)
            val p2 = PracticeAndPromptGenerator.generateMathOrPhysicsProblem(b, seed = 999L)
            assertTrue(p1.question.isNotBlank())
            assertTrue(p1.solutionSteps.isNotEmpty())
            assertTrue(p1.expectedNumericAnswer != null || p1.acceptedTextAnswers.isNotEmpty())
            if (b != "math_b8_logic") {
                assertNotEquals(p1.question, p2.question)
            }
        }
    }

    @Test
    fun interviewPromptRotatesWithoutRepeatingSeenIds() {
        val seen = mutableSetOf<String>()
        repeat(10) {
            val next = PracticeAndPromptGenerator.nextVariedInterviewPrompt(seen, seed = it.toLong() + 1)
            assertFalse(next.id in seen)
            seen.add(next.id)
        }
        assertEquals(10, seen.size)
    }

    @Test
    fun githubSyncFiltersForksAndCountsPerceptionAutonomyRepos() {
        val json = Json { ignoreUnknownKeys = true }
        val mgr = GitHubSyncManager(OkHttpClient(), json)
        val payload = """
            [
              {"name":"kalman-imu-fusion","description":"Extended Kalman filter for drone IMU","language":"C++","stargazers_count":4,"size":240,"fork":false},
              {"name":"opencv-tracker","description":"Real-time visual tracking","language":"Python","stargazers_count":2,"size":150,"fork":false},
              {"name":"some-forked-repo","description":"robotics","language":"C++","stargazers_count":99,"size":500,"fork":true},
              {"name":"empty-test","description":"kalman","language":"Python","stargazers_count":0,"size":1,"fork":false}
            ]
        """.trimIndent()
        val res = mgr.evaluateReposJson("dev", payload)
        assertEquals(2, res.publicRepoCount)
        assertEquals(2, res.verifiedTechRepoCount)
        assertEquals(6, res.totalStars)
    }

    @Test
    fun scholarshipFeedRejectsIrrelevantLevelsAndFields() {
        val json = Json { ignoreUnknownKeys = true }
        val updater = ScholarshipFeedUpdater(OkHttpClient(), json)

        val validS1Robotics = ScholarshipSeed(
            id = "s1_rob", name = "Test", program = "BSc Robotics and Autonomous Systems",
            country = "DE", level = "S1", fieldTags = listOf("Robotics", "Control"),
            priorityRank = 1, fitRank = 1, status = "OPEN", openDateEpoch = 0L, deadlineEpoch = 0L,
            deadlineApprox = "", portalUrl = "", infoUrl = "", guidelinePdfUrl = "", feeText = "",
            fitSummary = "Control & Vision", stages = emptyList(), notes = ""
        )
        val invalidS2 = validS1Robotics.copy(id = "s2_rob", level = "S2")
        val invalidMed = validS1Robotics.copy(id = "s1_med", program = "Bachelor of Medicine", fieldTags = listOf("Medicine"), fitSummary = "Clinical surgery")

        assertTrue(updater.isRelevantForTarget(validS1Robotics))
        assertFalse(updater.isRelevantForTarget(invalidS2))
        assertFalse(updater.isRelevantForTarget(invalidMed))
    }

    @Test
    fun wavHeaderIsValid44ByteRiff() {
        val hdr = OralAudioRecorder.buildWavHeaderBytes(1000L, 22050, 1, 16)
        assertEquals(44, hdr.size)
        assertEquals("RIFF", String(hdr.copyOfRange(0, 4)))
        assertEquals("WAVE", String(hdr.copyOfRange(8, 12)))
    }
}
