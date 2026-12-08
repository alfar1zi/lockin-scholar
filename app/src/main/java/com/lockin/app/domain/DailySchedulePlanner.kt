package com.lockin.app.domain

import com.lockin.app.data.local.MasteryNodeEntity
import com.lockin.app.data.local.PortfolioProjectEntity
import com.lockin.app.data.local.ScholarshipDocumentEntity
import com.lockin.app.data.local.StudyScheduleBlockEntity

data class TimelineBlockDetail(
    val block: StudyScheduleBlockEntity,
    val modeType: String, // "BELAJAR" vs "NGERJAIN"
    val timeWindowWib: String,
    val linkedMasteryStage: String,
    val linkedProgressText: String,
    val linkedProgressRatio: Float,
    val actionTitle: String,
    val actionSteps: List<String>,
    val weaknessTip: String,
    val scholarshipImpact: String
)

object DailySchedulePlanner {

    fun buildDetailForBlock(
        block: StudyScheduleBlockEntity,
        masteryNodes: List<MasteryNodeEntity>,
        projects: List<PortfolioProjectEntity>,
        documents: List<ScholarshipDocumentEntity>,
        weaknessReport: WeaknessReport
    ): TimelineBlockDetail {
        val startStr = WibTimeConverter.formatMinuteWib(block.startMinuteOfDay).removeSuffix(" WIB")
        val endStr = WibTimeConverter.formatMinuteWib(block.startMinuteOfDay + block.durationMinutes)
        val timeWindow = "$startStr - $endStr"

        val linkedNode = masteryNodes.firstOrNull { it.id == block.linkedId }
            ?: if (block.category == "MATH") masteryNodes.firstOrNull { it.id == weaknessReport.weakestNodeId }
            else if (block.category == "ENGLISH") masteryNodes.firstOrNull { it.pillar == "ENGLISH" }
            else if (block.category == "PHYSICS") masteryNodes.firstOrNull { it.pillar == "PHYSICS" }
            else null

        val linkedProj = projects.firstOrNull { it.id == block.linkedId || (block.category == "PROJECT" && it.status == "ACTIVE") }

        val isExecution = block.category in setOf("PROJECT", "ADMIN")
        if (isExecution) {
            if (block.category == "ADMIN") {
                val missingDocs = documents.filter { it.localFileUri.isNullOrBlank() || (it.status != "READY" && it.status != "SUBMITTED") }
                val readyCount = documents.size - missingDocs.size
                val ratio = if (documents.isEmpty()) 0f else readyCount.toFloat() / documents.size.toFloat()
                val steps = buildList {
                    if (missingDocs.isNotEmpty()) {
                        missingDocs.take(3).forEach { doc ->
                            add("Siapkan & unggah ke Vault: ${doc.title}")
                        }
                    } else {
                        add("Audit kesesuaian nama file & terjemahan tersumpah di Vault.")
                    }
                    add("Cek batas waktu seluruh beasiswa target dalam zona WIB di tab Beasiswa.")
                }
                return TimelineBlockDetail(
                    block = block,
                    modeType = "NGERJAIN",
                    timeWindowWib = timeWindow,
                    linkedMasteryStage = "$readyCount/${documents.size} BERKAS",
                    linkedProgressText = "$readyCount/${documents.size} berkas terverifikasi",
                    linkedProgressRatio = ratio,
                    actionTitle = "Detail Pengerjaan Administrasi & Vault",
                    actionSteps = steps,
                    weaknessTip = "Jangan menunda dokumen legalisasi/apostille dan surat referensi karena prosesnya lintas instansi.",
                    scholarshipImpact = "Membuka kelayakan langsung di Stipendium Hungaricum, YTB Turki, Romania, dan GKS."
                )
            } else {
                val milestonesDone = linkedProj?.loggedMinutes ?: 0
                val steps = listOf(
                    "Buka repositori kode proyek (${linkedProj?.domain ?: "Perception/Control"}) dan targetkan 1 milestone selesai.",
                    "Implementasikan modul inti dengan metrik terukur (latency/error/drift) & catat hasil benchmark.",
                    "Commit progress ke GitHub dan sinkronkan di tab Mastery -> Portofolio."
                )
                return TimelineBlockDetail(
                    block = block,
                    modeType = "NGERJAIN",
                    timeWindowWib = timeWindow,
                    linkedMasteryStage = linkedProj?.status ?: "ACTIVE",
                    linkedProgressText = "${milestonesDone}m tercatat pada portofolio",
                    linkedProgressRatio = (milestonesDone / 240f).coerceIn(0f, 1f),
                    actionTitle = "Detail Pengerjaan Proyek & GitHub",
                    actionSteps = steps,
                    weaknessTip = "Utamakan bukti working demo + README terukur dibanding mengejar fitur tambahan yang belum selesai.",
                    scholarshipImpact = "Nilai tambah esai motivasi & wawancara untuk MIT, Imperial, KAIST, GKS, serta ASEAN."
                )
            }
        }

        // BELAJAR (MATH / ENGLISH / PHYSICS)
        val stage = linkedNode?.stage ?: "UNSTARTED"
        val probRatio = if (linkedNode != null && linkedNode.targetProblems > 0) {
            (linkedNode.completedProblems.toFloat() / linkedNode.targetProblems.toFloat()).coerceIn(0f, 1f)
        } else 0f

        val steps = when (block.category) {
            "ENGLISH" -> listOf(
                "Pilih 1 topik Oral STEM, IELTS Speaking, atau Academic Writing di tab Focus -> Speaking / Writing.",
                "Gunakan struktur 3 bagian wajib: Opening (klaim/identifikasi) - Method/Reason - Verification/Conclusion.",
                "Rekam suara 20-45 detik tanpa jeda >5 detik, lalu pelajari audit 8 sub-skill Speaking & Writing."
            )
            "PHYSICS" -> listOf(
                "Pahami hukum dasar & diagram benda bebas sebelum memasukkan angka.",
                "Gunakan Canvas untuk menurunkan persamaan dari F=ma, energi, atau koordinat vektor.",
                "Kerjakan soal latihan dan rangkum hubungan konsep dengan sistem autonomi/sensor."
            )
            else -> listOf(
                "Review rumus & identitas inti pada ${linkedNode?.title ?: "topik target"} (maksimal 10 menit).",
                "Buka Latihan Soal + Canvas dan tulis 1 baris per langkah aljabar.",
                "Evaluasi hasil deteksi coretan & kecepatan; targetkan <45 detik/soal di level ${weaknessReport.recommendedDifficulty}."
            )
        }

        val tip = if (linkedNode?.id == weaknessReport.weakestNodeId) {
            weaknessReport.rootBottleneck
        } else {
            weaknessReport.coachingRules.firstOrNull() ?: weaknessReport.adaptiveFocusNote
        }

        return TimelineBlockDetail(
            block = block,
            modeType = "BELAJAR",
            timeWindowWib = timeWindow,
            linkedMasteryStage = stage,
            linkedProgressText = if (linkedNode != null) {
                "${linkedNode.completedProblems}/${linkedNode.targetProblems} soal · ${linkedNode.loggedMinutes}/${linkedNode.targetMinutes}m"
            } else "${block.durationMinutes} menit sesi belajar",
            linkedProgressRatio = probRatio,
            actionTitle = "Langkah Belajar & Penguasaan Materi",
            actionSteps = steps,
            weaknessTip = tip,
            scholarshipImpact = if (block.category == "MATH") {
                "Langsung berdampak ke tes masuk Debrecen (lisan & tulis), KAIST, MEXT, serta wawancara teknis."
            } else {
                "Memperkuat kesiapan wawancara Inggris & ujian sains S1 Perception & Autonomy."
            }
        )
    }

