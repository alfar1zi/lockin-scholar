package com.lockin.app.domain

import com.lockin.app.data.local.MasteryNodeEntity
import com.lockin.app.data.local.OralDrillRecordingEntity
import com.lockin.app.data.local.PracticeAttemptEntity
import kotlin.math.exp

data class DimensionScore(
    val key: String,
    val label: String,
    val score: Int,
    val status: String, // "KUAT", "PERLU LATIHAN", "KRITIS"
    val finding: String
)

data class TargetScoreRoadmap(
    val targetName: String,
    val currentEstimate: String,
    val nextMilestone: String,
    val topTierPrescription: String
)

data class WeaknessReport(
    val weakestNodeId: String,
    val weakestNodeTitle: String,
    val recommendedDifficulty: String, // "ZERO_START", "FOUNDATION", "STANDARD", "OLYMPIC_SPEED"
    val oralDimensions: List<DimensionScore>,
    val writtenDimensions: List<DimensionScore>,
    val recurringPatterns: List<String>,
    val rootBottleneck: String,
    val coachingRules: List<String>,
    val adaptiveFocusNote: String,
    val crossSkillInsight: String = "",
    val totalOralCount: Int,
    val totalQuizCount: Int,
    val avgQuizDurationSec: Int,
    val accuracyPercent: Int,
    val microInsights: List<String> = emptyList(),
    val targetScoreRoadmaps: List<TargetScoreRoadmap> = emptyList()
)

object WeaknessAndAdaptiveEngine {

