package com.lockin.app.domain

import kotlin.random.Random

data class MathChallenge(
    val prompt: String,
    val expectedAnswer: Int
)

object StrictModeChallengeGenerator {
    fun generate(seed: Int? = null): List<MathChallenge> {
        val rng = if (seed != null) Random(seed) else Random.Default
        // Problem 1: Quadratic discriminant b^2 - 4ac
        val a = rng.nextInt(1, 5)
        val b = rng.nextInt(5, 13)
        val c = rng.nextInt(1, 6)
        val q1 = MathChallenge(
            prompt = "Hitung diskriminan D = b² - 4ac untuk ${a}x² + ${b}x + $c = 0",
            expectedAnswer = b * b - 4 * a * c
        )

        // Problem 2: Derivative evaluation f'(x) = 2ax + k at x = p
        val ca = rng.nextInt(2, 6)
        val ck = rng.nextInt(1, 9)
        val px = rng.nextInt(2, 6)
        val q2 = MathChallenge(
            prompt = "Jika f(x) = ${ca}x² + ${ck}x, tentukan f'($px)",
            expectedAnswer = 2 * ca * px + ck
        )
        return listOf(q1, q2)
    }

    fun verify(challenges: List<MathChallenge>, answers: List<String>): Boolean {
        if (challenges.size != answers.size) return false
        return challenges.indices.all { idx ->
            answers[idx].trim().toIntOrNull() == challenges[idx].expectedAnswer
        }
    }
}