    /**
     * Ensures every day has balanced Morning, Afternoon, and Evening study/execution blocks
     * prioritized dynamically from the user's current weakness profile so the user never wonders
     * what to study or execute first.
     */
    fun buildRecommendedDailyScheduleForDay(
        dayOfWeek: Int,
        existingForDay: List<StudyScheduleBlockEntity>,
        weaknessReport: WeaknessReport,
        adaptivePlan: AdaptiveLearningPlan? = null
    ): List<StudyScheduleBlockEntity> {
        val sortedExisting = existingForDay.filter { it.isEnabled }.sortedBy { it.startMinuteOfDay }
        if (sortedExisting.size >= 3) return sortedExisting

        val topNode = adaptivePlan?.topFocusNode
        val morningNodeId = topNode?.nodeId ?: weaknessReport.weakestNodeId
        val morningTitle = topNode?.title ?: weaknessReport.weakestNodeTitle
        val morningCat = when (topNode?.pillar) {
            "PHYSICS" -> "PHYSICS"
            "ENGLISH" -> "ENGLISH"
            else -> "MATH"
        }

        val recommendedDefaults = listOf(
            StudyScheduleBlockEntity(
                id = "rec_d${dayOfWeek}_morning",
                dayOfWeek = dayOfWeek,
                startMinuteOfDay = 360, // 06:00 WIB
                durationMinutes = 60,
                category = morningCat,
                linkedId = morningNodeId,
                title = "Belajar $morningTitle (${weaknessReport.recommendedDifficulty})",
                autoBlockApps = true,
                reminderMinutesBefore = 10,
                isEnabled = true
            ),
            StudyScheduleBlockEntity(
                id = "rec_d${dayOfWeek}_afternoon",
                dayOfWeek = dayOfWeek,
                startMinuteOfDay = 930, // 15:30 WIB
                durationMinutes = 90,
                category = "PROJECT",
                linkedId = "proj_imu_kalman",
                title = "Ngerjain Proyek Perception / GitHub Sprint",
                autoBlockApps = true,
                reminderMinutesBefore = 10,
                isEnabled = true
            ),
            StudyScheduleBlockEntity(
                id = "rec_d${dayOfWeek}_evening1",
                dayOfWeek = dayOfWeek,
                startMinuteOfDay = 1140, // 19:00 WIB
                durationMinutes = 45,
                category = "ENGLISH",
                linkedId = "eng_oral_math",
                title = "Belajar Speaking (Oral STEM/IELTS) & Academic Writing",
                autoBlockApps = true,
                reminderMinutesBefore = 10,
                isEnabled = true
            ),
            StudyScheduleBlockEntity(
                id = "rec_d${dayOfWeek}_evening2",
                dayOfWeek = dayOfWeek,
                startMinuteOfDay = 1215, // 20:15 WIB
                durationMinutes = 45,
                category = "ADMIN",
                linkedId = "",
                title = "Ngerjain Audit Berkas Vault & Review Kelemahan",
                autoBlockApps = false,
                reminderMinutesBefore = 10,
                isEnabled = true
            )
        )

        // Merge: keep user's existing enabled blocks for that day and fill non-overlapping time windows
        val combined = sortedExisting.toMutableList()
        for (slot in recommendedDefaults) {
            val overlaps = combined.any { ex ->
                val exEnd = ex.startMinuteOfDay + ex.durationMinutes
                val slEnd = slot.startMinuteOfDay + slot.durationMinutes
                slot.startMinuteOfDay < exEnd && slEnd > ex.startMinuteOfDay
            }
            if (!overlaps) combined.add(slot)
        }
        return combined.sortedBy { it.startMinuteOfDay }
    }
}
