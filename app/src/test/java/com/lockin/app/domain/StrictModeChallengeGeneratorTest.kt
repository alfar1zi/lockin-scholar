package com.lockin.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StrictModeChallengeGeneratorTest {

    @Test
    fun verifiesCorrectAndIncorrectAnswers() {
        val challenges = StrictModeChallengeGenerator.generate(seed = 42)
        assertEquals(2, challenges.size)
        val validAnswers = challenges.map { it.expectedAnswer.toString() }
        assertTrue(StrictModeChallengeGenerator.verify(challenges, validAnswers))

        val badAnswers = listOf(validAnswers[0], "999999")
        assertFalse(StrictModeChallengeGenerator.verify(challenges, badAnswers))
        assertFalse(StrictModeChallengeGenerator.verify(challenges, listOf("abc", "def")))
    }
}