    fun analyze(
        oralRecordings: List<OralDrillRecordingEntity>,
        practiceAttempts: List<PracticeAttemptEntity>,
        masteryNodes: List<MasteryNodeEntity>
    ): WeaknessReport {
        val writingIds = setOf("eng_academic_writing", "eng_writing_academic")
        val sortedOralAll = oralRecordings.sortedByDescending { it.createdAtEpoch }
        // Exclude synthetic diagnostic self-rating seeds (empty filePath) from real acoustic DSP averages
        val sortedOral = sortedOralAll.filter { it.filePath.isNotBlank() || !it.id.startsWith("diag_") }
        val sortedAttempts = practiceAttempts.sortedByDescending { it.createdAtEpoch }
        val stemAttempts = sortedAttempts.filter { it.nodeId !in writingIds }
        val writingAttempts = sortedAttempts.filter { it.nodeId in writingIds }

        val oralScores = evaluateOralDimensions(sortedOral)
        val writtenScores = evaluateWrittenDimensions(stemAttempts, writingAttempts)

        // Restrict weakest STEM exam node to MATH/PHYSICS (the pillars PracticeAndPromptGenerator actually serves)
        val examNodes = masteryNodes.filter { it.trackType == "SCHOLARSHIP" && it.pillar in setOf("MATH", "PHYSICS") }
        val attemptsByNode = stemAttempts.groupBy { it.nodeId }

        val rankedWeakNode = examNodes.minByOrNull { node ->
            val atts = attemptsByNode[node.id].orEmpty()
            val weightedAcc = if (atts.isEmpty()) 0.52 else weightedAccuracy(atts)
            val relapsePenalty = if (atts.take(3).any { !it.isCorrect }) 0.22 else 0.0
            val slowPenalty = if (atts.isEmpty()) 0.0 else (atts.map { it.durationSeconds }.average() / 120.0).coerceIn(0.0, 1.0)
            val progress = if (node.targetProblems > 0) (node.completedProblems.toDouble() / node.targetProblems).coerceIn(0.0, 1.0) else 0.0
            (weightedAcc * 0.55) + (progress * 0.45) - (slowPenalty * 0.25) - relapsePenalty
        } ?: examNodes.firstOrNull()

        val weakId = rankedWeakNode?.id ?: "math_b1_algebra"
        val weakTitle = rankedWeakNode?.title ?: "Aljabar & Persamaan"

        // Progressive adaptive scaffolding: ZERO_START -> FOUNDATION -> STANDARD -> OLYMPIC_SPEED
        val recent5 = stemAttempts.take(5)
        val recentAcc = if (recent5.isEmpty()) 0.0 else weightedAccuracy(recent5)
        val recentAvgSec = if (recent5.isEmpty()) 60.0 else recent5.map { it.durationSeconds }.average()
        val difficulty = when {
            stemAttempts.isEmpty() -> "ZERO_START"
            recentAcc < 0.60 || recentAvgSec > 85.0 -> "FOUNDATION"
            recentAcc >= 0.82 && recentAvgSec <= 42.0 && recent5.count { it.isCorrect } >= 4 -> "OLYMPIC_SPEED"
            else -> "STANDARD"
        }

        // Detect recurring mistake & workflow patterns with persistent relapse tracking
        val patterns = mutableListOf<String>()

        if (sortedOral.isNotEmpty()) {
            val pauseRatio = sortedOral.count { it.pausesOver5Sec > 0 }.toDouble() / sortedOral.size
            if (pauseRatio >= 0.30 || sortedOral.take(2).any { it.pausesOver5Sec > 0 }) {
                patterns.add("Sering terhenti >5 detik (${sortedOral.count { it.pausesOver5Sec > 0 }}/${sortedOral.size} rekaman) sebelum masuk ke langkah inti.")
            }
            val avgPitchVar = sortedOral.map { it.pitchVarianceHz }.filter { it > 0.0 }.average().takeIf { !it.isNaN() } ?: 18.0
            if (avgPitchVar < 12.0) {
                patterns.add("Pola suara cenderung datar/monoton (variasi F0 ${avgPitchVar.toInt()} Hz); penekanan kata kunci matematis masih kurang.")
            }
            val lowStructCount = sortedOral.count { it.structureScore in 1..59 }
            if (lowStructCount >= 2 || (sortedOral.firstOrNull()?.structureScore ?: 80) in 1..55) {
                patterns.add("Struktur lisan terputus ($lowStructCount sesi): pembukaan/kesimpulan melemah di akhir penjelasan.")
            }
        }

        if (sortedAttempts.isNotEmpty()) {
            val signErrors = sortedAttempts.count { it.errorTag == "SALAH_TANDA" }
            if (signErrors >= 2 || (signErrors >= 1 && sortedAttempts.take(3).any { it.errorTag == "SALAH_TANDA" })) {
                patterns.add("Pola salah tanda (+/-) terdeteksi ${signErrors}x. Selalu cek tanda saat memindahkan suku melewati '='.")
            }
            val arithSlips = sortedAttempts.count { it.errorTag in setOf("SELISIH_HITUNG", "FAKTOR_DUA", "TERBALIK_RASIO", "SALAH_DESIMAL_10X") }
            if (arithSlips >= 2) {
                patterns.add("Kesalahan hitung/faktor koefisien/desimal 10x muncul ${arithSlips}x pada langkah akhir.")
            }
            val rushedCount = sortedAttempts.count { it.errorTag == "TERBURU_BURU" }
            if (rushedCount >= 2) {
                patterns.add("Terlalu terburu-buru (<12 detik) lalu salah di $rushedCount soal.")
            }
            val wrongByNode = sortedAttempts.filter { !it.isCorrect }.groupBy { it.topicLabel }
            wrongByNode.entries.filter { it.value.size >= 2 }.forEach { (topic, list) ->
                patterns.add("Kesalahan berulang pada $topic (${list.size}x salah).")
            }
            val slowCount = sortedAttempts.count { it.durationSeconds > 75 }
            if (slowCount >= 2) {
                patterns.add("Kecepatan lambat pada $slowCount soal (>75 detik/soal), tersendat di manipulasi aljabar.")
            }
            val heavyBacktrack = sortedAttempts.count { it.scratchpadErases >= 4 }
            if (heavyBacktrack >= 2) {
                patterns.add("Banyak hapus ulang di Canvas ($heavyBacktrack sesi >=4x hapus): rencana awal belum terstruktur.")
            }
        }

        if (writingAttempts.isNotEmpty()) {
            fun hasWrTag(att: PracticeAttemptEntity, code: String): Boolean =
                att.errorTag == code || att.recognizedWorkflowNote.contains(code)

            val lowComplex = writingAttempts.count { hasWrTag(it, "WR_LOW_COMPLEX_SENTENCE") }
            if (lowComplex >= 1) {
                patterns.add("Writing: kurang memakai complex sentences (${lowComplex}x sesi). Latih klausa 'Although...', 'Whereas...', dan ', which...'.")
            }
            val noContrast = writingAttempts.count { hasWrTag(it, "WR_NO_CONTRAST_LINK") || hasWrTag(it, "WR_COHESION") }
            if (noContrast >= 1) {
                patterns.add("Writing: konektor logika/kontras ('However', 'Consequently') masih kurang di ${noContrast}x sesi.")
            }
            val informalWr = writingAttempts.count { hasWrTag(it, "WR_INFORMAL_REGISTER") || it.scratchpadErases > 0 }
            if (informalWr >= 1) {
                patterns.add("Writing: masih muncul register informal/kontraksi di ${informalWr}x sesi.")
            }
            val repWr = writingAttempts.count { hasWrTag(it, "WR_WORD_REPETITION") }
            if (repWr >= 1) {
                patterns.add("Writing: pengulangan kata terlalu tinggi (${repWr}x sesi). Latih parafrasa sinonim akademik.")
            }
            val paraWr = writingAttempts.count { hasWrTag(it, "WR_PARAGRAPH_STRUCTURE") }
            if (paraWr >= 1) {
                patterns.add("Writing: struktur paragraf / overview-thesis belum utuh di ${paraWr}x sesi.")
            }
            val hedgeWr = writingAttempts.count { hasWrTag(it, "WR_NO_HEDGING") }
            if (hedgeWr >= 1) {
                patterns.add("Writing: kurang hedging akademik ('suggests', 'likely') atau bukti konkret di ${hedgeWr}x sesi.")
            }
            val rhythmWr = writingAttempts.count { hasWrTag(it, "WR_SENTENCE_RHYTHM") }
            if (rhythmWr >= 1) {
                patterns.add("Writing: variasi panjang kalimat monoton/terlalu panjang di ${rhythmWr}x sesi.")
            }
            val mechWr = writingAttempts.count { hasWrTag(it, "WR_MECHANICS") }
            if (mechWr >= 1) {
                patterns.add("Writing: ditemukan koreksi grammar (a/an, SVA, kapitalisasi) di ${mechWr}x sesi.")
            }
        }

        if (patterns.isEmpty()) {
            patterns.add("Belum ada pola kesalahan berulang tercatat. Lakukan minimal 2 latihan soal + canvas dan 2 rekaman Oral Lab agar mesin adaptif memetakan pola belajarmu.")
        }

        val testedDimensions = (oralScores + writtenScores).filter { it.status != "BELUM DIUJI" }
        val lowestDim = testedDimensions.minByOrNull { it.score }
        val bottleneck = when {
            sortedOral.isEmpty() && sortedAttempts.isEmpty() ->
                "Mulai 1 sesi Latihan Soal (+ Canvas) dan 1 rekaman Oral Math."
            lowestDim != null ->
                "Hambatan utama saat ini ada di ${lowestDim.label} (skor ${lowestDim.score}/100): ${lowestDim.finding}"
            else -> "Konsistensi kecepatan dan artikulasi sudah stabil; naikkan level ke soal kecepatan olimpiade."
        }

        val rules = buildCoachingRules(sortedOral, stemAttempts, weakId)
        val adaptiveNote = when (difficulty) {
            "ZERO_START" -> "Tahap Adaptasi Nol: Hint bertahap & kerangka 3 langkah dibuka penuh agar kamu membangun pemahaman tenang pada $weakTitle tanpa macet."
            "FOUNDATION" -> "Tahap Pondasi: Fokus akurasi & langkah bersih di Canvas pada $weakTitle sebelum mempercepat tempo (<45d)."
            "OLYMPIC_SPEED" -> "Tahap Speed Drill: Akurasi & kelancaran sudah kuat; hint dikurangi agar siap ujian seleksi beasiswa."
            else -> "Tahap Standar Seleksi: Mantapkan $weakTitle lalu latih menjelaskan solusinya dalam bahasa Inggris di Speaking Lab."
        }

        val crossSkill = when {
            stemAttempts.isNotEmpty() && sortedOral.isEmpty() ->
                "Kamu sudah melatih soal tulis (${stemAttempts.size}x), tetapi belum merekam penjelasan di Speaking Lab. Coba jelaskan 1 soal yang baru kamu kerjakan memakai bahasa Inggris agar refleks oral exam terbangun."
            sortedOral.isNotEmpty() && writingAttempts.isEmpty() ->
                "Latihan Speaking sudah berjalan (${sortedOral.size} rekaman). Tambahkan 1 sesi Academic Writing (IELTS/Riset) agar struktur argumen lisan dan tulisan saling menguatkan."
            writingAttempts.isNotEmpty() && stemAttempts.isEmpty() ->
                "Academic Writing aktif (${writingAttempts.size} sesi). Imbangi dengan 3 soal pondasi Matematika/Fisika hari ini."
            stemAttempts.isNotEmpty() && sortedOral.isNotEmpty() && writingAttempts.isNotEmpty() ->
                "Sinergi 4 pilar aktif (Math/Fisika + Speaking + Academic Writing). Pertahankan siklus: kerjakan soal -> jelaskan lisan -> rangkum tulisan akademik."
            else ->
                "Mulai perlahan dari tahap Pondasi Nol: 1 soal ber-hint di Canvas, lalu jelaskan langkahnya selama 20 detik di Speaking Lab."
        }

        val overallAcc = if (stemAttempts.isEmpty()) 0 else {
            (weightedAccuracy(stemAttempts) * 100.0).toInt()
        }
        val avgDur = if (stemAttempts.isEmpty()) 0 else stemAttempts.map { it.durationSeconds }.average().toInt()

        // Cross-check micro-insights: Confidence Gap, Hidden Misconceptions, Unseen Zero-Clue Topics, and Written vs Oral contradictions
        val microInsights = buildList {
            val unsureCorrect = sortedAttempts.count { it.errorTag == "RAGU_TAPI_BENAR" || it.recognizedWorkflowNote.contains("QUAD:RAGU_TAPI_BENAR") }
            val hintDependent = sortedAttempts.count { it.errorTag == "BENAR_PAKAI_HINT" || it.recognizedWorkflowNote.contains("HINTS:2") || it.recognizedWorkflowNote.contains("HINTS:3") }
            val hiddenMiscon = sortedAttempts.count { !it.isCorrect && it.recognizedWorkflowNote.contains("QUAD:YAKIN_TAPI_SALAH") }
            val unseenTopics = sortedAttempts
                .filter { it.errorTag in setOf("BELUM_PERNAH", "BELUM_TAHU", "KOSONG") }
                .map { it.topicLabel.substringBefore(":").trim() }
                .distinct()

            if (unsureCorrect >= 1) {
                add("Confidence Gap (Tahu tapi Ga Pede): kamu menjawab BENAR dengan rasa ragu ${unsureCorrect}x. Konsepnya sudah ada, latih 2 soal solo tanpa Hint + jelaskan 15d di Speaking Lab.")
            }
            if (hiddenMiscon >= 1) {
                add("Miskonsepsi Tersembunyi (Yakin tapi Salah): terdeteksi ${hiddenMiscon}x jawaban salah yang kamu kira yakin benar. Prioritas tertinggi untuk dikoreksi ulang.")
            }
            if (hintDependent >= 2) {
                add("Ketergantungan Hint: ${hintDependent}x soal benar masih memakai >=2 Hint. Sebelum naik ke Lv 3 Tricky, uji 2 soal beruntun dengan 0 Hint.")
            }
            if (unseenTopics.isNotEmpty()) {
                add("Materi Belum Pernah Dipelajari / No Clue (${unseenTopics.take(3).joinToString(", ")}): sistem membuka mode Fondasi Nol (konsep dasar + Hint 1-3 penuh).")
            }

            val oralAvgScore = sortedOral.map { if (it.overallScore > 0) it.overallScore else it.structureScore }.filter { it > 0 }.average().takeIf { !it.isNaN() } ?: 0.0
            val writingAvgScore = writingAttempts.map { it.scratchpadStrokes }.filter { it > 0 }.average().takeIf { !it.isNaN() } ?: 0.0

            if (stemAttempts.isNotEmpty() && overallAcc >= 65 && sortedOral.isNotEmpty() && oralAvgScore in 1.0..58.0) {
                add("Cross-Check Tulis vs Lisan: akurasi hitungan tulismu bagus ($overallAcc%), TAPI penjelasan lisan Inggris masih tertahan (${oralAvgScore.toInt()}/100). Pasangkan tiap soal benar dengan rekaman 20 detik.")
            }
            if (sortedOral.isNotEmpty() && oralAvgScore >= 70.0 && writingAttempts.isNotEmpty() && writingAvgScore in 1.0..60.0) {
                add("Cross-Check Speaking vs Writing: lisan sudah cukup mengalir (${oralAvgScore.toInt()}/100), TAPI tulisan akademik masih di ${writingAvgScore.toInt()}/100. Fokuskan complex sentences & register formal.")
            }
            val slowCorrect = stemAttempts.count { it.isCorrect && it.durationSeconds > 55 }
            if (slowCorrect >= 2) {
                add("Benar tapi Kurang Efektif: ${slowCorrect}x jawaban benar namun tempo >55 detik. Latih pola shortcut (Vieta, identitas, substitusi cepat) untuk kejar <45d.")
            }
        }

        // Concrete Target-Score Roadmaps ("mau nilai segini -> harus gini")
        val oralBandEst = sortedOral.firstOrNull()?.estimatedBand?.takeIf { it.isNotBlank() }
            ?: if (sortedOral.isEmpty()) "Belum diuji" else "~${((3.5 + (oralScores.map { it.score }.average() / 100.0) * 4.5) * 2).toInt() / 2.0}"
        val writingAvg = writingAttempts.map { it.scratchpadStrokes }.filter { it > 0 }.average().takeIf { !it.isNaN() }?.toInt() ?: 0
        val writingBandEst = if (writingAvg == 0) "Belum diuji" else "~${((4.0 + (writingAvg / 100.0) * 4.0) * 2).toInt() / 2.0}"
        val debrecenEst = if (stemAttempts.isEmpty()) "Belum diuji" else "$overallAcc% (rata ${avgDur}d/soal)"

        val roadmaps = listOf(
            TargetScoreRoadmap(
                targetName = "Ujian Masuk Matematika (SH Debrecen)",
                currentEstimate = debrecenEst,
                nextMilestone = "Mau >=60% (Lolos Prep Year): tuntaskan Blok 1-3 sampai Lv 2 (Terapan) dengan 0 salah tanda & akurasi >=70%.",
                topTierPrescription = "Mau >75% (Langsung Tahun 1 tanpa Prep): lulus Blok 1-4 sampai Lv 3 Tricky, tempo <=45d/soal, dan jelaskan langkah lisan <5d jeda."
            ),
            TargetScoreRoadmap(
                targetName = "IELTS Speaking & Wawancara Teknis",
                currentEstimate = "Estimasi Band $oralBandEst",
                nextMilestone = "Mau Band 6.5: nol jeda mati >5d, mulai bicara <=3d, dan gunakan minimal 2 frasa transisi ('First... Because... Therefore...').",
                topTierPrescription = "Mau Band 7.0-7.5: variasi intonasi F0 >20 Hz, 0 filler 'hmm/eee' panjang, dan jawab Part 3/Oral STEM tanpa melihat kerangka."
            ),
            TargetScoreRoadmap(
                targetName = "IELTS Academic Writing & Abstrak Riset",
                currentEstimate = "Estimasi Band $writingBandEst",
                nextMilestone = "Mau Band 6.5: penuhi target kata, 0 kontraksi informal, minimal 2 paragraf terstruktur + 2 complex sentences.",
                topTierPrescription = "Mau Band 7.0-7.5: complex sentences >=40%, 3/4 jenis konektor (kontras + sebab-akibat), hedging akademik, dan tanpa pengulangan kata."
            )
        )

        return WeaknessReport(
            weakestNodeId = weakId,
            weakestNodeTitle = weakTitle,
            recommendedDifficulty = difficulty,
            oralDimensions = oralScores,
            writtenDimensions = writtenScores,
            recurringPatterns = patterns,
            rootBottleneck = bottleneck,
            coachingRules = rules,
            adaptiveFocusNote = adaptiveNote,
            crossSkillInsight = crossSkill,
            totalOralCount = sortedOral.size,
            totalQuizCount = sortedAttempts.size,
            avgQuizDurationSec = avgDur,
            accuracyPercent = overallAcc,
            microInsights = microInsights,
            targetScoreRoadmaps = roadmaps
        )
    }

