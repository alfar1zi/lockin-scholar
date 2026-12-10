package com.lockin.app.domain

import com.lockin.app.data.local.AchievementEntity
import com.lockin.app.data.local.MasteryNodeEntity
import com.lockin.app.data.local.OralDrillRecordingEntity
import com.lockin.app.data.local.PracticeAttemptEntity
import com.lockin.app.data.local.ScholarshipDocumentEntity
import com.lockin.app.data.preferences.LockInSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class DetectionAccuracyTest {

    private fun synthTone(
        sampleRate: Int,
        seconds: Double,
        freqFn: (Double) -> Double,
        amplitude: Double
    ): ShortArray {
        val total = (sampleRate * seconds).toInt()
        var phase = 0.0
        return ShortArray(total) { i ->
            val t = i.toDouble() / sampleRate
            val f = freqFn(t)
            phase += 2.0 * PI * f / sampleRate
            // Fundamental + 2nd harmonic resembles vocal fold glottal pulse
            val raw = (0.78 * sin(phase) + 0.22 * sin(2.0 * phase)) * amplitude
            raw.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    @Test
    fun dspDetectsQuietSpeechAndSeparatesFromSilence() {
        val sr = 22050
        // Quiet mic voice (-40 dBFS ~ amplitude 320) over silent background should STILL be detected
        val quietSpeech = synthTone(sr, 2.0, { t -> 140.0 + 35.0 * sin(2.0 * PI * 1.2 * t) }, amplitude = 360.0)
        // Prepend 0.5s room floor (-58 dB)
        val quietFull = ShortArray(sr / 2) { ((it % 7) - 3).toShort() } + quietSpeech
        val res = OralDspAnalyzer.analyzePcmSamples(quietFull, sr)
        assertTrue("Quiet speech should be detected, got: ${res.weaknessTags}", res.speechDetected)

        // Flat ultra-low floor should be rejected cleanly as NO_SPEECH
        val flatSilent = ShortArray(sr * 2) { ((it % 5) - 2).toShort() }
        val silentRes = OralDspAnalyzer.analyzePcmSamples(flatSilent, sr)
        assertFalse(silentRes.speechDetected)
        assertEquals("NO_SPEECH", silentRes.suggestedRating)
    }

    @Test
    fun dspDistinguishesExpressiveIntonationFromMonotoneAndCatchesPause() {
        val sr = 22050
        val modulated = synthTone(sr, 4.0, { t -> 135.0 + 45.0 * sin(2.0 * PI * 0.9 * t) }, amplitude = 3600.0)
        val monotone = synthTone(sr, 4.0, { 145.0 }, amplitude = 3600.0)

        val modRes = OralDspAnalyzer.analyzePcmSamples(modulated, sr)
        val monoRes = OralDspAnalyzer.analyzePcmSamples(monotone, sr)

        assertTrue("Expressive F0 var (${modRes.pitchVarianceHz}) should exceed monotone (${monoRes.pitchVarianceHz})", modRes.pitchVarianceHz > monoRes.pitchVarianceHz + 10.0)
        assertTrue("Monotone pitch variance should be very small", monoRes.pitchVarianceHz < 8.0)

        // Insert 5.4s pause inside speech
        val head = synthTone(sr, 2.0, { 150.0 }, amplitude = 3500.0)
        val silence = ShortArray((sr * 5.4).toInt()) { 0 }
        val tail = synthTone(sr, 2.0, { 170.0 }, amplitude = 3500.0)
        val pausedRes = OralDspAnalyzer.analyzePcmSamples(head + silence + tail, sr)
        assertTrue("Pause >5s should be detected", pausedRes.pausesOver5Sec >= 1)
        assertEquals("PAUSED_5S", pausedRes.suggestedRating)
    }

    @Test
    fun answerEvaluatorParsesNotationAndClassifiesMistakes() {
        val prob = PracticeProblem(
            id = "p1",
            nodeId = "math_b1_algebra",
            topicLabel = "Aljabar",
            question = "Solve",
            expectedNumericAnswer = -4.5,
            solutionSteps = listOf("x = -9/2"),
            oralEnglishHint = ""
        )

        assertTrue(AnswerEvaluator.evaluate(prob, "x = -4.5", 20).isCorrect)
        assertTrue(AnswerEvaluator.evaluate(prob, "-9/2", 20).isCorrect)
        assertTrue(AnswerEvaluator.evaluate(prob, "-4,5 J", 20).isCorrect)

        val signErr = AnswerEvaluator.evaluate(prob, "4.5", 20)
        assertFalse(signErr.isCorrect)
        assertEquals("SALAH_TANDA", signErr.errorTag)

        val factorErr = AnswerEvaluator.evaluate(prob, "-9", 20)
        assertFalse(factorErr.isCorrect)
        assertEquals("FAKTOR_DUA", factorErr.errorTag)

        val nearMiss = AnswerEvaluator.evaluate(prob, "-5", 20)
        assertFalse(nearMiss.isCorrect)
        assertEquals("SELISIH_HITUNG", nearMiss.errorTag)
    }

    @Test
    fun scratchpadAnalyzerHandlesZoomedScaleAndOverwriting() {
        // Simulate 3 zoomed-in equation rows spaced only 24 units apart (stroke height ~10)
        val line1 = listOf(ScratchpadPoint(10f, 10f), ScratchpadPoint(60f, 18f))
        val line2 = listOf(ScratchpadPoint(10f, 34f), ScratchpadPoint(60f, 42f))
        val line3 = listOf(ScratchpadPoint(10f, 58f), ScratchpadPoint(60f, 66f))
        val cleanRes = ScratchpadAnalyzer.analyzeGeometry(listOf(line1, line2, line3), erasesCount = 0)
        assertTrue("Zoomed 3 rows should stay >=3 steps, got ${cleanRes.detectedStepsCount}", cleanRes.detectedStepsCount >= 3)

        // Single dot tap should not falsely pass
        val tinyDot = listOf(listOf(ScratchpadPoint(10f, 10f), ScratchpadPoint(12f, 11f)))
        assertEquals("TERLALU SINGKAT", ScratchpadAnalyzer.analyzeGeometry(tinyDot, 0).efficiencyRating)
    }

    @Test
    fun ieltsAndToeicExtractorsIgnoreCertificateDates() {
        val ieltsText = "IELTS Test Report Form Academic Test Date: 29 March 2025 Page 1 Overall Band Score 5.5 CEFR Level B2"
        val resIelts = UploadVerificationEngine.verifyExtractedText("LANGUAGE_IELTS", ieltsText, 4096L)
        assertTrue(resIelts.accepted)
        assertEquals(5.5, resIelts.extractedScore!!, 0.01)

        val toeicText = "TOEIC Listening and Reading Official Score Certificate Date 2026 Total Score 850"
        val resToeic = UploadVerificationEngine.verifyExtractedText("LANGUAGE_TOEIC", toeicText, 4096L)
        assertTrue(resToeic.accepted)
        assertEquals(850.0, resToeic.extractedScore!!, 0.1)
    }

    @Test
    fun weaknessEnginePreservesSignErrorPatternAcrossHistory() {
        val nodes = listOf(
            MasteryNodeEntity("math_b1_algebra", "MATH", "SCHOLARSHIP", 1, "Aljabar", "", 20, 4, 120, 30, "LEARNED", "", "[]"),
            MasteryNodeEntity("math_b2_functions", "MATH", "SCHOLARSHIP", 2, "Fungsi", "", 20, 0, 120, 0, "UNSTARTED", "", "[]")
        )
        val attempts = listOf(
            PracticeAttemptEntity("1", "math_b1_algebra", "Aljabar", "STANDARD", false, 35, "SALAH_TANDA", 6, 0, 2, "", "", 3000L),
            PracticeAttemptEntity("2", "math_b1_algebra", "Aljabar", "STANDARD", true, 30, "LANCAR", 5, 0, 2, "", "", 2000L),
            PracticeAttemptEntity("3", "math_b1_algebra", "Aljabar", "STANDARD", false, 32, "SALAH_TANDA", 6, 0, 2, "", "", 1000L)
        )
        val oral = listOf(
            OralDrillRecordingEntity("o1", "Aljabar", "ORAL_MATH", "/tmp/x.wav", 20, pausesOver5Sec = 0, pitchVarianceHz = 10.0, structureScore = 70, selfRating = "NEEDS_POLISH", createdAtEpoch = 3000L)
        )
        val report = WeaknessAndAdaptiveEngine.analyze(oral, attempts, nodes)
        assertEquals("math_b1_algebra", report.weakestNodeId)
        assertTrue(report.recurringPatterns.any { it.contains("salah tanda", ignoreCase = true) })
    }

    @Test
    fun wibConverterPreservesMonthEndDaysAndAmPm() {
        val jan31 = WibTimeConverter.convertWindowToWib("31 Jan 2027, 18:00 CET")
        assertTrue("Expected 01 Feb 2027 00:00 WIB, got: $jan31", jan31.contains("01 Feb 2027") && jan31.contains("00:00 WIB"))

        val pmTime = WibTimeConverter.convertWindowToWib("15 Jan 2027, 11:00 PM EST")
        assertTrue("Expected 16 Jan 2027 11:00 WIB, got: $pmTime", pmTime.contains("16 Jan 2027") && pmTime.contains("11:00 WIB"))
    }

    @Test
    fun dspPreSpeechDelayDoesNotTriggerPauseAndDetectsClipping() {
        val sr = 16000
        // 5.5s pre-speech reading delay + 3.0s continuous clean voice should NOT trigger PAUSED_5S
        val preDelay = ShortArray((sr * 5.5).toInt()) { 0 }
        val speech = synthTone(sr, 3.0, { t -> 145.0 + 30.0 * sin(2.0 * PI * 1.1 * t) }, amplitude = 4200.0)
        val res = OralDspAnalyzer.analyzePcmSamples(preDelay + speech, sr)
        assertTrue("Speech after reading prompt must be detected", res.speechDetected)
        assertEquals("Pre-speech silence must NOT count as mid-speech >5s pause", 0, res.pausesOver5Sec)
        assertTrue("Pre-speech startDelaySec should reflect ~5.5s, got ${res.startDelaySec}", res.startDelaySec >= 4.8f)
        assertFalse("Should not be flagged PAUSED_5S", res.suggestedRating == "PAUSED_5S")

        // Heavily clipped signal must be flagged CLIPPING
        val clipped = ShortArray(sr * 2) { i ->
            val v = sin(2.0 * PI * 160.0 * i / sr) * 45000.0
            v.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        val clipRes = OralDspAnalyzer.analyzePcmSamples(clipped, sr)
        assertEquals("CLIPPING", clipRes.signalQuality)
    }

    @Test
    fun answerEvaluatorHandlesArithmeticExpressionsAndSemanticLogic() {
        assertEquals(3.0, AnswerEvaluator.parseMathNumber("1 + 2")!!, 1e-6)
        assertEquals(8.0, AnswerEvaluator.parseMathNumber("2^3")!!, 1e-6)
        assertEquals(3.0, AnswerEvaluator.parseMathNumber("sqrt(9)")!!, 1e-6)
        assertEquals(5.0, AnswerEvaluator.parseMathNumber("(4 + 6) / 2")!!, 1e-6)
        assertEquals(8.0, AnswerEvaluator.parseMathNumber("2(3 + 1)")!!, 1e-6)
        assertEquals(-4.5, AnswerEvaluator.parseMathNumber("x = -9/2")!!, 1e-6)

        val quantProb = PracticeProblem(
            id = "log_q",
            nodeId = "math_b8_logic",
            topicLabel = "Logika",
            question = "Negasi untuk semua x, f(x) > 0",
            expectedNumericAnswer = null,
            acceptedTextAnswers = listOf("ada x sehingga f(x) <= 0", "terdapat x sehingga f(x) <= 0"),
            solutionSteps = emptyList(),
            oralEnglishHint = ""
        )
        assertFalse("Wrong predicate f(x) > 0 must be rejected", AnswerEvaluator.evaluate(quantProb, "terdapat x sehingga f(x) > 0", 20).isCorrect)
        assertTrue("Correct negation must pass", AnswerEvaluator.evaluate(quantProb, "terdapat x sehingga f(x) <= 0", 20).isCorrect)
        assertTrue("Unicode <= must pass", AnswerEvaluator.evaluate(quantProb, "ada x sehingga f(x) \u2264 0", 20).isCorrect)

        val contraProb = PracticeProblem(
            id = "log_c",
            nodeId = "math_b8_logic",
            topicLabel = "Logika",
            question = "Kontraposisi P -> Q",
            expectedNumericAnswer = null,
            acceptedTextAnswers = listOf("jika error tidak menuju nol maka sistem tidak stabil", "~q -> ~p"),
            solutionSteps = emptyList(),
            oralEnglishHint = ""
        )
        assertTrue("Bang negation !Q -> !P must pass", AnswerEvaluator.evaluate(contraProb, "!Q -> !P", 20).isCorrect)
        assertTrue("Unicode ¬Q → ¬P must pass", AnswerEvaluator.evaluate(contraProb, "\u00ACQ \u2192 \u00ACP", 20).isCorrect)
        assertFalse("Converse Q -> P must be rejected", AnswerEvaluator.evaluate(contraProb, "Q -> P", 20).isCorrect)
        assertFalse("Inverse clause order must be rejected", AnswerEvaluator.evaluate(contraProb, "jika sistem tidak stabil maka error tidak menuju nol", 20).isCorrect)
    }

    @Test
    fun scratchpadNormalizesMathOcrAndExtractsCandidateAnswer() {
        val cleaned = ScratchpadAnalyzer.normalizeMathOcr(listOf("2x + l0 = 2O", "x = 5.O"))
        assertEquals(listOf("2x + 10 = 20", "x = 5.0"), cleaned)
        assertEquals("5.0", ScratchpadAnalyzer.extractCandidateAnswer(listOf("2x + l0 = 2O", "x = 5.O")))
        assertEquals("18", ScratchpadAnalyzer.extractCandidateAnswer(listOf("Ek = 1/2 * 4 * 9", "= 18")))
    }

    @Test
    fun uploadVerificationEnforcesPriorityTiersCategoryMismatchAndWordBoundaries() {
        // Must pick Overall Band Score 5.5, NOT "9-band" (9.0) or Listening 6.0
        val trickyIelts = "IELTS 9-band scale Academic Test Report Form Listening 6.0 Reading 5.5 Writing 5.5 Speaking 5.5 Overall Band Score 5.5"
        val ieltsRes = UploadVerificationEngine.verifyExtractedText("LANGUAGE_IELTS", trickyIelts, 4096L)
        assertTrue(ieltsRes.accepted)
        assertEquals(5.5, ieltsRes.extractedScore!!, 0.01)

        // Category mismatch: TOEIC certificate uploaded into LANGUAGE_IELTS must be rejected cleanly
        val toeicText = "TOEIC Listening and Reading Listening 420 Reading 430 Total Score 850"
        val mismatchRes = UploadVerificationEngine.verifyExtractedText("LANGUAGE_IELTS", toeicText, 4096L)
        assertFalse("TOEIC uploaded into IELTS slot must be rejected", mismatchRes.accepted)
        assertTrue(mismatchRes.reason.contains("TOEIC", ignoreCase = true))

        val validToeic = UploadVerificationEngine.verifyExtractedText("LANGUAGE_TOEIC", toeicText, 4096L)
        assertTrue(validToeic.accepted)
        assertEquals(850.0, validToeic.extractedScore!!, 0.1)

        // Word-boundary check: "Saturday action practice 1400" must NOT pass as SAT/ACT
        val fakeStd = UploadVerificationEngine.verifyExtractedText(
            "STANDARDIZED_TEST",
            "On Saturday morning we took action during practice session number 1400 at school",
            4096L
        )
        assertFalse("Random prose containing 'Saturday'/'action' must NOT pass STANDARDIZED_TEST", fakeStd.accepted)
    }

    @Test
    fun dynamicProfileDoesNotUnlockStdTestFromKaistForm() {
        val kaistForm = ScholarshipDocumentEntity(
            id = "doc_kaist_forms",
            scholarshipId = "kaist_ug",
            title = "KAIST Application Form",
            category = "FORM",
            status = "READY",
            localFileUri = "/tmp/kaist_form.pdf",
            dueDateEpoch = 0L,
            notes = ""
        )
        val profileWithoutStd = DynamicProfileEvaluator.buildProfile(
            documents = listOf(kaistForm),
            achievements = emptyList(),
            settings = LockInSettings()
        )
        assertFalse("KAIST form must NOT falsely unlock hasStandardizedTest", profileWithoutStd.hasStandardizedTest)

        val stdAchievement = AchievementEntity(
            id = "ach_sat",
            category = "STANDARDIZED_TEST",
            title = "SAT 1520",
            extractedScore = 1520.0,
            verifiedPoints = 20,
            fileUri = "/tmp/sat.pdf",
            fileHashSha256 = "abc",
            verificationSummary = "SAT 1520 terverifikasi",
            createdAtEpoch = 1000L
        )
        val profileWithStd = DynamicProfileEvaluator.buildProfile(
            documents = listOf(kaistForm),
            achievements = listOf(stdAchievement),
            settings = LockInSettings()
        )
        assertTrue("Verified SAT achievement must unlock hasStandardizedTest", profileWithStd.hasStandardizedTest)
    }

    @Test
    fun weaknessEngineIgnoresUntestedModalitiesForBottleneckAndWeightsRecency() {
        val nodes = listOf(
            MasteryNodeEntity("math_b1_algebra", "MATH", "SCHOLARSHIP", 1, "Aljabar", "", 20, 0, 120, 0, "UNSTARTED", "", "[]")
        )
        // 4 written attempts (all wrong) + 0 oral recordings -> bottleneck MUST be written accuracy, NOT untested oral 0/100
        val wrongAttempts = listOf(
            PracticeAttemptEntity("1", "math_b1_algebra", "Aljabar", "STANDARD", false, 40, "SALAH_TANDA", 5, 0, 2, "", "", 4000L),
            PracticeAttemptEntity("2", "math_b1_algebra", "Aljabar", "STANDARD", false, 42, "SALAH_TANDA", 5, 0, 2, "", "", 3000L),
            PracticeAttemptEntity("3", "math_b1_algebra", "Aljabar", "STANDARD", false, 38, "KONSEP_ATURAN", 5, 0, 2, "", "", 2000L),
            PracticeAttemptEntity("4", "math_b1_algebra", "Aljabar", "STANDARD", false, 45, "KONSEP_ATURAN", 5, 0, 2, "", "", 1000L)
        )
        val report = WeaknessAndAdaptiveEngine.analyze(emptyList(), wrongAttempts, nodes)
        assertTrue(
            "Bottleneck must target tested written dimension, got: ${report.rootBottleneck}",
            report.rootBottleneck.contains("Ketepatan Problem Solving", ignoreCase = true)
        )
        assertFalse(
            "Bottleneck must NOT be hijacked by untested Intonasi Vocal",
            report.rootBottleneck.contains("Intonasi Vocal", ignoreCase = true)
        )

        // Recency weighting: 3 newest CORRECT after 3 oldest WRONG -> accuracy must be > 55%
        val improvingAttempts = listOf(
            PracticeAttemptEntity("6", "math_b1_algebra", "Aljabar", "STANDARD", true, 28, "LANCAR", 5, 0, 2, "", "", 6000L),
            PracticeAttemptEntity("5", "math_b1_algebra", "Aljabar", "STANDARD", true, 30, "LANCAR", 5, 0, 2, "", "", 5000L),
            PracticeAttemptEntity("4", "math_b1_algebra", "Aljabar", "STANDARD", true, 31, "LANCAR", 5, 0, 2, "", "", 4000L),
            PracticeAttemptEntity("3", "math_b1_algebra", "Aljabar", "STANDARD", false, 60, "SALAH_TANDA", 5, 0, 2, "", "", 3000L),
            PracticeAttemptEntity("2", "math_b1_algebra", "Aljabar", "STANDARD", false, 65, "SALAH_TANDA", 5, 0, 2, "", "", 2000L),
            PracticeAttemptEntity("1", "math_b1_algebra", "Aljabar", "STANDARD", false, 70, "SALAH_TANDA", 5, 0, 2, "", "", 1000L)
        )
        val impReport = WeaknessAndAdaptiveEngine.analyze(emptyList(), improvingAttempts, nodes)
        val accDim = impReport.writtenDimensions.firstOrNull { it.key == "accuracy" }
        assertNotNull(accDim)
        assertTrue("Recency-weighted accuracy (${accDim!!.score}) should exceed flat 50%", accDim.score > 55)
    }

    @Test
    fun academicWritingEvaluatorScoresStructureRegisterAndBandAccurately() {
        val prompt = AcademicWritingEvaluator.promptsForTrack("IELTS_TASK2").first()

        val strongEssay = """
            The rapid adoption of autonomous systems and robotics across modern industries has transformed repetitive labor. Although critics warn about short-term employment transition, I strongly argue that the long-term advantages in safety, precision, and efficiency clearly outweigh the disadvantages.

            Firstly, autonomous robotics significantly mitigates workplace injury in hazardous environments. For example, automated inspection units operate reliably in high-temperature facilities where human fatigue frequently leads to error. Furthermore, consistent calibration improves production quality and lowers operational waste.

            In contrast, opponents emphasize that automation may displace routine jobs. However, this challenge can be addressed through targeted technical reskilling and stronger STEM education. Therefore, when supported by proactive labor policy, autonomous technology yields substantial societal benefits.
        """.trimIndent()

        val strongEval = AcademicWritingEvaluator.evaluate(prompt, strongEssay, isZeroStart = true)
        assertTrue("Strong essay should achieve Band >= 6.0, got ${strongEval.estimatedBand}", strongEval.estimatedBand >= 6.0)
        assertTrue("Strong essay should detect academic connectors", strongEval.connectorsUsed.size >= 4)
        assertTrue("Strong essay should have zero informal flags", strongEval.informalFlags.isEmpty())
        assertTrue("Strong essay should pass starter target", strongEval.passedTarget)

        val informalDraft = "Robots are very good and they do a lot of stuff so people don't work hard."
        val weakEval = AcademicWritingEvaluator.evaluate(prompt, informalDraft, isZeroStart = true)
        assertFalse("Short informal draft must not pass target", weakEval.passedTarget)
        assertTrue("Informal draft must flag slang/contractions", weakEval.informalFlags.size >= 3)
        assertTrue("Strong essay band (${strongEval.estimatedBand}) must exceed weak draft (${weakEval.estimatedBand})", strongEval.estimatedBand > weakEval.estimatedBand)
    }

    @Test
    fun dspDetectsStumblePatternAndZeroStartScaffoldingProvidesHints() {
        val sr = 16000
        // Simulate hesitant fragmented speech ("terbata-bata"): 0.30s burst + 0.85s pause repeated 5 times
        val burst = synthTone(sr, 0.30, { 155.0 }, amplitude = 3600.0)
        val stall = ShortArray((sr * 0.85).toInt()) { 0 }
        var fragmented = ShortArray(0)
        repeat(5) { fragmented += (burst + stall) }
        fragmented += synthTone(sr, 0.40, { 160.0 }, amplitude = 3600.0)

        val res = OralDspAnalyzer.analyzePcmSamples(fragmented, sr)
        assertTrue("Fragmented hesitant speech should detect >=3 stumbles, got ${res.stumbleCount}", res.stumbleCount >= 3)
        assertTrue("Weakness tags should mention terbata-bata, got: ${res.weaknessTags}", res.weaknessTags.contains("Terbata-bata", ignoreCase = true))

        // Zero-start scaffolding check
        val zeroReport = WeaknessAndAdaptiveEngine.analyze(emptyList(), emptyList(), emptyList())
        assertEquals("ZERO_START", zeroReport.recommendedDifficulty)
        assertTrue(zeroReport.crossSkillInsight.isNotBlank())

        val physProb = PracticeAndPromptGenerator.generateMathOrPhysicsProblem("phys_mext_core", seed = 42L)
        assertEquals("Physics problem must supply 3-level hint ladder", 3, physProb.hints.size)
        assertEquals("Physics problem must supply 3-part English speaking frame", 3, physProb.speakingFrame.size)

        val ieltsPrompt = PracticeAndPromptGenerator.nextIeltsSpeakingPrompt(emptySet(), seed = 7L)
        assertTrue(ieltsPrompt.prepOutline.isNotEmpty())
        assertTrue(ieltsPrompt.bridgePhrases.isNotEmpty())
    }

    @Test
    fun bktEngineTracksMasteryForgettingCurveAndPrerequisiteGating() {
        val now = 2_000_000_000_000L
        val dayMs = 86_400_000L
        val nodes = listOf(
            MasteryNodeEntity("math_b1_algebra", "MATH", "SCHOLARSHIP", 1, "Aljabar", "", 20, 0, 120, 0, "UNSTARTED", "", "[]"),
            MasteryNodeEntity("math_b4_calculus", "MATH", "SCHOLARSHIP", 4, "Kalkulus", "", 20, 0, 120, 0, "UNSTARTED", "", "[]"),
            MasteryNodeEntity("phys_mext_core", "PHYSICS", "SCHOLARSHIP", 11, "Fisika", "", 20, 0, 120, 0, "UNSTARTED", "", "[]")
        )

        // 1. Weak Algebra must gate Calculus prerequisite and rank Algebra #1
        val weakAlg = listOf(
            PracticeAttemptEntity("a1", "math_b1_algebra", "Aljabar", "STANDARD", false, 60, "KONSEP_ATURAN", 0, 0, 1, "", "", now - dayMs),
            PracticeAttemptEntity("a2", "math_b1_algebra", "Aljabar", "STANDARD", false, 55, "KONSEP_ATURAN", 0, 0, 1, "", "", now - 1000L)
        )
        val gatedPlan = AdaptiveLearningEngine.computePlan(now, nodes, weakAlg, emptyList())
        val calcState = gatedPlan.skillStates.first { it.nodeId == "math_b4_calculus" }
        assertFalse("Calculus must be gated when Algebra BKT < 42%", calcState.prerequisitesMet)
        assertEquals("math_b1_algebra", gatedPlan.topFocusNode?.nodeId)

        // 2. Strong recent mastery grows BKT > 75%, and after 15 days idle triggers Spaced Review
        val strongOld = listOf(
            PracticeAttemptEntity("s1", "phys_mext_core", "Fisika", "STANDARD", true, 30, "LANCAR", 0, 0, 2, "", "", now - 17 * dayMs),
            PracticeAttemptEntity("s2", "phys_mext_core", "Fisika", "STANDARD", true, 28, "LANCAR", 0, 0, 2, "", "", now - 16 * dayMs),
            PracticeAttemptEntity("s3", "phys_mext_core", "Fisika", "STANDARD", true, 25, "LANCAR", 0, 0, 2, "", "", now - 15 * dayMs)
        )
        val freshPlan = AdaptiveLearningEngine.computePlan(now - 15 * dayMs + 3600_000L, nodes, strongOld, emptyList())
        val freshPhys = freshPlan.skillStates.first { it.nodeId == "phys_mext_core" }
        assertTrue("3 clean correct attempts should raise BKT >= 75%, got ${freshPhys.bktMasteryPercent}", freshPhys.bktMasteryPercent >= 75)
        assertFalse("Freshly practiced node should not yet need spaced review", freshPhys.needsSpacedReview)

        val stalePlan = AdaptiveLearningEngine.computePlan(now, nodes, strongOld, emptyList())
        val stalePhys = stalePlan.skillStates.first { it.nodeId == "phys_mext_core" }
        assertTrue("After 15 days idle, forgetting curve should lower retrievability < 80%, got ${stalePhys.retrievabilityPercent}", stalePhys.retrievabilityPercent < 80)
        assertTrue("Stale mastered node must trigger needsSpacedReview", stalePhys.needsSpacedReview)
        assertEquals("PERLU REVIEW", stalePhys.status)
    }

    @Test
    fun writingEvaluatorPinpointsComplexSentencesRepetitionAndInformalRegister() {
        val prompt = AcademicWritingEvaluator.promptsForTrack("IELTS_TASK2").first()
        val choppyDraft = "The robot moves fast. The robot sees walls. The robot stops quickly. The robot is very good."
        val eval = AcademicWritingEvaluator.evaluate(prompt, choppyDraft, isZeroStart = true)

        val complexSub = eval.subSkills.first { it.code == "WR_LOW_COMPLEX_SENTENCE" }
        val repSub = eval.subSkills.first { it.code == "WR_WORD_REPETITION" }
        val regSub = eval.subSkills.first { it.code == "WR_INFORMAL_REGISTER" }
        val cohSub = eval.subSkills.first { it.code == "WR_NO_CONTRAST_LINK" }

        assertEquals("KURANG", complexSub.status)
        assertEquals("KURANG", repSub.status)
        assertTrue("Must explicitly list repeated word 'robot (4x)'", eval.repeatedWords.any { it.startsWith("robot") })
        assertEquals("KURANG", regSub.status)
        assertEquals("KURANG", cohSub.status)
        assertEquals(8, eval.subSkills.size)
    }

    @Test
    fun diagnosticPlacementEvaluatesAllSectionsAndRoutesStartingFocus() {
        val summary = DiagnosticAssessmentEngine.evaluateDiagnostic(
            stemAnswers = mapOf(
                "diag_alg" to "99",       // wrong -> must route to Algebra foundation
                "diag_calc" to "",        // skipped
                "diag_phys" to "72",      // right (0.5 * 4 * 36)
                "diag_logic" to "!Q -> !P" // right semantic contrapositive
            ),
            writingDraft = "The robot uses sensors. The robot moves safely. Sensors are very good.",
            speakingLevelIndex = 0
        )
        assertFalse(summary.stemResults[0].second.isCorrect)
        assertTrue(summary.stemResults[2].second.isCorrect)
        assertTrue(summary.stemResults[3].second.isCorrect)
        assertEquals(5, summary.practiceSeeds.size)
        assertTrue(summary.startingFocusTitle.contains("Aljabar", ignoreCase = true))
        assertTrue(summary.writingEval.subSkills.any { it.code == "WR_LOW_COMPLEX_SENTENCE" && it.status == "KURANG" })
    }

    @Test
    fun speakingEvaluationEngineProducesFull8FactorAuditWithTranscriptAndFillers() {
        val shakyDsp = OralDspMetrics(
            speechDetected = true,
            signalQuality = "BAIK",
            avgRmsDb = -24.0,
            peakRmsDb = -10.0,
            noiseFloorDb = -52.0,
            startDelaySec = 5.2,
            voicedRatio = 0.45f,
            activeSpeechSeconds = 18.0,
            speechRateSps = 1.6f,
            pitchVarianceHz = 8.5,
            pausesOver3Sec = 2,
            pausesOver5Sec = 1,
            longestPauseSec = 5.8,
            fillerStretchCount = 3,
            stumbleCount = 4,
            structureScore = 48
        )
        val fillerTranscript = "Um uh like basically the robot um moves uh like fast."
        val shakyAudit = SpeakingEvaluationEngine.evaluate(
            dsp = shakyDsp,
            promptText = "Explain why an IMU drifts over time in autonomous robots.",
            transcript = fillerTranscript,
            durationSeconds = 20
        )
        assertEquals(8, shakyAudit.subSkills.size)
        assertEquals("KURANG", shakyAudit.subSkills.first { it.code == "SPK_LONG_PAUSE" }.status)
        assertEquals("KURANG", shakyAudit.subSkills.first { it.code == "SPK_FILLER_STUMBLE" }.status)
        assertEquals("KURANG", shakyAudit.subSkills.first { it.code == "SPK_MONOTONE" }.status)
        assertEquals("KURANG", shakyAudit.subSkills.first { it.code == "SPK_START_DELAY" }.status)
        assertEquals("KURANG", shakyAudit.subSkills.first { it.code == "SPK_DISCOURSE" }.status)
        assertTrue("Must detect verbal fillers um/uh/like", shakyAudit.detectedSpokenFillers.size >= 3)

        val strongDsp = OralDspMetrics(
            speechDetected = true,
            signalQuality = "BAIK",
            avgRmsDb = -18.0,
            peakRmsDb = -8.0,
            noiseFloorDb = -54.0,
            startDelaySec = 1.2,
            voicedRatio = 0.78f,
            activeSpeechSeconds = 28.0,
            speechRateSps = 3.1f,
            pitchVarianceHz = 24.0,
            pausesOver3Sec = 0,
            pausesOver5Sec = 0,
            longestPauseSec = 0.8,
            fillerStretchCount = 0,
            stumbleCount = 0,
            structureScore = 88
        )
        val strongTranscript = "Firstly, an IMU drifts over time because small gyroscope bias errors accumulate during integration. Therefore, combining IMU data with camera odometry keeps autonomous navigation stable."
        val strongAudit = SpeakingEvaluationEngine.evaluate(
            dsp = strongDsp,
            promptText = "Explain why an IMU drifts over time in autonomous robots.",
            transcript = strongTranscript,
            durationSeconds = 28
        )
        assertTrue("Strong speaking band (${strongAudit.estimatedBand}) must exceed shaky (${shakyAudit.estimatedBand})", strongAudit.estimatedBand > shakyAudit.estimatedBand + 1.0)
        assertTrue("Strong speaking must detect English transitions", strongAudit.detectedTransitions.size >= 3)
        assertEquals("KUAT", strongAudit.subSkills.first { it.code == "SPK_DISCOURSE" }.status)
    }

    @Test
    fun dspRejectsConstantNoisyRoomHumAndAnswerEvaluatorCatches10xDecimalSlip() {
        val sr = 16000
        // Simulate steady white/pink room fan hum around -40 dB (no harmonic vocal fold periodicity)
        val rng = java.util.Random(1234L)
        val fanHum = ShortArray(sr * 2) { ((rng.nextDouble() * 2.0 - 1.0) * 420.0).toInt().toShort() }
        val humRes = OralDspAnalyzer.analyzePcmSamples(fanHum, sr)
        assertFalse("Constant -40dB room fan hum must NOT falsely trigger speechDetected", humRes.speechDetected)

        // 10x decimal slip diagnosis
        val physProb = PracticeProblem("p_10x", "phys_mext_core", "Fisika", "Ek", 72.0, emptyList(), emptyList(), "")
        val slip10x = AnswerEvaluator.evaluate(physProb, "720", 25)
        assertFalse(slip10x.isCorrect)
        assertEquals("SALAH_DESIMAL_10X", slip10x.errorTag)
    }

    @Test
    fun allGeneratedStemProblemsAreMathematicallyValidAndDiagnosticWritingMapsCleanly() {
        val allNodeIds = listOf(
            "math_b1_algebra", "math_b2_functions", "math_b3_trig", "math_b4_calculus",
            "math_b5_sequences", "math_b6_combinatorics", "math_b7_matrices_vectors",
            "math_b8_logic", "phys_mext_core"
        )
        for (nodeId in allNodeIds) {
            for (seed in 1L..40L) {
                val p = PracticeAndPromptGenerator.generateMathOrPhysicsProblem(nodeId, seed)
                assertTrue("Question must be non-blank for $nodeId", p.question.isNotBlank())
                assertEquals("Every problem must provide 3 progressive hints ($nodeId)", 3, p.hints.size)
                assertEquals("Every problem must provide 3-step English frame ($nodeId)", 3, p.speakingFrame.size)
                if (p.expectedNumericAnswer != null) {
                    assertTrue("Numeric answer must be finite for $nodeId", p.expectedNumericAnswer.isFinite())
                    val eval = AnswerEvaluator.evaluate(p, p.expectedNumericAnswer.toString(), 25)
                    assertTrue("Expected answer must self-verify for ${p.id}", eval.isCorrect)
                } else {
                    assertTrue("Text problem must accept its primary answer (${p.id})", AnswerEvaluator.evaluate(p, p.acceptedTextAnswers.first(), 25).isCorrect)
                }
            }
        }

        // Verify Diagnostic writing nodeId ("eng_academic_writing") feeds Writing dimension, NOT STEM accuracy
        val nodes = listOf(
            MasteryNodeEntity("math_b1_algebra", "MATH", "SCHOLARSHIP", 1, "Aljabar", "", 20, 0, 120, 0, "UNSTARTED", "", "[]"),
            MasteryNodeEntity("math_b4_calculus", "MATH", "SCHOLARSHIP", 4, "Kalkulus", "", 20, 0, 120, 0, "UNSTARTED", "", "[]"),
            MasteryNodeEntity("eng_academic_writing", "ENGLISH", "SCHOLARSHIP", 11, "Writing", "", 20, 0, 120, 0, "UNSTARTED", "", "[]")
        )
        val diagWrOnly = listOf(
            PracticeAttemptEntity("w1", "eng_academic_writing", "Writing", "DIAGNOSTIC", true, 90, "WR_LOW_COMPLEX_SENTENCE", 78, 0, 2, "", "", 1000L)
        )
        val wReport = WeaknessAndAdaptiveEngine.analyze(emptyList(), diagWrOnly, nodes)
        val writingDim = wReport.writtenDimensions.first { it.key == "writing" }
        val accDim = wReport.writtenDimensions.first { it.key == "accuracy" }
        assertTrue("Diagnostic writing must populate writing dimension score (${writingDim.score})", writingDim.score >= 70)
        assertEquals("Diagnostic writing must NOT leak into STEM math accuracy", "BELUM DIUJI", accDim.status)

        // Untested Algebra must still gate Calculus prerequisite
        val plan = AdaptiveLearningEngine.computePlan(2000L, nodes, emptyList(), emptyList())
        assertFalse("Untested Algebra (<42%) must gate Calculus", plan.skillStates.first { it.nodeId == "math_b4_calculus" }.prerequisitesMet)
    }

    @Test
    fun appUpdateSemVerAndChecksumParsingAreAccurate() {
        assertTrue(com.lockin.app.service.AppUpdateManager.isNewerVersion("v2.1.0", "2.0.0"))
        assertTrue(com.lockin.app.service.AppUpdateManager.isNewerVersion("v2.10.0", "2.9.0"))
        assertTrue(com.lockin.app.service.AppUpdateManager.isNewerVersion("2.0.1", "2.0.0"))
        assertTrue(com.lockin.app.service.AppUpdateManager.isNewerVersion("v3.0.0", "2.9.9"))
        assertFalse(com.lockin.app.service.AppUpdateManager.isNewerVersion("v2.0.0", "2.0.0"))
        assertFalse(com.lockin.app.service.AppUpdateManager.isNewerVersion("v1.9.9", "2.0.0"))
        assertFalse(com.lockin.app.service.AppUpdateManager.isNewerVersion("v2.0.0-beta.1", "2.0.0"))
        assertTrue(com.lockin.app.service.AppUpdateManager.isNewerVersion("v2.3.0", "2.3.0-rc.1"))
        assertFalse(com.lockin.app.service.AppUpdateManager.isNewerVersion("v2.3.0-rc.1", "2.3.0"))

        // Room migration safety guard: every version bump from v3 -> SCHEMA_VERSION must have a registered migration
        val migrations = com.lockin.app.data.local.AppDatabase.MIGRATIONS
        for (v in 3 until com.lockin.app.data.local.AppDatabase.SCHEMA_VERSION) {
            assertTrue(
                "Missing non-destructive Room Migration($v, ${v + 1})!",
                migrations.any { it.startVersion == v && it.endVersion == v + 1 }
            )
        }

        val fakeHash = "a1b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f90"
        val checksums = """
            # SHA-256 checksums
            $fakeHash  LockIn-OS-v2.1.0.apk
            ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff *other.apk
        """.trimIndent()
        assertEquals(
            fakeHash,
            com.lockin.app.service.AppUpdateManager.parseSha256ForAsset(checksums, "LockIn-OS-v2.1.0.apk")
        )
        assertEquals(
            "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff",
            com.lockin.app.service.AppUpdateManager.parseSha256ForAsset(checksums, "other.apk")
        )
        assertEquals(
            null,
            com.lockin.app.service.AppUpdateManager.parseSha256ForAsset(checksums, "missing.apk")
        )
    }

    @Test
    fun writingPreservesDecimalsAndDetectsRealGrammarErrors() {
        val task1 = AcademicWritingEvaluator.promptsForTrack("IELTS_TASK1").first()
        val text = "Overall, standalone IMU error rose sharply from 0.2m at 10s to 8.4m at 60s, whereas IMU plus camera fusion stayed stable between 0.15m and 0.42m. Consequently, e.g. drift accumulates rapidly without visual updates."
        val eval = AcademicWritingEvaluator.evaluate(task1, text, isZeroStart = true)
        assertEquals("Decimal numbers and e.g. must NOT split sentences into fragments", 2, eval.sentenceCount)
        assertTrue("Complex sentence ratio must remain accurate (>45%)", eval.complexSentenceRatio >= 0.45)

        val brokenGrammar = "Robots is a autonomous system and it are working well because sensors can worked reliably."
        val badEval = AcademicWritingEvaluator.evaluate(task1, brokenGrammar, isZeroStart = true)
        assertTrue("Grammar detector must catch a/an, SVA, or modal errors", badEval.grammarErrorFlags.size >= 2)
    }

    @Test
    fun spokenMathParsingAndOralMathAnswerVerificationWork() {
        assertEquals(-1.5, AnswerEvaluator.parseMathNumber("minus three halves")!!, 1e-4)
        assertEquals(4.0, AnswerEvaluator.parseMathNumber("square root of 16")!!, 1e-4)
        assertEquals(0.5, AnswerEvaluator.parseMathNumber("sine of 30")!!, 1e-3)
        assertEquals(0.0015, AnswerEvaluator.parseMathNumber("1.5e-3")!!, 1e-6)
        assertEquals(16.0, AnswerEvaluator.parseMathNumber("four squared")!!, 1e-4)

        val goodDsp = OralDspMetrics(
            speechDetected = true,
            signalQuality = "BAIK",
            avgRmsDb = -20.0,
            peakRmsDb = -10.0,
            noiseFloorDb = -48.0,
            startDelaySec = 1.0,
            voicedRatio = 0.72f,
            activeSpeechSeconds = 18.0,
            speechRateSps = 3.0f,
            pitchVarianceHz = 22.0,
            structureScore = 82,
            suggestedRating = "SMOOTH"
        )
        val offTopicAudit = SpeakingEvaluationEngine.evaluate(
            dsp = goodDsp,
            promptText = "Solve 3x - 7 = 14",
            transcript = "First the weather is very sunny today because therefore I enjoy walking outside in the park.",
            durationSeconds = 18,
            expectedNumericAnswer = 7.0,
            solutionSteps = listOf("3x = 21", "x = 7")
        )
        val discOff = offTopicAudit.subSkills.first { it.code == "SPK_DISCOURSE" }
        assertEquals("Fluent off-topic Oral Math transcript must fail discourse verification", "KURANG", discOff.status)

        val rightAudit = SpeakingEvaluationEngine.evaluate(
            dsp = goodDsp,
            promptText = "Solve 3x - 7 = 14",
            transcript = "First we add seven to both sides to get three x equals twenty one, therefore dividing by three gives seven.",
            durationSeconds = 18,
            expectedNumericAnswer = 7.0,
            solutionSteps = listOf("3x = 21", "x = 7")
        )
        val discOk = rightAudit.subSkills.first { it.code == "SPK_DISCOURSE" }
        assertEquals("Correct spoken math explanation must pass discourse verification", "KUAT", discOk.status)
    }

    @Test
    fun singleEasyDiagnosticAnswerDoesNotInflateBktToKuat83Percent() {
        val now = 2_000_000_000_000L
        val nodes = listOf(
            MasteryNodeEntity("math_b1_algebra", "MATH", "SCHOLARSHIP", 1, "Aljabar", "", 20, 0, 120, 0, "UNSTARTED", "", "[]"),
            MasteryNodeEntity("math_b2_functions", "MATH", "SCHOLARSHIP", 2, "Fungsi", "", 20, 0, 120, 0, "UNSTARTED", "", "[]"),
            MasteryNodeEntity("math_b4_calculus", "MATH", "SCHOLARSHIP", 4, "Kalkulus", "", 20, 0, 120, 0, "UNSTARTED", "", "[]"),
            MasteryNodeEntity("phys_mext_core", "PHYSICS", "SCHOLARSHIP", 11, "Fisika", "", 20, 0, 120, 0, "UNSTARTED", "", "[]")
        )
        val singleDiag = listOf(
            PracticeAttemptEntity("diag_alg_1", "math_b1_algebra", "Diagnostik Aljabar", "DIAGNOSTIC", true, 35, "LANCAR", 0, 0, 1, "Tes Pemetaan Awal", "", now)
        )
        val plan = AdaptiveLearningEngine.computePlan(now, nodes, singleDiag, emptyList())
        val alg = plan.skillStates.first { it.nodeId == "math_b1_algebra" }
        assertTrue("Single diagnostic probe must cap mastery <= 56%, got ${alg.bktMasteryPercent}%", alg.bktMasteryPercent <= 56)
        assertFalse("Single diagnostic probe must NOT immediately mark topic KUAT", alg.status == "KUAT")
        assertTrue("Overall readiness from 1 diagnostic probe must stay realistic (<= 30%), got ${plan.overallReadinessPercent}%", plan.overallReadinessPercent <= 30)
    }

    @Test
    fun progressiveLevelingGatesTrickyAndNextBlocksSequentially() {
        val now = 2_000_000_000_000L
        val nodes = listOf(
            MasteryNodeEntity("math_b1_algebra", "MATH", "SCHOLARSHIP", 1, "Blok 1: Aljabar", "", 20, 0, 120, 0, "UNSTARTED", "", "[]"),
            MasteryNodeEntity("math_b2_functions", "MATH", "SCHOLARSHIP", 2, "Blok 2: Fungsi", "", 20, 0, 120, 0, "UNSTARTED", "", "[]"),
            MasteryNodeEntity("math_b3_trig", "MATH", "SCHOLARSHIP", 3, "Blok 3: Trigonometri", "", 20, 0, 120, 0, "UNSTARTED", "", "[]"),
            MasteryNodeEntity("phys_mext_core", "PHYSICS", "SCHOLARSHIP", 11, "Fisika Dasar", "", 20, 0, 120, 0, "UNSTARTED", "", "[]")
        )

        // Start: Blok 1 unlocked at Lv 1 only; Blok 2, Blok 3, and Physics are gated
        val startPlan = AdaptiveLearningEngine.computePlan(now, nodes, emptyList(), emptyList())
        val b1Start = startPlan.skillStates.first { it.nodeId == "math_b1_algebra" }
        val b2Start = startPlan.skillStates.first { it.nodeId == "math_b2_functions" }
        assertTrue(b1Start.prerequisitesMet)
        assertEquals(1, b1Start.unlockedLevel)
        assertFalse("Blok 2 must be locked before Blok 1 clears Lv 1-2", b2Start.prerequisitesMet)
        assertFalse("Lv 2 must be locked at start", AdaptiveLearningEngine.isLevelUnlocked(startPlan, "math_b1_algebra", 2))

        // Pass 3 Foundation solves on Blok 1 -> unlocks Lv 2 AND Physics, while Blok 2 still stays locked!
        val lv1Attempts = (1..3).map { i ->
            PracticeAttemptEntity("f$i", "math_b1_algebra", "Aljabar Lv 1", "FOUNDATION", true, 30, "LANCAR", 2, 0, 2, "", "", now - (10 - i) * 60_000L)
        }
        val midPlan = AdaptiveLearningEngine.computePlan(now, nodes, lv1Attempts, emptyList())
        val b1Mid = midPlan.skillStates.first { it.nodeId == "math_b1_algebra" }
        val b2Mid = midPlan.skillStates.first { it.nodeId == "math_b2_functions" }
        val physMid = midPlan.skillStates.first { it.nodeId == "phys_mext_core" }
        assertEquals("3 Foundation solves must unlock Lv 2", 2, b1Mid.unlockedLevel)
        assertTrue("Clearing Blok 1 Lv 1 must unlock Physics", physMid.prerequisitesMet)
        assertFalse("Blok 2 must stay locked until Blok 1 clears Lv 2 too", b2Mid.prerequisitesMet)
        assertFalse("Lv 3 Tricky must stay locked until Lv 2 is cleared", AdaptiveLearningEngine.isLevelUnlocked(midPlan, "math_b1_algebra", 3))

        // Pass 3 Standard (Lv 2) solves on Blok 1 -> unlocks Lv 3 (Tricky) AND unlocks Blok 2 (while Blok 3 stays locked!)
        val lv2Attempts = lv1Attempts + (1..3).map { i ->
            PracticeAttemptEntity("s$i", "math_b1_algebra", "Aljabar Lv 2", "STANDARD", true, 32, "LANCAR", 2, 0, 2, "", "", now - (6 - i) * 60_000L)
        }
        val highPlan = AdaptiveLearningEngine.computePlan(now, nodes, lv2Attempts, emptyList())
        val b1High = highPlan.skillStates.first { it.nodeId == "math_b1_algebra" }
        val b2High = highPlan.skillStates.first { it.nodeId == "math_b2_functions" }
        val b3High = highPlan.skillStates.first { it.nodeId == "math_b3_trig" }
        assertEquals("3 Standard solves must unlock Lv 3 Tricky", 3, b1High.unlockedLevel)
        assertTrue("Blok 1 must be marked cleared for next block", b1High.blockClearedForNext)
        assertTrue("Clearing Blok 1 Lv 1-2 must unlock Blok 2", b2High.prerequisitesMet)
        assertFalse("Blok 3 must STILL stay locked until Blok 2 is cleared", b3High.prerequisitesMet)

        // Pass 3 Tricky (Lv 3) solves -> unlocks Lv 4 Master
        val lv3Attempts = lv2Attempts + (1..3).map { i ->
            PracticeAttemptEntity("t$i", "math_b1_algebra", "Aljabar Lv 3", "TRICKY", true, 40, "LANCAR", 2, 0, 2, "", "", now - (3 - i) * 60_000L)
        }
        val masterPlan = AdaptiveLearningEngine.computePlan(now, nodes, lv3Attempts, emptyList())
        assertEquals(4, masterPlan.skillStates.first { it.nodeId == "math_b1_algebra" }.unlockedLevel)
    }

    @Test
    fun consecutiveFailuresActivateRemedialStepDownAndRecoverAfterTwoCorrect() {
        val now = 2_000_000_000_000L
        val nodes = listOf(
            MasteryNodeEntity("math_b1_algebra", "MATH", "SCHOLARSHIP", 1, "Blok 1: Aljabar", "", 20, 0, 120, 0, "UNSTARTED", "", "[]")
        )
        val lv1Passed = (1..3).map { i ->
            PracticeAttemptEntity("f$i", "math_b1_algebra", "Aljabar", "FOUNDATION", true, 28, "LANCAR", 2, 0, 2, "", "", now - (10 - i) * 60_000L)
        }
        val twoFailsAtLv2 = lv1Passed + listOf(
            PracticeAttemptEntity("fail1", "math_b1_algebra", "Aljabar", "STANDARD", false, 55, "SALAH_TANDA", 2, 1, 2, "", "", now - 120_000L),
            PracticeAttemptEntity("fail2", "math_b1_algebra", "Aljabar", "STANDARD", false, 60, "SALAH_TANDA", 2, 2, 2, "", "", now - 60_000L)
        )
        val remedialPlan = AdaptiveLearningEngine.computePlan(now, nodes, twoFailsAtLv2, emptyList())
        val remSkill = remedialPlan.skillStates.first()
        assertTrue("2 consecutive failures must activate remedial mode", remSkill.remedialModeActive)
        assertEquals("Remedial mode must step recommendedLevel down to Lv 1", 1, remSkill.recommendedLevel)

        val recovered = twoFailsAtLv2 + listOf(
            PracticeAttemptEntity("ok1", "math_b1_algebra", "Aljabar", "FOUNDATION", true, 25, "LANCAR", 2, 0, 2, "", "", now - 30_000L),
            PracticeAttemptEntity("ok2", "math_b1_algebra", "Aljabar", "FOUNDATION", true, 24, "LANCAR", 2, 0, 2, "", "", now - 10_000L)
        )
        val recoveredPlan = AdaptiveLearningEngine.computePlan(now, nodes, recovered, emptyList())
        assertFalse("2 consecutive correct solves must clear remedial mode", recoveredPlan.skillStates.first().remedialModeActive)
    }

    @Test
    fun fourLevelProblemGeneratorProducesValidSolutionsAcrossAllNineTopics() {
        val nodeIds = listOf(
            "math_b1_algebra", "math_b2_functions", "math_b3_trig", "math_b4_calculus",
            "math_b5_sequences", "math_b6_combinatorics", "math_b7_matrices_vectors",
            "math_b8_logic", "phys_mext_core"
        )
        for (nodeId in nodeIds) {
            for (lvl in 1..4) {
                val p = PracticeAndPromptGenerator.generateMathOrPhysicsProblem(nodeId, seed = (nodeId.hashCode() + lvl * 97).toLong(), forcedLevel = lvl)
                assertEquals("Level metadata must match requested level for $nodeId", lvl, p.level)
                assertTrue("Question must not be blank for $nodeId Lv $lvl", p.question.isNotBlank())
                assertTrue("Solution steps must exist for $nodeId Lv $lvl", p.solutionSteps.isNotEmpty())
                if (p.expectedNumericAnswer != null) {
                    val ev = AnswerEvaluator.evaluate(p, p.expectedNumericAnswer.toString(), durationSeconds = 25)
                    assertTrue("Exact numeric answer must pass AnswerEvaluator for $nodeId Lv $lvl (ans=${p.expectedNumericAnswer})", ev.isCorrect)
                } else {
                    assertTrue("Text problem must have acceptedTextAnswers for $nodeId Lv $lvl", p.acceptedTextAnswers.isNotEmpty())
                    val ev = AnswerEvaluator.evaluate(p, p.acceptedTextAnswers.first(), durationSeconds = 25)
                    assertTrue("Accepted text answer must pass AnswerEvaluator for $nodeId Lv $lvl", ev.isCorrect)
                }
            }
        }
    }

    @Test
    fun confidenceQuadrantsDetectUnsureCorrectHiddenMisconceptionNoClueAndInefficiency() {
        val prob = PracticeProblem(
            id = "p_conf",
            nodeId = "math_b1_algebra",
            topicLabel = "Aljabar",
            question = "3x - 7 = 14",
            expectedNumericAnswer = 7.0,
            solutionSteps = listOf("3x = 21", "x = 7"),
            oralEnglishHint = "Add 7 and divide by 3."
        )

        // 1. Correct but Unsure ("tahu tapi ga pede") + unsimplified expression + 2 hints
        val unsureOk = AnswerEvaluator.evaluate(
            problem = prob,
            userAnswer = "21/3",
            durationSeconds = 62,
            canvasErases = 4,
            confidence = LearnerConfidence.UNSURE,
            hintsUsed = 2
        )
        assertTrue(unsureOk.isCorrect)
        assertEquals("RAGU_TAPI_BENAR", unsureOk.errorTag)
        assertEquals("RAGU_TAPI_BENAR", unsureOk.confidenceQuad)
        assertTrue("Must flag multiple process inefficiencies even when correct", unsureOk.processInefficiencies.size >= 4)
        assertTrue(unsureOk.nextTargetPrescription.isNotBlank())

        // 2. Confident yet Wrong (hidden misconception!)
        val miscon = AnswerEvaluator.evaluate(
            problem = prob,
            userAnswer = "-7",
            durationSeconds = 20,
            confidence = LearnerConfidence.CONFIDENT
        )
        assertFalse(miscon.isCorrect)
        assertEquals("SALAH_TANDA", miscon.errorTag)
        assertEquals("YAKIN_TAPI_SALAH", miscon.confidenceQuad)
        assertTrue(miscon.diagnosticFeedback.contains("MISKONSEPSI", ignoreCase = true))

        // 3. No Clue / Belum Pernah (empty answer allowed!)
        val noClue = AnswerEvaluator.evaluate(
            problem = prob,
            userAnswer = "",
            durationSeconds = 8,
            confidence = LearnerConfidence.NO_CLUE
        )
        assertFalse(noClue.isCorrect)
        assertEquals("BELUM_PERNAH", noClue.errorTag)
        assertEquals("BELUM_PERNAH", noClue.confidenceQuad)
    }

    @Test
    fun logicEvaluatorAcceptsDeMorganAndSufficientParaphrases() {
        val deMorgan = PracticeAndPromptGenerator.generateMathOrPhysicsProblem("math_b8_logic", seed = 7L, forcedLevel = 3)
        assertTrue(AnswerEvaluator.evaluate(deMorgan, "sensor mati atau baterai tidak penuh", 25).isCorrect)
        assertTrue(AnswerEvaluator.evaluate(deMorgan, "!p || !q", 25).isCorrect)
        assertFalse(AnswerEvaluator.evaluate(deMorgan, "sensor tidak aktif dan baterai tidak penuh", 25).isCorrect)

        val suff = PracticeAndPromptGenerator.generateMathOrPhysicsProblem("math_b8_logic", seed = 7L, forcedLevel = 4)
        assertTrue(AnswerEvaluator.evaluate(suff, "syarat cukup", 20).isCorrect)
        assertFalse(AnswerEvaluator.evaluate(suff, "syarat perlu", 20).isCorrect)
    }

    @Test
    fun diagnosticAndWeaknessCrossCheckCaptureConfidenceGapMisconceptionAndTargetRoadmaps() {
        val now = 2_000_000_000_000L
        val diag = DiagnosticAssessmentEngine.evaluateDiagnostic(
            stemAnswers = mapOf(
                "diag_alg" to "7",      // right, but unsure!
                "diag_calc" to "99",    // confident, but wrong!
                "diag_phys" to "",      // no clue!
                "diag_logic" to "~q -> ~p"
            ),
            writingDraft = "Sensors help robots move better. Camera is good. IMU is also good.",
            speakingLevelIndex = 1,
            nowEpoch = now,
            stemConfidences = mapOf(
                "diag_alg" to LearnerConfidence.UNSURE,
                "diag_calc" to LearnerConfidence.CONFIDENT,
                "diag_phys" to LearnerConfidence.NO_CLUE,
                "diag_logic" to LearnerConfidence.CONFIDENT
            ),
            stemDurationsSec = mapOf("diag_alg" to 68, "diag_calc" to 18, "diag_phys" to 5, "diag_logic" to 22)
        )
        assertTrue("Diagnostic must flag micro-findings for unsure/no-clue/misconception", diag.microFindings.size >= 3)
        assertTrue("Diagnostic must output concrete target gap advice", diag.targetGapAdvice.size >= 2)
        val wrSeed = diag.practiceSeeds.first { it.nodeId == "eng_academic_writing" }
        assertTrue("Writing diagnostic seed must persist weakTagCodes", wrSeed.recognizedWorkflowNote.contains("WR_"))

        val nodes = listOf(
            MasteryNodeEntity("math_b1_algebra", "MATH", "SCHOLARSHIP", 1, "Blok 1: Aljabar", "", 20, 0, 120, 0, "UNSTARTED", "", "[]"),
            MasteryNodeEntity("math_b4_calculus", "MATH", "SCHOLARSHIP", 4, "Blok 4: Kalkulus", "", 20, 0, 120, 0, "UNSTARTED", "", "[]"),
            MasteryNodeEntity("phys_mext_core", "PHYSICS", "SCHOLARSHIP", 11, "Fisika Dasar", "", 20, 0, 120, 0, "UNSTARTED", "", "[]"),
            MasteryNodeEntity("eng_academic_writing", "ENGLISH", "SCHOLARSHIP", 11, "Writing", "", 20, 0, 120, 0, "UNSTARTED", "", "[]")
        )
        val plan = AdaptiveLearningEngine.computePlan(now, nodes, diag.practiceSeeds, listOf(diag.oralSeed))
        assertTrue("No-clue Physics must flag needsConceptIntro", plan.skillStates.first { it.nodeId == "phys_mext_core" }.needsConceptIntro)
        assertTrue("Unsure-correct Algebra must flag confidenceGapDetected", plan.skillStates.first { it.nodeId == "math_b1_algebra" }.confidenceGapDetected)
        assertTrue("Confident-wrong Calculus must flag hasHiddenMisconception", plan.skillStates.first { it.nodeId == "math_b4_calculus" }.hasHiddenMisconception)

        val report = WeaknessAndAdaptiveEngine.analyze(listOf(diag.oralSeed), diag.practiceSeeds, nodes)
        assertTrue("WeaknessReport must surface cross-check microInsights", report.microInsights.size >= 3)
        assertEquals("WeaknessReport must include 3 concrete targetScoreRoadmaps", 3, report.targetScoreRoadmaps.size)
    }

    @Test
    fun writtenHintsNeverMixOralEnglishAndStayThreeTiersAcrossAllTopicsAndLevels() {
        val topics = listOf(
            "math_b1_algebra", "math_b2_functions", "math_b3_trig", "math_b4_calculus",
            "math_b5_sequences", "math_b6_combinatorics", "math_b7_matrices_vectors",
            "math_b8_logic", "phys_mext_core"
        )
        for (nodeId in topics) {
            for (lvl in 1..4) {
                val p = PracticeAndPromptGenerator.generateMathOrPhysicsProblem(nodeId, seed = (nodeId.hashCode() + lvl).toLong(), forcedLevel = lvl)
                assertEquals("Must produce 3 progressive hints for $nodeId Lv $lvl", 3, p.hints.size)
                assertFalse(
                    "Written hints must NEVER leak Oral English ('Versi Inggris') for $nodeId Lv $lvl",
                    p.hints.any { it.contains("Versi Inggris", ignoreCase = true) }
                )
            }
        }
    }

    @Test
    fun lockedBlok4RemainsZeroPercentAfterDiagnosticPlacementUntilUnlocked() {
        val now = 2_000_000_000_000L
        val diag = DiagnosticAssessmentEngine.evaluateDiagnostic(
            stemAnswers = mapOf(
                "diag_alg" to "",      // Blok 1 still at 0/unmastered
                "diag_calc" to "12",   // User guessed/answered Calculus probe right in diagnostic!
                "diag_phys" to "",
                "diag_logic" to ""
            ),
            writingDraft = "",
            speakingLevelIndex = 0,
            nowEpoch = now,
            stemConfidences = mapOf(
                "diag_alg" to LearnerConfidence.NO_CLUE,
                "diag_calc" to LearnerConfidence.CONFIDENT,
                "diag_phys" to LearnerConfidence.NO_CLUE,
                "diag_logic" to LearnerConfidence.NO_CLUE
            )
        )
        val nodes = listOf(
            MasteryNodeEntity("math_b1_algebra", "MATH", "SCHOLARSHIP", 1, "Blok 1: Aljabar", "", 20, 0, 120, 0, "UNSTARTED", "", "[]"),
            MasteryNodeEntity("math_b2_functions", "MATH", "SCHOLARSHIP", 2, "Blok 2: Fungsi", "", 20, 0, 120, 0, "UNSTARTED", "", "[]"),
            MasteryNodeEntity("math_b3_trig", "MATH", "SCHOLARSHIP", 3, "Blok 3: Trig", "", 20, 0, 120, 0, "UNSTARTED", "", "[]"),
            MasteryNodeEntity("math_b4_calculus", "MATH", "SCHOLARSHIP", 4, "Blok 4: Limit, Turunan & Integral", "", 20, 0, 120, 0, "UNSTARTED", "", "[]")
        )
        val plan = AdaptiveLearningEngine.computePlan(now, nodes, diag.practiceSeeds, listOf(diag.oralSeed))
        val blok4 = plan.skillStates.first { it.nodeId == "math_b4_calculus" }
        assertFalse("Blok 4 must remain locked when Blok 1-3 are not mastered", blok4.prerequisitesMet)
        assertEquals("Locked Blok 4 with no real practice must report 0% effective mastery", 0, blok4.effectiveMasteryPercent)
        assertEquals("Locked Blok 4 with no real practice must report 0% BKT", 0, blok4.bktMasteryPercent)
        assertEquals("TERKUNCI", blok4.status)
    }

    @Test
    fun evaluatorHandlesUnitsThousandsTrapDiagnosticsAndLogicEdgeCases() {
        assertEquals(1000.0, AnswerEvaluator.parseMathNumber("1,000")!!, 1e-6)
        assertEquals(25.0, AnswerEvaluator.parseMathNumber("25 m^2")!!, 1e-6)
        assertEquals(6.0, AnswerEvaluator.parseMathNumber("6 Ohm")!!, 1e-6)
        assertEquals(12.0, AnswerEvaluator.parseMathNumber("12 Watt")!!, 1e-6)
        assertEquals(0.0, AnswerEvaluator.parseMathNumber("sin(3*pi)")!!, 1e-5)

        val trapProb = PracticeProblem(
            id = "trap_test",
            nodeId = "phys_mext_core",
            topicLabel = "Resistor Paralel",
            question = "6 Ohm || 3 Ohm",
            expectedNumericAnswer = 2.0,
            solutionSteps = listOf("(6*3)/(6+3) = 2"),
            oralEnglishHint = "",
            trapDiagnostics = listOf(9.0 to "Jebakan rangkaian seri! Pakai rumus paralel.")
        )
        val trapEval = AnswerEvaluator.evaluate(trapProb, "9 Ohm", 20)
        assertFalse(trapEval.isCorrect)
        assertEquals("JEBAKAN_KONSEP", trapEval.errorTag)
        assertTrue(trapEval.diagnosticFeedback.contains("seri", ignoreCase = true))

        val deMorgan = PracticeAndPromptGenerator.generateMathOrPhysicsProblem("math_b8_logic", seed = 7L, forcedLevel = 3)
        assertTrue("De Morgan with 'v' must pass", AnswerEvaluator.evaluate(deMorgan, "~p v ~q", 20).isCorrect)

        val suff = PracticeAndPromptGenerator.generateMathOrPhysicsProblem("math_b8_logic", seed = 7L, forcedLevel = 4)
        assertTrue("Explicit contrast 'syarat cukup, bukan syarat perlu' must pass", AnswerEvaluator.evaluate(suff, "syarat cukup, bukan syarat perlu", 20).isCorrect)
        assertFalse("'tidak cukup' must be rejected", AnswerEvaluator.evaluate(suff, "tidak cukup", 20).isCorrect)
    }

    @Test
    fun scratchpadLocalStepVerifierCatchesArithmeticMismatchAndSignFlip() {
        val badEq = ScratchpadAnalyzer.auditDerivationLines(
            lines = listOf("2*3 + 4 = 12", "x = 12"),
            expectedAnswer = "10"
        )
        assertTrue("Must catch 2*3 + 4 != 12 mismatch", badEq.issues.any { it.contains("tidak sama", ignoreCase = true) })

        val signFlip = ScratchpadAnalyzer.auditDerivationLines(
            lines = listOf("x = -5"),
            expectedAnswer = "5"
        )
        assertTrue("Must flag sign flip on final line", signFlip.issues.any { it.contains("minus terbalik", ignoreCase = true) })

        val clean = ScratchpadAnalyzer.auditDerivationLines(
            lines = listOf("2*3 + 4 = 10", "x = 10"),
            expectedAnswer = "10"
        )
        assertTrue("Clean derivation should have 0 issues", clean.issues.isEmpty())
        assertTrue("Clean derivation should verify >=1 numeric equation", clean.verifiedEquations >= 1)
    }

    @Test
    fun writingEvaluatorFixesSingleParaResearchTask1AcronymsAndDoubleConjunction() {
        val singleParaPrompt = AcademicWritingEvaluator.promptBank.first { it.id == "wr_research_2" }
        val oneParaEssay = "My motivation to study Perception and Autonomy Engineering stems from building an RGB camera and an LED status sensor for a mobile robot. Although low-cost hardware tends to drift, integrating mathematical control models significantly improves stability. Consequently, this curriculum aligns with my research goal to design reliable autonomous systems."
        val res1 = AcademicWritingEvaluator.evaluate(singleParaPrompt, oneParaEssay, isZeroStart = false)
        assertFalse("'an RGB' and 'an LED' must NOT be flagged as grammar errors", res1.grammarErrorFlags.any { it.contains("rgb", true) || it.contains("led", true) })
        assertEquals("Single-paragraph research prompt must NOT penalize 1 paragraph", "KUAT", res1.subSkills.first { it.code == "WR_PARAGRAPH_STRUCTURE" }.status)

        val task1Prompt = AcademicWritingEvaluator.promptsForTrack("IELTS_TASK1").first()
        val task1Text = "The dataset compares localization error over 60 seconds. Overall, standalone IMU error rose sharply from 0.2m at 10s to 8.4m at 60s, whereas IMU plus camera Kalman fusion stayed stable between 0.15m and 0.42m."
        val t1Eval = AcademicWritingEvaluator.evaluate(task1Prompt, task1Text, isZeroStart = true)
        assertEquals("Task 1 factual report with metrics must pass criterion #7 without speculative hedging", "KUAT", t1Eval.subSkills.first { it.code == "WR_NO_HEDGING" }.status)

        val doubleConjPrompt = AcademicWritingEvaluator.promptsForTrack("IELTS_TASK2").first()
        val dcEval = AcademicWritingEvaluator.evaluate(doubleConjPrompt, "Although robots are fast, but they are expensive. Because sensors drift, so we need fusion.", isZeroStart = true)
        assertTrue("Must detect double conjunction 'Although... but'", dcEval.grammarErrorFlags.any { it.contains("Konjungsi ganda", ignoreCase = true) })

        val tinyEval = AcademicWritingEvaluator.evaluate(doubleConjPrompt, "Robots are good.", isZeroStart = true)
        assertTrue("3-word fragment must be capped <= Band 3.5, got ${tinyEval.estimatedBand}", tinyEval.estimatedBand <= 3.5)
    }

    @Test
    fun speakingEvaluationDoesNotInflateScoreWhenAsrIsSkipped() {
        val dsp = OralDspMetrics(
            speechDetected = true,
            activeSpeechSeconds = 20.0,
            voicedRatio = 0.72f,
            avgRmsDb = -20.0,
            peakRmsDb = -8.0,
            noiseFloorDb = -46.0,
            pausesOver3Sec = 0,
            pausesOver5Sec = 0,
            longestPauseSec = 1.2,
            startDelaySec = 1.5,
            speechRateSps = 3.0f,
            pitchVarianceHz = 24.0,
            structureScore = 82,
            fillerStretchCount = 0,
            stumbleCount = 0,
            signalQuality = "BAIK",
            weaknessTags = "",
            coachingAdvice = "",
            suggestedRating = "SMOOTH"
        )
        val noAsr = SpeakingEvaluationEngine.evaluate(dsp = dsp, promptText = "Explain Kalman filter", transcript = "", durationSeconds = 25)
        val withGoodAsr = SpeakingEvaluationEngine.evaluate(
            dsp = dsp,
            promptText = "Explain Kalman filter",
            transcript = "Firstly, a Kalman filter estimates robot state accurately because it combines IMU predictions with camera measurements. Therefore, sensor drift is minimized.",
            durationSeconds = 25
        )
        assertTrue("Strong ASR transcript (${withGoodAsr.overallScore}) must score >= audio-only (${noAsr.overallScore})", withGoodAsr.overallScore >= noAsr.overallScore)
    }
}
