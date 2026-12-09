package com.lockin.app.service

import com.lockin.app.data.local.ScholarshipEntity
import com.lockin.app.data.model.RemoteFeedResponse
import com.lockin.app.data.model.ScholarshipSeed
import com.lockin.app.data.model.ScholarshipStage
import com.lockin.app.domain.WibTimeConverter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

data class FeedSyncResult(
    val reachablePortals: Int,
    val totalPortalsChecked: Int,
    val addedOrUpdatedCount: Int,
    val rejectedIrrelevantCount: Int,
    val statusText: String
)

class ScholarshipFeedUpdater(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    private val relevantTags = setOf(
        "cs", "ee", "electrical", "computer", "robotics", "robot", "control",
        "autonomy", "autonomous", "vision", "ai", "ml", "iot", "embedded",
        "mechatronics", "automation", "sensors", "electronics", "network", "engineering"
    )

    fun isRelevantForTarget(seed: ScholarshipSeed): Boolean {
        if (!seed.level.equals("S1", ignoreCase = true) && !seed.level.equals("Undergraduate", ignoreCase = true)) {
            return false
        }
        val blob = "${seed.program} ${seed.fieldTags.joinToString(" ")} ${seed.fitSummary}".lowercase()
        return relevantTags.any { tag -> Regex("\\b${Regex.escape(tag)}\\b").containsMatchIn(blob) }
    }

    private fun seedToWibEntity(item: ScholarshipSeed): ScholarshipEntity {
        val convertedStages = item.stages.map { st ->
            st.copy(date = WibTimeConverter.convertWindowToWib(st.date))
        }
        return ScholarshipEntity(
            id = item.id,
            name = item.name,
            program = item.program,
            country = item.country,
            level = item.level,
            fieldTagsJson = json.encodeToString(item.fieldTags),
            priorityRank = item.priorityRank,
            fitRank = item.fitRank,
            status = item.status,
            openDateEpoch = item.openDateEpoch,
            deadlineEpoch = item.deadlineEpoch,
            deadlineApprox = WibTimeConverter.convertWindowToWib(item.deadlineApprox),
            portalUrl = item.portalUrl,
            infoUrl = item.infoUrl,
            guidelinePdfUrl = item.guidelinePdfUrl,
            feeText = item.feeText,
            minAvgScore = item.minAvgScore,
            minIelts = item.minIelts,
            minToeic = item.minToeic,
            requiresStandardizedTest = item.requiresStandardizedTest,
            maxAge = item.maxAge,
            fitSummary = item.fitSummary,
            acceptanceRateText = item.acceptanceRateText,
            acceptanceRatePct = item.acceptanceRatePct,
            targetTier = item.targetTier,
            interviewWindowWib = WibTimeConverter.convertWindowToWib(item.interviewWindowWib),
            stagesJson = json.encodeToString(convertedStages),
            notes = item.notes
        )
    }

    /**
     * Built-in goal-matched S1 Perception & Autonomy catalog used during automatic discovery
     * when online feed URL is blank, keeping high-reach targets visible with acceptance rates
     * and full WIB conversion even before all documents are complete.
     */
    private fun curatedAutoDiscoveryPool(): List<ScholarshipSeed> = listOf(
        ScholarshipSeed(
            id = "mit_eecs",
            name = "MIT (Massachusetts Institute of Technology)",
            program = "BSc Electrical Engineering & Computer Science (AI & Autonomy)",
            country = "Amerika Serikat",
            level = "S1",
            fieldTags = listOf("CS", "EE", "Robotics", "Autonomy", "Vision"),
            priorityRank = 11,
            fitRank = 10,
            status = "OPEN",
            openDateEpoch = 1786752000000L,
            deadlineEpoch = 1799125140000L,
            deadlineApprox = "~5 Jan 2027, 23:59 EST",
            portalUrl = "https://apply.mitadmissions.org/",
            infoUrl = "https://mitadmissions.org/apply/",
            guidelinePdfUrl = "",
            feeText = "Need-Blind + Full Need-Based Aid",
            minAvgScore = 92.0,
            minIelts = 7.5,
            requiresStandardizedTest = true,
            acceptanceRateText = "~4.5% (International ~1.5-2%)",
            acceptanceRatePct = 4.5,
            targetTier = "DREAM_REACH",
            interviewWindowWib = "~Jan s.d. Feb 2027 (Alumni Interview -> WIB)",
            fitSummary = "Kurikulum puncak Robotics, Computer Vision, dan Autonomous Systems (CSAIL).",
            stages = listOf(
                ScholarshipStage(1, "Regular Action + Maker Portfolio", "~5 Jan 2027, 23:59 EST", listOf("Submit portofolio maker & SAT/IELTS >=7.5")),
                ScholarshipStage(2, "Pi Day Decisions", "~14 Mar 2027, 18:28 EDT", listOf("Cek hasil di portal MyMIT"))
            ),
            notes = "Target impian berdasar kesesuaian bidang Perception & Autonomy."
        ),
        ScholarshipSeed(
            id = "icl_eee_ai",
            name = "Imperial College London",
            program = "MEng Electronic & Information Engineering / Robotics & AI",
            country = "Inggris",
            level = "S1",
            fieldTags = listOf("EE", "Robotics", "Control", "AI", "Vision"),
            priorityRank = 12,
            fitRank = 11,
            status = "OPEN",
            openDateEpoch = 1788220800000L,
            deadlineEpoch = 1799949600000L,
            deadlineApprox = "~14 Jan 2027, 18:00 GMT",
            portalUrl = "https://www.ucas.com/",
            infoUrl = "https://www.imperial.ac.uk/study/apply/undergraduate/",
            guidelinePdfUrl = "",
            feeText = "President's Undergraduate / Eksternal",
            minAvgScore = 90.0,
            minIelts = 7.0,
            requiresStandardizedTest = true,
            acceptanceRateText = "~11% (EEE ~12-14%)",
            acceptanceRatePct = 11.0,
            targetTier = "DREAM_REACH",
            interviewWindowWib = "~Jan s.d. Feb 2027 (Admissions Interview UK -> WIB)",
            fitSummary = "Lab robotika & Dyson Robotics Vision top di Eropa.",
            stages = listOf(
                ScholarshipStage(1, "UCAS + ESAT Exam", "~14 Jan 2027, 18:00 GMT", listOf("Daftar UCAS dan ikut tes ESAT")),
                ScholarshipStage(2, "Technical Oral Interview", "~Jan s.d. Feb 2027", listOf("Wawancara lisan matematika & fisika dalam WIB"))
            ),
            notes = "Target impian Eropa sesuai bidang Perception & Autonomy."
        )
    )

    suspend fun syncFeedAndPortals(
        existing: List<ScholarshipEntity>,
        feedUrl: String
    ): Pair<FeedSyncResult, List<ScholarshipEntity>> = withContext(Dispatchers.IO) {
        var addedOrUpdated = 0
        var rejected = 0
        val existingIds = existing.map { it.id }.toSet()
        val upserts = mutableListOf<ScholarshipEntity>()

        // 1. Optional remote JSON scholarship feed (strictly filtered to S1 + Perception & Autonomy, converted to WIB)
        if (feedUrl.isNotBlank()) {
            runCatching {
                val req = Request.Builder().url(feedUrl.trim()).build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        val parsed = json.decodeFromString<RemoteFeedResponse>(body)
                        for (item in parsed.scholarships) {
                            if (isRelevantForTarget(item)) {
                                upserts.add(seedToWibEntity(item))
                                addedOrUpdated++
                            } else {
                                rejected++
                            }
                        }
                    }
                }
            }
        } else {
            // Auto-discover any missing curated goal-matched targets & convert existing un-converted foreign windows to WIB
            for (candidate in curatedAutoDiscoveryPool()) {
                if (candidate.id !in existingIds && isRelevantForTarget(candidate)) {
                    upserts.add(seedToWibEntity(candidate))
                    addedOrUpdated++
                }
            }
        }

        // Normalize existing foreign timezone labels to WIB if any remain
        for (ex in existing) {
            if (!ex.deadlineApprox.contains("WIB", ignoreCase = true) ||
                ex.interviewWindowWib.isNotBlank() && !ex.interviewWindowWib.contains("WIB", ignoreCase = true)
            ) {
                upserts.add(
                    ex.copy(
                        deadlineApprox = WibTimeConverter.convertWindowToWib(ex.deadlineApprox),
                        interviewWindowWib = WibTimeConverter.convertWindowToWib(ex.interviewWindowWib)
                    )
                )
            }
        }

        // 2. Check live reachability of top open portals
        val urlsToCheck = existing.mapNotNull { it.infoUrl.takeIf { u -> u.startsWith("http") } }.distinct().take(4)
        var reachable = 0
        for (url in urlsToCheck) {
            val ok = runCatching {
                val req = Request.Builder().url(url).head().build()
                okHttpClient.newCall(req).execute().use { it.code < 500 }
            }.getOrDefault(false)
            if (ok) reachable++
        }

        val status = "Portal aktif: $reachable/${urlsToCheck.size} | Target S1 cocok (WIB): +$addedOrUpdated baru (ditolak: $rejected)"
        FeedSyncResult(reachable, urlsToCheck.size, addedOrUpdated, rejected, status) to upserts
    }
}