    private fun weightedAccuracy(attemptsNewestFirst: List<PracticeAttemptEntity>): Double {
        if (attemptsNewestFirst.isEmpty()) return 0.5
        var num = 0.0
        var den = 0.0
        attemptsNewestFirst.forEachIndexed { idx, att ->
            val w = exp(-0.18 * idx)
            den += w
            if (att.isCorrect) num += w
        }
        return if (den > 0.0) (num / den) else 0.5
    }

    private fun weightedAverage(valuesNewestFirst: List<Double>, decay: Double = 0.22): Double {
        if (valuesNewestFirst.isEmpty()) return 0.0
        var num = 0.0
        var den = 0.0
        valuesNewestFirst.forEachIndexed { idx, v ->
            val w = exp(-decay * idx)
            num += v * w
            den += w
        }
        return if (den > 0.0) num / den else valuesNewestFirst.first()
    }

    private fun evaluateOralDimensions(recs: List<OralDrillRecordingEntity>): List<DimensionScore> {
        if (recs.isEmpty()) {
            return listOf(
                DimensionScore("intonation", "Intonasi Vocal", 0, "BELUM DIUJI", "Rekam minimal 1 sesi suara untuk ukur variasi pitch F0."),
                DimensionScore("structure", "Struktur Penjelasan", 0, "BELUM DIUJI", "Menganalisis kestabilan Pembuka, Metode, dan Penutup."),
                DimensionScore("fluency", "Kelancaran & Anti-Jeda", 0, "BELUM DIUJI", "Mendeteksi jeda hening >2s dan >5s saat berpikir."),
                DimensionScore("pace", "Tempo Artikulasi Inggris", 0, "BELUM DIUJI", "Mengukur laju suku kata/detik dan rasio suara aktif.")
            )
        }

        // Ignore empty/silent recordings (voicedRatio < 0.05) when computing voiced prosody metrics
        val validVoiceRecs = recs.filter { it.voicedRatio >= 0.05f || it.durationSeconds == 0 }
        val prosodyRecs = if (validVoiceRecs.isNotEmpty()) validVoiceRecs else recs

        val pitchSamples = prosodyRecs.map { it.pitchVarianceHz }.filter { it > 0.0 }
        val avgPitch = if (pitchSamples.isNotEmpty()) weightedAverage(pitchSamples) else 18.0
        val pitchScore = ((avgPitch / 32.0) * 100.0).toInt().coerceIn(25, 98)

        val avgStruct = weightedAverage(prosodyRecs.map { (if (it.structureScore > 0) it.structureScore else 65).toDouble() })
            .toInt().coerceIn(20, 98)

        val avgPause = weightedAverage(recs.map { it.pausesOver5Sec.toDouble() })
        val avgVoiced = weightedAverage(prosodyRecs.map { (if (it.voicedRatio > 0f) it.voicedRatio else 0.55f).toDouble() })
        val fluencyScore = ((avgVoiced * 90.0) - (avgPause * 18.0)).toInt().coerceIn(15, 98)

        val avgSps = weightedAverage(prosodyRecs.map { (if (it.speechRateSps > 0f) it.speechRateSps else 2.5f).toDouble() })
        val paceScore = when {
            avgSps in 2.2..4.1 -> 88
            avgSps in 1.6..2.2 || avgSps in 4.1..4.8 -> 66
            else -> 44
        }

        return listOf(
            DimensionScore(
                key = "intonation",
                label = "Intonasi Vocal",
                score = pitchScore,
                status = scoreTag(pitchScore),
                finding = if (pitchScore < 65) "Nada suara relatif datar (${avgPitch.toInt()} Hz); beri aksen naik pada konjungsi dan hasil."
                else "Dinamika nada baik (${avgPitch.toInt()} Hz), terdengar yakin saat mempresentasikan."
            ),
            DimensionScore(
                key = "structure",
                label = "Struktur Penjelasan",
                score = avgStruct,
                status = scoreTag(avgStruct),
                finding = if (avgStruct < 65) "Distribusi penjelasan awal-isi-kesimpulan belum seimbang; penutup sering melemah."
                else "Alur pembuka, langkah solusi, dan kesimpulan menjaga volume serta keteraturan."
            ),
            DimensionScore(
                key = "fluency",
                label = "Kelancaran & Anti-Jeda",
                score = fluencyScore,
                status = scoreTag(fluencyScore),
                finding = if (fluencyScore < 65) "Banyak jeda sunyi panjang (rata-rata ${"%.1f".format(avgPause)}x >5s). Gunakan frasa pengisi terstruktur."
                else "Arus bicara mengalir tanpa berhenti lama."
            ),
            DimensionScore(
                key = "pace",
                label = "Tempo Artikulasi Inggris",
                score = paceScore,
                status = scoreTag(paceScore),
                finding = "Laju ucap rata-rata ${"%.1f".format(avgSps)} suku kata/dtk (ideal 2.3-4.0 sps)."
            )
        )
    }

