package com.lockin.app.domain

import kotlin.math.roundToInt
import kotlin.math.sqrt

data class WritingPrompt(
    val id: String,
    val track: String, // "IELTS_TASK2", "IELTS_TASK1", "RESEARCH"
    val label: String,
    val prompt: String,
    val targetWords: Int,
    val starterWords: Int,
    val topicKeywords: List<String>,
    val structureSlots: List<String>,
    val phraseBank: List<String>,
    val modelOpening: String
)

data class WritingSubSkillDiagnosis(
    val code: String,          // e.g. WR_COMPLEX_SENTENCES
    val title: String,         // e.g. "Complex Sentences & Klausa"
    val status: String,        // "KURANG", "CUKUP", "KUAT"
    val metricLabel: String,   // e.g. "1/5 kalimat (20%)"
    val diagnosis: String,     // Exact problem or strength observed in the user's text
    val howToFix: String       // Concrete rewrite / before -> after coaching
)

data class AcademicWritingEvaluation(
    val wordCount: Int,
    val sentenceCount: Int,
    val paragraphCount: Int,
    val taskScore: Int,
    val cohesionScore: Int,
    val lexicalScore: Int,
    val grammarScore: Int,
    val overallScore: Int,
    val estimatedBand: Double,
    val complexSentenceRatio: Double = 0.0,
    val repeatedWords: List<String> = emptyList(),
    val connectorsUsed: List<String>,
    val academicTermsUsed: List<String>,
    val informalFlags: List<String>,
    val subSkills: List<WritingSubSkillDiagnosis> = emptyList(),
    val primaryWeaknessTag: String = "",
    val strengths: List<String>,
    val revisionActions: List<String>,
    val passedTarget: Boolean
)

/**
 * Deterministic, offline IELTS Academic Writing & Research Writing evaluator.
 * Produces 4 IELTS band scores PLUS an 8-factor granular diagnostic breakdown:
 * 1) Complex Sentences & Subordination
 * 2) Sentence Rhythm & Length Variety
 * 3) Paragraph & Thesis/Conclusion Architecture
 * 4) Logical Connector Axes (Contrast, Cause, Addition, Example)
 * 5) Lexical Diversity & Exact Over-Repeated Word Detection
 * 6) Academic Register & Formality
 * 7) Evidence, Specificity & Academic Hedging
 * 8) Mechanics & Capitalization/Punctuation
 */
object AcademicWritingEvaluator {

    private val contrastLinks = listOf(
        "however", "although", "whereas", "nevertheless", "nonetheless",
        "in contrast", "on the other hand", "despite", "conversely", "while"
    )
    private val causeLinks = listOf(
        "therefore", "consequently", "as a result", "thus", "hence",
        "due to", "because", "leads to", "results in"
    )
    private val additionLinks = listOf(
        "furthermore", "moreover", "in addition", "additionally",
        "firstly", "secondly", "finally", "subsequently"
    )
    private val exampleLinks = listOf(
        "for example", "for instance", "specifically", "such as",
        "notably", "in particular", "demonstrates", "indicates"
    )

    private val hedgingTerms = listOf(
        "may", "might", "could", "likely", "tends to", "suggests", "suggest",
        "indicates", "indicate", "appears", "generally", "often", "potentially", "largely"
    )

    private val absoluteOverclaims = listOf(
        "always", "never", "everyone", "all people", "100%", "definitely prove", "impossible"
    )

    private val thesisConclusionMarkers = listOf(
        "i believe", "i argue", "this essay", "this project", "we propose",
        "overall", "in conclusion", "to conclude", "ultimately", "in summary", "therefore"
    )

    private val stopWords = setOf(
        "the", "and", "for", "that", "this", "with", "from", "are", "was", "were", "have",
        "has", "had", "not", "but", "can", "will", "into", "their", "they", "them", "its",
        "than", "then", "also", "more", "most", "very", "only", "when", "what", "which",
        "while", "where", "there", "these", "those", "about", "over", "under", "between",
        "through", "such", "many", "much", "some", "been", "being", "should", "would", "could"
    )

