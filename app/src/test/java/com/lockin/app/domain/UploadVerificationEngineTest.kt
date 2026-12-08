package com.lockin.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UploadVerificationEngineTest {

    @Test
    fun rejectsRandomAndBlankUploads() {
        val randomGarbage = UploadVerificationEngine.verifyExtractedText(
            category = "LANGUAGE_IELTS",
            rawText = "hello world selfie vacation photo random text 12345",
            byteSize = 4096L
        )
        assertFalse(randomGarbage.accepted)

        val tooSmall = UploadVerificationEngine.verifyExtractedText(
            category = "ESSAY",
            rawText = "My motivation letter",
            byteSize = 100L
        )
        assertFalse(tooSmall.accepted)

        val wrongLegal = UploadVerificationEngine.verifyExtractedText(
            category = "LEGAL",
            rawText = "Struk belanja minimarket total 50000 rupiah terima kasih",
            byteSize = 2048L,
            docTitleHint = "Apostille Ijazah"
        )
        assertFalse(wrongLegal.accepted)
    }

    @Test
    fun acceptsValidIeltsToeicApostilleAndCompetition() {
        val ielts = UploadVerificationEngine.verifyExtractedText(
            category = "LANGUAGE_IELTS",
            rawText = "IELTS Test Report Form Candidate Number 001234 Overall Band Score 6.5 Listening 7.0 Reading 6.5 Writing 6.0 Speaking 6.5",
            byteSize = 12000L
        )
        assertTrue(ielts.accepted)
        assertEquals(6.5, ielts.extractedScore ?: 0.0, 0.01)

        val toeic = UploadVerificationEngine.verifyExtractedText(
            category = "LANGUAGE_TOEIC",
            rawText = "Official Score Certificate TOEIC Listening and Reading Total Score 785 valid international",
            byteSize = 12000L
        )
        assertTrue(toeic.accepted)
        assertEquals(785.0, toeic.extractedScore ?: 0.0, 0.01)

        val apostille = UploadVerificationEngine.verifyExtractedText(
            category = "LEGAL",
            rawText = "APOSTILLE Convention de La Haye du 5 octobre 1961 Kemenkumham AHU Republik Indonesia",
            byteSize = 15000L,
            docTitleHint = "Apostille Ijazah"
        )
        assertTrue(apostille.accepted)

        val comp = UploadVerificationEngine.verifyExtractedText(
            category = "COMPETITION",
            rawText = "Certificate of Achievement National Robotics Olympiad 2026 Winner 1st Place Autonomous Robot",
            byteSize = 18000L
        )
        assertTrue(comp.accepted)
        assertEquals(15, comp.verifiedPoints)
    }
}