    private fun evaluateWrittenDimensions(
        attempts: List<PracticeAttemptEntity>,
        writingAttempts: List<PracticeAttemptEntity> = emptyList()
    ): List<DimensionScore> {
        val writingDim = if (writingAttempts.isEmpty()) {
            DimensionScore("writing", "Academic Writing (IELTS/Riset)", 0, "BELUM DIUJI", "Latih 1 paragraf IELTS atau Abstract Riset di tab Writing.")
        } else {
            // scratchpadStrokes stores 0..100 overall writing score for writing attempts
            val avgWriting = weightedAverage(writingAttempts.map { it.scratchpadStrokes.coerceIn(25, 98).toDouble() })
                .toInt().coerceIn(20, 98)
            DimensionScore(
                key = "writing",
                label = "Academic Writing (IELTS/Riset)",
                score = avgWriting,
                status = scoreTag(avgWriting),
                finding = if (avgWriting < 68) "Skor struktur & kohesi akademik $avgWriting/100 (${writingAttempts.size} sesi). Perkuat konektor kontras dan diksi akademik."
                else "Struktur tulisan akademik mantap di $avgWriting/100 (${writingAttempts.size} sesi)."
            )
        }

        if (attempts.isEmpty()) {
            return listOf(
                DimensionScore("accuracy", "Ketepatan Problem Solving", 0, "BELUM DIUJI", "Kerjakan minimal 2 latihan soal (boleh pakai Hint bertahap) untuk diagnosa akurat."),
                DimensionScore("speed", "Kecepatan Pengerjaan", 0, "BELUM DIUJI", "Target seleksi tulis: <45 detik per soal inti."),
                DimensionScore("workflow", "Efisiensi Canvas", 0, "BELUM DIUJI", "Gunakan Canvas agar langkah pengerjaan terdeteksi."),
                writingDim
            )
        }
        val acc = (weightedAccuracy(attempts) * 100.0).toInt().coerceIn(10, 100)
        val avgSec = weightedAverage(attempts.map { it.durationSeconds.toDouble() })
        val speedScore = (100 - ((avgSec - 25.0).coerceAtLeast(0.0) * 0.9)).toInt().coerceIn(20, 98)

        val withCanvas = attempts.filter { it.scratchpadStrokes > 0 }
        val workflowDim = if (withCanvas.isEmpty()) {
            DimensionScore(
                key = "workflow",
                label = "Efisiensi Canvas",
                score = 0,
                status = "BELUM DIUJI",
                finding = "Aktifkan Canvas saat mengerjakan soal agar langkah pengerjaan tercatat."
            )
        } else {
            val avgErases = weightedAverage(withCanvas.map { it.scratchpadErases.toDouble() })
            val wfScore = (92 - (avgErases * 11.0)).toInt().coerceIn(25, 96)
            DimensionScore(
                key = "workflow",
                label = "Efisiensi Canvas",
                score = wfScore,
                status = scoreTag(wfScore),
                finding = "Terdeteksi ${withCanvas.size} sesi coretan dengan rata-rata ${"%.1f".format(avgErases)}x hapus ulang."
            )
        }

        val trendSuffix = if (attempts.size >= 4) {
            val recentAcc = attempts.take(2).count { it.isCorrect } / 2.0
            val olderAcc = attempts.drop(2).take(3).let { o -> o.count { it.isCorrect }.toDouble() / o.size }
            when {
                recentAcc - olderAcc >= 0.25 -> " (Tren membaik di sesi terbaru)."
                olderAcc - recentAcc >= 0.25 -> " (Tren menurun di 2 sesi terbaru)."
                else -> ""
            }
        } else ""

        return listOf(
            DimensionScore(
                key = "accuracy",
                label = "Ketepatan Problem Solving",
                score = acc,
                status = scoreTag(acc),
                finding = if (acc < 70) "Akurasi berbobot masih $acc%. Periksa kembali substitusi tanda minus dan syarat batas.$trendSuffix"
                else "Akurasi stabil di $acc% pada soal-soal terkini.$trendSuffix"
            ),
            DimensionScore(
                key = "speed",
                label = "Kecepatan Pengerjaan",
                score = speedScore,
                status = scoreTag(speedScore),
                finding = if (avgSec > 55.0) "Rata-rata terkini ${avgSec.toInt()} detik/soal (target <45 dtk). Latih eliminasi langsung tanpa menulis berulang."
                else "Kecepatan bagus (${avgSec.toInt()} detik/soal)."
            ),
            workflowDim,
            writingDim
        )
    }