    private val academicVocab = setOf(
        "analyze", "analysis", "approach", "architecture", "assess", "autonomous", "autonomy",
        "calibration", "challenge", "compare", "component", "conclude", "constraint", "contribute",
        "correlation", "criteria", "critical", "data", "demonstrate", "derive", "design",
        "determine", "distribution", "drift", "efficiency", "empirical", "enable", "enhance",
        "environment", "error", "estimate", "evaluate", "evidence", "factor", "feedback",
        "framework", "fundamental", "fusion", "hypothesis", "identify", "impact", "implement",
        "implementation", "improve", "indicate", "infrastructure", "integrate", "latency",
        "limitation", "maintain", "mechanism", "method", "methodology", "metric", "mitigate",
        "model", "navigation", "objective", "observe", "optimal", "optimize", "parameter",
        "perception", "performance", "precision", "primary", "principle", "process", "propose",
        "reliable", "reliability", "require", "research", "result", "robust", "scale", "sensor",
        "significant", "significantly", "simulation", "stability", "strategy", "structure",
        "substantial", "suggest", "system", "systematic", "technique", "technology", "trend",
        "validate", "validation", "variable", "variance", "verify", "vision"
    )

    private val informalPatterns = listOf(
        "don't" to "Ganti kontraksi 'don't' -> 'do not'",
        "can't" to "Ganti kontraksi 'can't' -> 'cannot'",
        "won't" to "Ganti kontraksi 'won't' -> 'will not'",
        "isn't" to "Ganti kontraksi 'isn't' -> 'is not'",
        "it's" to "Ganti kontraksi 'it's' -> 'it is'",
        "gonna" to "Hindari slang 'gonna' -> 'likely to / going to'",
        "wanna" to "Hindari slang 'wanna' -> 'aim to / intend to'",
        "a lot of" to "Ganti 'a lot of' -> 'numerous / substantial / a significant number of'",
        "stuff" to "Ganti 'stuff' -> istilah spesifik ('components / factors')",
        "very good" to "Ganti 'very good' -> 'effective / robust / beneficial'",
        "very bad" to "Ganti 'very bad' -> 'detrimental / severe / ineffective'",
        "big problem" to "Ganti 'big problem' -> 'major challenge / critical limitation'"
    )

    private val subordinateMarkers = setOf(
        "which", "although", "whereas", "while", "because", "since",
        "unless", "whereby", "whose", "whenever", "that", "if", "even"
    )

