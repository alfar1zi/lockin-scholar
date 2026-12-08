package com.lockin.app.data

import com.lockin.app.data.model.SeedBundle
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SeedDataValidationTest {

    private fun appMainDir(): File = listOf(
        File("src/main"),
        File("app/src/main")
    ).firstOrNull { it.exists() } ?: error("src/main not found")

    @Test
    fun seedJsonHasZeroAssumptionsAndStrictS1Fit() {
        val mainDir = appMainDir()
        val assetFile = File(mainDir, "assets/seed_data.json")
        val json = Json { ignoreUnknownKeys = true }
        val bundle = json.decodeFromString<SeedBundle>(assetFile.readText())

        assertEquals("S1", bundle.profile.targetLevel)
        assertTrue(bundle.scholarships.all { it.level == "S1" })
        assertTrue(bundle.documents.all { it.status == "MISSING" })

        val mathBlocks = bundle.masteryNodes.filter { it.pillar == "MATH" }
        assertEquals(8, mathBlocks.size)
        assertTrue(bundle.masteryNodes.any { it.trackType == "EVERGREEN_MASTERY" })
        assertTrue(bundle.portfolioProjects.size >= 3)
        assertTrue(bundle.schedules.size >= 10)

        val validLinkedIds = bundle.documents.map { it.id }.toSet() +
            bundle.masteryNodes.map { it.id }.toSet() +
            bundle.portfolioProjects.map { it.id }.toSet()

        for (sch in bundle.scholarships) {
            if (sch.openDateEpoch > 0L && sch.deadlineEpoch > 0L) {
                assertTrue("${sch.id} deadline must be after openDate", sch.deadlineEpoch > sch.openDateEpoch)
            }
        }
        for (sc in bundle.schedules) {
            if (sc.linkedId.isNotBlank()) {
                assertTrue("Broken linkedId '${sc.linkedId}' in schedule '${sc.id}'", sc.linkedId in validLinkedIds)
            }
        }
    }

    @Test
    fun sourceAndAssetsContainNoPersonalNameOrEmEnDash() {
        val mainDir = appMainDir()
        val forbiddenTokenHashes = setOf("72b0d6f42cbedf0b", "e5939b181a8d1d0b", "62db210cc2ea70cf")
        val md = java.security.MessageDigest.getInstance("SHA-256")
        val wordRegex = Regex("[a-zA-Z]{4,}")
        val files = mainDir.walkTopDown()
            .filter { it.isFile && it.extension in setOf("kt", "xml", "json", "pro") }
            .toList()

        assertTrue(files.isNotEmpty())
        for (f in files) {
            val text = f.readText()
            for (match in wordRegex.findAll(text)) {
                val token = match.value.lowercase()
                val hashPrefix = md.digest(token.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
                assertTrue("Found forbidden personal token in ${f.path}", hashPrefix !in forbiddenTokenHashes)
            }
            assertTrue("Found em dash in ${f.path}", !text.contains('\u2014'))
            assertTrue("Found en dash in ${f.path}", !text.contains('\u2013'))
        }
    }
}