    private fun buildCoachingRules(
        oral: List<OralDrillRecordingEntity>,
        attempts: List<PracticeAttemptEntity>,
        weakNodeId: String
    ): List<String> {
        val rules = mutableListOf<String>()
        if (oral.any { it.pausesOver5Sec > 0 }) {
            rules.add("Jangan berhenti diam saat berpikir di wawancara/oral test: biasakan ucapkan jembatan kalimat seperti 'Let me organize the constraint before isolating x' sambil membaca ulang angka.")
        }
        if (oral.any { it.pitchVarianceHz in 1.0..14.0 }) {
            rules.add("Tekankan naik turun intonasi di tiga titik: (1) saat menyebut topik metode, (2) saat transisi 'Because / Applying', dan (3) saat menyebut nilai akhir.")
        }
        if (oral.any { it.structureScore in 1..60 }) {
            rules.add("Jangan memotong jawaban mendadak: wajib akhiri rekaman dengan 1 kalimat verifikasi ('Therefore, substituting back confirms the solution holds').")
        }
        if (attempts.any { it.durationSeconds > 65 }) {
            rules.add("Tulis sistem persamaan secara vertikal sejajar dan coret variabel langsung daripada mensubstitusi panjang; targetkan 1 baris = 1 transformasi.")
        }
        if (attempts.any { it.scratchpadErases >= 4 }) {
            rules.add("Jangan langsung menghitung di kepala sebelum menuliskan kondisi diketahui; 5 detik perencanaan aljabar di baris 1 menghindari hapus ulang berkali-kali.")
        }
        if (rules.isEmpty()) {
            val hint = when {
                weakNodeId.contains("calculus") -> "Biasakan mengecek aturan pangkat dan rantai secara terpisah sebelum mengevaluasi batas integral."
                weakNodeId.contains("trig") -> "Gambar segitiga siku-siku di pojok Canvas setiap kali muncul sudut istimewa."
                else -> "Tulis 1 persamaan per baris di Canvas (target <=45d) lalu rekam penjelasan."
            }
            rules.add(hint)
        }
        return rules.take(4)
    }

    private fun scoreTag(score: Int): String = when {
        score >= 78 -> "KUAT"
        score >= 55 -> "BERKEMBANG"
        else -> "PRIORITAS LATIHAN"
    }
}