    val promptBank: List<WritingPrompt> = listOf(
        WritingPrompt(
            id = "wr_ielts2_1",
            track = "IELTS_TASK2",
            label = "IELTS Task 2 · Autonomy & Society",
            prompt = "Autonomous systems and robotics are increasingly replacing repetitive human labor. Do the advantages of this development outweigh the disadvantages?",
            targetWords = 250,
            starterWords = 110,
            topicKeywords = listOf("autonomous", "robot", "labor", "work", "advantage", "disadvantage", "safety", "economy", "automation"),
            structureSlots = listOf(
                "1. Intro: Paraphrase topik + nyatakan posisi jelas (thesis).",
                "2. Body 1 (Keuntungan): Klaim utama -> mekanisme -> contoh nyata (presisi/keselamatan).",
                "3. Body 2 (Tantangan + Kontras): Akui risiko (transisi kerja) -> jelaskan mitigasi/reskilling.",
                "4. Conclusion: Ringkas argumen inti tanpa menambah ide baru."
            ),
            phraseBank = listOf(
                "While automation raises valid concerns regarding...",
                "A primary advantage of autonomous systems is that...",
                "Consequently, industries can achieve higher precision...",
                "In contrast, critics argue that...",
                "To conclude, although challenges remain, the benefits outweigh..."
            ),
            modelOpening = "The rapid deployment of autonomous robotics across manufacturing and logistics has transformed modern labor. Although this transition creates short-term employment disruption, I believe its long-term gains in safety and precision clearly outweigh the drawbacks."
        ),
        WritingPrompt(
            id = "wr_ielts2_2",
            track = "IELTS_TASK2",
            label = "IELTS Task 2 · STEM Funding",
            prompt = "Some people believe governments should prioritize funding practical engineering and technology research over pure theoretical science. Discuss both views and give your own opinion.",
            targetWords = 250,
            starterWords = 110,
            topicKeywords = listOf("government", "funding", "engineering", "technology", "science", "theoretical", "research", "practical", "innovation"),
            structureSlots = listOf(
                "1. Intro: Konteks perdebatan + nyatakan pendapat seimbangmu.",
                "2. Body 1 (Applied Engineering): Dampak cepat ke industri, kesehatan, infrastruktur.",
                "3. Body 2 (Pure Science): Fondasi matematika/fisika melahirkan teknologi masa depan.",
                "4. Conclusion: Mengapa pendanaan berimbang paling berkelanjutan."
            ),
            phraseBank = listOf(
                "Proponents of applied research contend that...",
                "Nevertheless, theoretical breakthroughs often serve as...",
                "For instance, modern computer vision relies directly on...",
                "Therefore, an optimal allocation requires..."
            ),
            modelOpening = "Public research budgets are always finite, prompting debate over whether applied engineering or foundational science deserves greater investment. While practical engineering yields immediate societal value, neglecting pure theory undermines future innovation."
        ),
        WritingPrompt(
            id = "wr_ielts1_1",
            track = "IELTS_TASK1",
            label = "IELTS Task 1 · Sensor Drift Data",
            prompt = "Summarize the key trends from an experiment comparing position error over 60 seconds: Standalone IMU error rose sharply from 0.2m at 10s to 8.4m at 60s, while IMU + Camera Kalman Fusion stayed stable between 0.15m and 0.42m.",
            targetWords = 150,
            starterWords = 85,
            topicKeywords = listOf("error", "imu", "camera", "fusion", "kalman", "second", "stable", "increase", "rose", "drift"),
            structureSlots = listOf(
                "1. Paraphrase: Jelaskan apa yang dibandingkan data (dua metode estimasi posisi selama 60 detik).",
                "2. Overview (Wajib IELTS Band 7): Sorot tren paling mencolok tanpa detail angka dulu.",
                "3. Detail 1: Angka IMU tunggal (0.2m -> 8.4m, akumulasi drift).",
                "4. Detail 2: Perbandingan kontras dengan Sensor Fusion (tetap 0.15m sampai 0.42m)."
            ),
            phraseBank = listOf(
                "The dataset compares the localization accuracy of...",
                "Overall, it is evident that standalone IMU suffers from...",
                "In stark contrast, the fused system remained consistently below...",
                "Over the 60-second interval, the gap widened significantly..."
            ),
            modelOpening = "The data illustrates the localization error of two navigation approaches measured across a 60-second trial. Overall, whereas standalone IMU drift escalated dramatically over time, combining IMU measurements with camera fusion maintained stable accuracy."
        ),
        WritingPrompt(
            id = "wr_research_1",
            track = "RESEARCH",
            label = "Research Abstract · Perception & Control",
            prompt = "Write a concise academic research abstract (Problem -> Method -> Expected Result) for a student project building a low-cost autonomous mobile robot using IMU + Camera sensor fusion and a PID controller.",
            targetWords = 130,
            starterWords = 80,
            topicKeywords = listOf("robot", "imu", "camera", "sensor", "fusion", "pid", "control", "drift", "navigation", "accuracy"),
            structureSlots = listOf(
                "1. Problem: Mengapa robot murah gagal navigasi akurat (drift IMU / noise visual).",
                "2. Method: Bagaimana Kalman/Complementary filter + kontrol PID menyelesaikannya.",
                "3. Evaluation: Metrik yang diuji (RMSE posisi, waktu konvergensi, stabilitas).",
                "4. Contribution: Dampak praktis pada platform edukasi/drone otonom terjangkau."
            ),
            phraseBank = listOf(
                "Accurate state estimation remains a critical challenge for...",
                "To address this limitation, we propose a lightweight...",
                "Experimental evaluation in simulation demonstrates that...",
                "These findings suggest that reliable autonomy is achievable..."
            ),
            modelOpening = "Reliable state estimation on low-cost mobile robots is frequently degraded by gyroscope drift and noisy visual features. To mitigate this limitation, this project integrates IMU measurements with monocular camera odometry through a lightweight complementary filter coupled with a tuned PID trajectory controller."
        ),
        WritingPrompt(
            id = "wr_research_2",
            track = "RESEARCH",
            label = "Motivation Statement · Scholarship Fit",
            prompt = "Write one focused academic motivation paragraph explaining why you want to study Perception & Autonomy Engineering abroad and how your math/physics foundation connects to real-world robotics.",
            targetWords = 140,
            starterWords = 85,
            topicKeywords = listOf("perception", "autonomy", "engineering", "robotics", "math", "physics", "control", "vision", "study", "research"),
            structureSlots = listOf(
                "1. Hook Akademik: Masalah teknis nyata yang menarik minatmu (bukan klise sejak kecil).",
                "2. Bukti Fondasi: Hubungkan Matematika/Fisika/proyek nyata yang sedang dibangun.",
                "3. Kecocokan Kurikulum: Mengapa program CS/EE/Robotics tujuan jadi jembatan paling pas.",
                "4. Tujuan Jelas: Kontribusi riset/R&D setelah lulus."
            ),
            phraseBank = listOf(
                "My interest in Perception and Autonomy stems from...",
                "Through building embedded control and computer vision prototypes, I observed that...",
                "This curriculum directly aligns with my goal to...",
                "Ultimately, I aim to apply rigorous control theory to..."
            ),
            modelOpening = "My motivation to pursue Perception and Autonomy Engineering stems from a concrete engineering challenge: enabling resource-constrained machines to interpret noisy physical environments reliably. Strengthening my foundation in calculus, linear algebra, and classical mechanics has shown me how mathematical models directly govern robotic stability."
        )
    )

    fun promptsForTrack(track: String): List<WritingPrompt> =
        promptBank.filter { it.track == track }.ifEmpty { promptBank }

    fun evaluate(
        prompt: WritingPrompt,
        rawText: String,
        isZeroStart: Boolean = false
    ): AcademicWritingEvaluation {
        val trimmed = rawText.trim()
        if (trimmed.isBlank()) {
            return AcademicWritingEvaluation(
                wordCount = 0,
                sentenceCount = 0,
                paragraphCount = 0,
                taskScore = 0,
                cohesionScore = 0,
                lexicalScore = 0,
                grammarScore = 0,
                overallScore = 0,
                estimatedBand = 0.0,
                connectorsUsed = emptyList(),
                academicTermsUsed = emptyList(),
                informalFlags = emptyList(),
                strengths = emptyList(),
                revisionActions = listOf("Mulai dengan 1 kalimat pembuka memakai kerangka struktur di atas, lalu tambahkan 1 alasan dan 1 contoh."),
                passedTarget = false
            )
        }

        val paragraphs = trimmed.split(Regex("\\n\\s*\\n+")).map { it.trim() }.filter { it.isNotBlank() }
        val paragraphCount = paragraphs.size.coerceAtLeast(1)

        val rawSentences = trimmed.split(Regex("[.!?]+")).map { it.trim() }.filter { it.isNotBlank() }
        val sentenceCount = rawSentences.size.coerceAtLeast(1)

        val wordTokens = Regex("[a-zA-Z0-9']+").findAll(trimmed.lowercase()).map { it.value }.toList()
        val wordCount = wordTokens.size
        val lower = trimmed.lowercase()

        val effectiveTarget = if (isZeroStart) prompt.starterWords else prompt.targetWords

        // Sentence-level analysis (Complex Sentences, Rhythm, Mechanics)
        val sentLengths = rawSentences.map { s -> Regex("[a-zA-Z0-9']+").findAll(s).count() }.filter { it > 0 }
        val avgSentLen = if (sentLengths.isEmpty()) 0.0 else sentLengths.average()
        val sentStd = if (sentLengths.size < 2) 0.0 else {
            val v = sentLengths.map { (it - avgSentLen) * (it - avgSentLen) }.average()
            sqrt(v)
        }
        val complexSentences = rawSentences.count { sent ->
            val toks = Regex("[a-zA-Z']+").findAll(sent.lowercase()).map { it.value }.toList()
            toks.size >= 10 && toks.any { it in subordinateMarkers }
        }
        val complexRatio = complexSentences.toDouble() / sentenceCount.toDouble()
        val runOnCount = sentLengths.count { it > 38 }
        val shortChoppyCount = sentLengths.count { it < 9 }
        val uncapitalizedStarts = rawSentences.count { s ->
            val firstLetter = s.firstOrNull { it.isLetter() }
            firstLetter != null && firstLetter.isLowerCase()
        }

        // Connector axes
        val usedContrast = contrastLinks.filter { containsPhrase(lower, it) }
        val usedCause = causeLinks.filter { containsPhrase(lower, it) }
        val usedAddition = additionLinks.filter { containsPhrase(lower, it) }
        val usedExample = exampleLinks.filter { containsPhrase(lower, it) }
        val allConnectors = (usedContrast + usedCause + usedAddition + usedExample).distinct()
        val categoriesCovered = listOf(usedContrast, usedCause, usedAddition, usedExample).count { it.isNotEmpty() }

        // Lexical variety + exact over-repeated content words
        val contentWords = wordTokens.filter { it.length >= 4 && it !in stopWords && !it.all(Char::isDigit) }
        val uniqueContent = contentWords.toSet()
        val ttr = if (contentWords.isEmpty()) 0.0 else uniqueContent.size.toDouble() / contentWords.size.toDouble()
        val freqMap = contentWords.groupingBy { it }.eachCount()
        val repeatedWords = freqMap.entries
            .filter { it.value >= 4 || (wordCount >= 60 && it.value.toDouble() / contentWords.size.coerceAtLeast(1) > 0.09 && it.value >= 3) }
            .sortedByDescending { it.value }
            .take(3)
            .map { "${it.key} (${it.value}x)" }

        val awlHits = academicVocab.filter { term -> Regex("\\b${Regex.escape(term)}\\w*\\b").containsMatchIn(lower) }
        val informalHits = informalPatterns.filter { (pat, _) -> containsPhrase(lower, pat) }
        val hedgingHits = hedgingTerms.filter { containsPhrase(lower, it) }
        val overclaimHits = absoluteOverclaims.filter { containsPhrase(lower, it) }
        val hasNumericOrConcreteExample = Regex("\\b\\d+(?:\\.\\d+)?%?\\b").containsMatchIn(lower) || usedExample.isNotEmpty()
        val hasThesisOrSummary = thesisConclusionMarkers.any { containsPhrase(lower, it) }

        // 4 Core IELTS Band Scores (0-100)
        val lengthRatio = (wordCount.toDouble() / effectiveTarget.coerceAtLeast(50)).coerceIn(0.0, 1.15)
        val topicHits = prompt.topicKeywords.count { kw -> lower.contains(kw.lowercase()) }
        val topicRatio = (topicHits.toDouble() / 4.0).coerceIn(0.0, 1.0)
        val minParas = if (prompt.track == "IELTS_TASK2" && !isZeroStart) 3 else 2
        val paraBonus = if (paragraphCount >= minParas) 1.0 else if (paragraphCount == 1 && wordCount >= 90) 0.55 else 0.75
        val taskScore = ((minOf(lengthRatio, 1.0) * 48.0) + (topicRatio * 30.0) + (paraBonus * 14.0) + (if (hasThesisOrSummary) 8.0 else 0.0))
            .roundToInt().coerceIn(15, 98)

        val cohesionRaw = 28.0 + (allConnectors.size.coerceAtMost(7) * 7.0) + (categoriesCovered * 8.0) +
            (if (paragraphCount >= 2) 6.0 else -8.0)
        val cohesionScore = cohesionRaw.roundToInt().coerceIn(20, 96)

        val ttrScore = ((ttr - 0.35) / 0.35).coerceIn(0.0, 1.0) * 30.0
        val awlScore = (awlHits.size.coerceAtMost(10) / 10.0) * 44.0
        val lexPenalty = (informalHits.size * 8.0) + (repeatedWords.size * 5.0)
        val lexicalScore = (24.0 + ttrScore + awlScore - lexPenalty).roundToInt().coerceIn(20, 96)

        val lenSweetScore = when {
            avgSentLen in 13.0..24.0 -> 30.0
            avgSentLen in 10.0..13.0 || avgSentLen in 24.0..30.0 -> 22.0
            else -> 12.0
        }
        val complexScore = (complexRatio / 0.55).coerceIn(0.0, 1.0) * 36.0
        val varietyScore = (sentStd / 6.0).coerceIn(0.0, 1.0) * 20.0
        val mechPenalty = (runOnCount * 8.0) + (uncapitalizedStarts * 4.0)
        val grammarScore = (14.0 + lenSweetScore + complexScore + varietyScore - mechPenalty)
            .roundToInt().coerceIn(20, 96)

        val overall = ((taskScore + cohesionScore + lexicalScore + grammarScore) / 4.0).roundToInt()
        val rawBand = 3.5 + (overall / 100.0) * 4.5
        val estimatedBand = ((rawBand * 2.0).roundToInt() / 2.0).coerceIn(4.0, 8.0)

        // Build 8-Factor Granular Sub-Skill Diagnostics (every gap visible + concrete Before -> After fix)
        val subSkills = buildList {
            // 1. Complex Sentences
            val complexPct = (complexRatio * 100).roundToInt()
            add(
                WritingSubSkillDiagnosis(
                    code = "WR_LOW_COMPLEX_SENTENCE",
                    title = "Complex Sentences & Klausa",
                    status = when {
                        complexPct >= 50 -> "KUAT"
                        complexPct >= 25 -> "CUKUP"
                        else -> "KURANG"
                    },
                    metricLabel = "$complexSentences/$sentenceCount kalimat ($complexPct%)",
                    diagnosis = if (complexPct < 45) {
                        "Kalimat kompleks masih rendah ($complexPct%, target IELTS Band 7 minimal >=50%). Terlalu banyak kalimat tunggal sederhana."
                    } else {
                        "Proporsi kalimat majemuk bertingkat sudah baik ($complexPct%) dengan klausa subordinatif."
                    },
                    howToFix = "Gabungkan 2 kalimat pendek memakai 'Although...', 'Whereas...', atau ', which...'. Contoh: 'IMU drifts. Camera helps.' -> 'Although an IMU drifts over time, integrating camera features corrects the error.'"
                )
            )

            // 2. Sentence Rhythm & Variety
            add(
                WritingSubSkillDiagnosis(
                    code = "WR_SENTENCE_RHYTHM",
                    title = "Ritme & Variasi Panjang Kalimat",
                    status = when {
                        avgSentLen in 13.0..24.0 && runOnCount == 0 && (sentenceCount < 3 || sentStd >= 3.0) -> "KUAT"
                        runOnCount > 0 || avgSentLen < 9.5 || avgSentLen > 30.0 -> "KURANG"
                        else -> "CUKUP"
                    },
                    metricLabel = "Rata ${avgSentLen.roundToInt()} kata/kalimat",
                    diagnosis = when {
                        runOnCount > 0 -> "Ada $runOnCount kalimat terlalu panjang (>38 kata) yang berisiko membingungkan pembaca."
                        avgSentLen < 10.0 -> "Kalimat terlalu pendek & terpotong-potong ($shortChoppyCount kalimat <9 kata)."
                        sentenceCount >= 3 && sentStd < 2.5 -> "Panjang semua kalimat terlalu seragam sehingga ritme terasa monoton."
                        else -> "Ritme kalimat seimbang antara kalimat topik ringkas dan kalimat penjelasan."
                    },
                    howToFix = "Pola ideal: mulai paragraf dengan kalimat klaim 10-14 kata, lalu ikuti kalimat mekanisme 18-24 kata."
                )
            )

            // 3. Cohesion & Missing Connector Axes
            val missingAxes = buildList {
                if (usedContrast.isEmpty()) add("Kontras (However / Although / Whereas)")
                if (usedCause.isEmpty()) add("Sebab-Akibat (Therefore / Consequently)")
                if (usedExample.isEmpty()) add("Bukti/Contoh (For instance / Specifically)")
            }
            add(
                WritingSubSkillDiagnosis(
                    code = if (usedContrast.isEmpty()) "WR_NO_CONTRAST_LINK" else "WR_COHESION",
                    title = "Kohesi & Konektor Logika",
                    status = when {
                        categoriesCovered >= 3 -> "KUAT"
                        categoriesCovered == 2 -> "CUKUP"
                        else -> "KURANG"
                    },
                    metricLabel = "$categoriesCovered/4 jenis konektor",
                    diagnosis = if (missingAxes.isNotEmpty()) {
                        "Belum memakai konektor: ${missingAxes.joinToString(", ")}."
                    } else {
                        "Alur antar-kalimat terhubung jelas (${allConnectors.take(4).joinToString()})."
                    },
                    howToFix = "Sisipkan minimal 1 kontras ('However, ...') dan 1 konsekuensi ('Consequently, ...') agar argumen terasa 2 sisi."
                )
            )

            // 4. Lexical Diversity & Repetition
            add(
                WritingSubSkillDiagnosis(
                    code = "WR_WORD_REPETITION",
                    title = "Variasi Kosakata & Pengulangan",
                    status = when {
                        repeatedWords.isEmpty() && awlHits.size >= 4 -> "KUAT"
                        repeatedWords.isNotEmpty() || awlHits.size < 2 -> "KURANG"
                        else -> "CUKUP"
                    },
                    metricLabel = "${awlHits.size} istilah akademik · TTR ${(ttr * 100).roundToInt()}%",
                    diagnosis = when {
                        repeatedWords.isNotEmpty() -> "Kata diulang terlalu sering: ${repeatedWords.joinToString(", ")}. Mengurangi skor Lexical Resource."
                        awlHits.size < 3 -> "Kosakata akademik/STEM masih minim (${awlHits.size} kata)."
                        else -> "Kosakata presisi tinggi (${awlHits.take(4).joinToString()}) tanpa pengulangan mengganggu."
                    },
                    howToFix = "Gunakan sinonim/parafrasa (mis. 'robot' -> 'autonomous platform / robotic system'; 'error' -> 'deviation / drift')."
                )
            )

            // 5. Academic Register & Formality
            add(
                WritingSubSkillDiagnosis(
                    code = "WR_INFORMAL_REGISTER",
                    title = "Register Akademik & Formalitas",
                    status = if (informalHits.isEmpty()) "KUAT" else "KURANG",
                    metricLabel = if (informalHits.isEmpty()) "Formal penuh" else "${informalHits.size} frasa informal",
                    diagnosis = if (informalHits.isNotEmpty()) {
                        "Terdeteksi gaya percakapan non-akademik: ${informalHits.joinToString { "'${it.first}'" }}."
                    } else {
                        "Nada tulisan formal, bersih dari kontraksi dan slang."
                    },
                    howToFix = if (informalHits.isNotEmpty()) informalHits.first().second
                    else "Pertahankan gaya bebas kontraksi ('do not', 'cannot') dan istilah teknis presisi."
                )
            )

            // 6. Paragraph & Thesis Architecture
            add(
                WritingSubSkillDiagnosis(
                    code = "WR_PARAGRAPH_STRUCTURE",
                    title = "Arsitektur Paragraf & Thesis",
                    status = when {
                        paragraphCount >= minParas && hasThesisOrSummary -> "KUAT"
                        paragraphCount < minParas || !hasThesisOrSummary -> "KURANG"
                        else -> "CUKUP"
                    },
                    metricLabel = "$paragraphCount paragraf · $wordCount/$effectiveTarget kata",
                    diagnosis = when {
                        wordCount < effectiveTarget -> "Panjang tulisan baru $wordCount kata (target $effectiveTarget kata) dan $paragraphCount paragraf."
                        paragraphCount < minParas -> "Semua ide masih menumpuk di $paragraphCount paragraf (target minimal $minParas paragraf)."
                        !hasThesisOrSummary -> "Belum tampak kalimat posisi/overview atau penutup tegas ('Overall', 'I argue', 'Therefore')."
                        else -> "Pembagian paragraf dan penanda argumen utama terstruktur rapi."
                    },
                    howToFix = "Pisahkan 1 ide utama per paragraf dengan baris kosong, dan akhiri dengan 1 kalimat sintesis ('To conclude, ...')."
                )
            )

            // 7. Evidence & Academic Hedging
            add(
                WritingSubSkillDiagnosis(
                    code = "WR_NO_HEDGING",
                    title = "Bukti Konkret & Hedging Akademik",
                    status = when {
                        hasNumericOrConcreteExample && hedgingHits.isNotEmpty() && overclaimHits.isEmpty() -> "KUAT"
                        overclaimHits.isNotEmpty() || (!hasNumericOrConcreteExample && hedgingHits.isEmpty()) -> "KURANG"
                        else -> "CUKUP"
                    },
                    metricLabel = "${hedgingHits.size} hedging · ${if (hasNumericOrConcreteExample) "ada bukti" else "tanpa contoh"}",
                    diagnosis = when {
                        overclaimHits.isNotEmpty() -> "Ada klaim mutlak berlebihan (${overclaimHits.joinToString()}) yang dihindari dalam tulisan ilmiah/IELTS."
                        hedgingHits.isEmpty() -> "Belum memakai bahasa kehati-hatian akademik (hedging) seperti 'suggests', 'likely', atau 'tends to'."
                        !hasNumericOrConcreteExample -> "Argumen masih abstrak tanpa contoh konkret atau angka pembanding."
                        else -> "Tulisan objektif dengan dukungan bukti dan hedging ilmiah yang tepat."
                    },
                    howToFix = "Ganti klaim absolut ('always works') -> 'tends to maintain stability under typical conditions' + beri 1 contoh spesifik."
                )
            )

            // 8. Mechanics (Capitalization / Punctuation)
            add(
                WritingSubSkillDiagnosis(
                    code = "WR_MECHANICS",
                    title = "Mekanik Kalimat & Tanda Baca",
                    status = if (uncapitalizedStarts == 0 && trimmed.last() in setOf('.', '!', '?')) "KUAT" else "KURANG",
                    metricLabel = if (uncapitalizedStarts == 0) "Rapi" else "$uncapitalizedStarts huruf awal kecil",
                    diagnosis = if (uncapitalizedStarts > 0) {
                        "Ditemukan $uncapitalizedStarts kalimat diawali huruf kecil setelah titik."
                    } else if (trimmed.last() !in setOf('.', '!', '?')) {
                        "Kalimat terakhir belum ditutup tanda titik."
                    } else {
                        "Kapitalisasi awal kalimat dan penutupan tanda baca sudah rapi."
                    },
                    howToFix = "Selalu periksa ulang huruf kapital di awal setiap kalimat dan akhiri paragraf dengan tanda titik."
                )
            )
        }

        // Prioritize weak sub-skills to surface exact actionable coaching
        val weakSubSkills = subSkills.filter { it.status == "KURANG" }
        val primaryTag = weakSubSkills.firstOrNull()?.code ?: "WR_SOLID"

        val strengths = subSkills
            .filter { it.status == "KUAT" }
            .map { "${it.title}: ${it.metricLabel}" }
            .take(3)

        val actions = if (weakSubSkills.isNotEmpty()) {
            weakSubSkills.take(4).map { "${it.title} (${it.metricLabel}): ${it.howToFix}" }
        } else {
            listOf("Ke-8 indikator penulisan akademik sudah solid (~Band $estimatedBand). Tantang dirimu menulis tanpa membuka kerangka dalam 20 menit.")
        }

        val passed = wordCount >= (effectiveTarget * 0.85).toInt() && overall >= 65
        return AcademicWritingEvaluation(
            wordCount = wordCount,
            sentenceCount = sentenceCount,
            paragraphCount = paragraphCount,
            taskScore = taskScore,
            cohesionScore = cohesionScore,
            lexicalScore = lexicalScore,
            grammarScore = grammarScore,
            overallScore = overall,
            estimatedBand = estimatedBand,
            complexSentenceRatio = complexRatio,
            repeatedWords = repeatedWords,
            connectorsUsed = allConnectors,
            academicTermsUsed = awlHits.take(8),
            informalFlags = informalHits.map { it.first },
            subSkills = subSkills,
            primaryWeaknessTag = primaryTag,
            strengths = strengths,
            revisionActions = actions,
            passedTarget = passed
        )
    }

    private fun containsPhrase(lowerText: String, phrase: String): Boolean {
        return Regex("\\b${Regex.escape(phrase)}\\b").containsMatchIn(lowerText)
    }
}
