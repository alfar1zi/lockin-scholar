package com.lockin.app.domain

import kotlin.math.pow
import kotlin.random.Random

data class PracticeProblem(
    val id: String,
    val nodeId: String,
    val topicLabel: String,
    val question: String,
    val expectedNumericAnswer: Double? = null,
    val acceptedTextAnswers: List<String> = emptyList(),
    val solutionSteps: List<String>,
    val oralEnglishHint: String,
    val hints: List<String> = emptyList(),
    val speakingFrame: List<String> = emptyList(),
    val difficulty: String = "STANDARD",
    val adaptiveTip: String = "",
    val level: Int = 1,
    val levelLabel: String = "Lv 1 · Fondasi",
    val examTag: String = "SH Debrecen · MEXT · GKS",
    val conceptSummary: String = "",
    val trapDiagnostics: List<Pair<Double, String>> = emptyList()
)

data class InterviewPrompt(
    val id: String,
    val category: String,
    val prompt: String,
    val keyPointsToHit: List<String>,
    val speakingFrame: List<String> = listOf(
        "1. Buka: Directly state your main point in one sentence.",
        "2. Bukti: Give one concrete project, metric, or technical example.",
        "3. Tutup: Connect back to your study goal in Perception & Autonomy."
    )
)

data class IeltsSpeakingPrompt(
    val id: String,
    val part: String, // "Part 1", "Part 2", "Part 3"
    val topic: String,
    val prompt: String,
    val prepOutline: List<String>,
    val bridgePhrases: List<String>
)

object PracticeAndPromptGenerator {

    fun generateAdaptiveProblem(
        report: WeaknessReport,
        preferredNodeId: String? = null,
        seed: Long = System.nanoTime(),
        forcedLevel: Int? = null
    ): PracticeProblem {
        val targetNode = preferredNodeId?.takeIf { it.isNotBlank() } ?: report.weakestNodeId
        val resolvedLevel = forcedLevel?.coerceIn(1, 4)
            ?: MasteryLevel.fromDifficultyCode(report.recommendedDifficulty).level
        val difficultyCode = if (forcedLevel != null) {
            MasteryLevel.fromLevel(resolvedLevel).code
        } else {
            report.recommendedDifficulty
        }
        val raw = generateMathOrPhysicsProblem(targetNode, seed, difficultyCode, resolvedLevel)
        val extraTip = report.coachingRules.firstOrNull() ?: report.adaptiveFocusNote
        return raw.copy(
            difficulty = difficultyCode,
            level = resolvedLevel,
            levelLabel = MasteryLevel.fromLevel(resolvedLevel).fullLabel,
            adaptiveTip = extraTip
        )
    }

    fun generateMathOrPhysicsProblem(
        nodeId: String,
        seed: Long = System.nanoTime(),
        difficulty: String = "STANDARD",
        forcedLevel: Int? = null
    ): PracticeProblem {
        val rng = Random(seed)
        val level = (forcedLevel ?: MasteryLevel.fromDifficultyCode(difficulty).level).coerceIn(1, 4)
        val levelEnum = MasteryLevel.fromLevel(level)
        val raw = when (nodeId) {
            "math_b1_algebra" -> generateAlgebra(rng, nodeId, level)
            "math_b2_functions" -> generateFunctions(rng, nodeId, level)
            "math_b3_trig" -> generateTrig(rng, nodeId, level)
            "math_b4_calculus" -> generateCalculus(rng, nodeId, level)
            "math_b5_sequences" -> generateSequences(rng, nodeId, level)
            "math_b6_combinatorics" -> generateCombinatorics(rng, nodeId, level)
            "math_b7_matrices_vectors" -> generateMatrixVector(rng, nodeId, level)
            "math_b8_logic" -> generateLogic(rng, nodeId, level)
            "phys_mext_core" -> generatePhysics(rng, nodeId, level)
            else -> generateAlgebra(rng, "math_b1_algebra", level)
        }
        return enrichScaffolding(
            raw.copy(
                id = "${raw.id}_L${level}_${rng.nextInt(100000)}",
                difficulty = levelEnum.code,
                level = level,
                levelLabel = levelEnum.fullLabel
            )
        )
    }

    private fun enrichScaffolding(p: PracticeProblem): PracticeProblem {
        val concept = p.conceptSummary.ifBlank { defaultConceptSummary(p.nodeId, p.level) }
        val autoHints = if (p.hints.size >= 3) p.hints else buildLevelAwareHints(p, concept)
        val autoFrame = if (p.speakingFrame.isNotEmpty()) p.speakingFrame else listOf(
            "1. Buka (Identifikasi): 'First, let me identify the given equation/values for ${p.topicLabel}.'",
            "2. Langkah (Metode): '${p.oralEnglishHint}'",
            "3. Tutup (Verifikasi): 'Therefore, substituting the values gives the final result, which satisfies the condition.'"
        )
        return p.copy(
            conceptSummary = concept,
            hints = autoHints,
            speakingFrame = autoFrame
        )
    }

    /**
     * Generates 3 strictly non-leaking, level-aware Indonesian hints for Written Practice.
     * NEVER leaks the final numeric/text answer and NEVER mixes Oral English hints into Written Practice.
     */
    private fun buildLevelAwareHints(p: PracticeProblem, concept: String): List<String> {
        val safeStep1 = sanitizeHintStep(p.solutionSteps.firstOrNull().orEmpty(), p.expectedNumericAnswer)
        val hint1 = when (p.level) {
            1 -> "Konsep Dasar (Lv 1): $concept"
            2 -> "Rumus & Pola (Lv 2): $concept"
            3 -> "Identifikasi Jebakan (Lv 3): $concept"
            else -> "Strategi Utama (Lv 4): $concept"
        }
        val hint2 = when {
            safeStep1.isNotBlank() && p.level <= 2 ->
                "Langkah Pertama: $safeStep1 Tulis di baris 1 Canvas lalu lanjutkan substitusi pelan-pelan."
            safeStep1.isNotBlank() ->
                "Arah Mulai: $safeStep1 Jangan terburu-buru; cek domain/tanda sebelum menyederhanakan."
            else ->
                "Langkah Pertama: Tuliskan dulu besaran yang diketahui dan ubah ke bentuk persamaan standar sebelum menghitung."
        }
        val hint3 = when (p.nodeId) {
            "math_b1_algebra" -> if (p.level >= 3) {
                "Cek Jebakan Akhir: Pastikan syarat domain terpenuhi (bukan akar palsu), cek tanda minus saat pindah ruas, dan substitusi ulang ke persamaan awal."
            } else {
                "Cek Langkah Akhir: Isolasi variabel di ruas kiri, periksa tanda (+/-) saat pindah ruas, lalu tes jawabanmu dengan substitusi balik."
            }
            "math_b2_functions" -> "Cek Langkah Akhir: Pastikan urutan fungsi luar-dalam tidak tertukar, cek apakah yang diminta x puncak atau nilai f(x), dan cek penyebut tidak nol."
            "math_b3_trig" -> "Cek Langkah Akhir: Pastikan tanda sin/cos/tan sesuai kuadran (Kuadran II: sin +, cos -, tan -) dan cek apakah ada faktor pengali di depan fungsi."
            "math_b4_calculus" -> "Cek Langkah Akhir: Untuk limit 0/0 faktorkan pembuat nol dulu; untuk turunan rantai jangan lupa kali turunan dalam; untuk integral masukkan batas atas dikurangi batas bawah."
            "math_b5_sequences" -> "Cek Langkah Akhir: Cek apakah indeks mulai dari 1, cek tanda negatif pada beda d atau rasio r (hati-hati 1 - (-r) = 1 + r)."
            "math_b6_combinatorics" -> "Cek Langkah Akhir: Pastikan apakah urutan berpengaruh (Permutasi vs Kombinasi) dan apakah lebih cepat memakai hitung komplemen (Total - Larangan)."
            "math_b7_matrices_vectors" -> "Cek Langkah Akhir: Determinan 2x2 adalah ad - bc (bukan +bc); untuk det(kA) matriks 2x2 skalanya k^2; vektor tegak lurus artinya dot product = 0."
            "math_b8_logic" -> "Cek Langkah Akhir: Cek arah panah implikasi (kontraposisi membalik DAN menegasi), De Morgan mengubah DAN menjadi ATAU, dan negasi 'semua > 0' adalah 'terdapat <= 0'."
            "phys_mext_core" -> "Cek Langkah Akhir: Samakan semua satuan ke SI (m, s, kg, N, Ohm) dulu (km/jam dibagi 3.6 = m/s), lalu cek apakah rumus butuh faktor 1/2 atau kuadrat."
            else -> "Cek Langkah Akhir: Periksa ulang operasi aritmetika, tanda negatif, dan satuan sebelum menekan Periksa."
        }
        return listOf(hint1, hint2, hint3)
    }

    private fun sanitizeHintStep(step: String, expectedAnswer: Double?): String {
        if (step.isBlank()) return ""
        var s = step.trim()
        // If step ends with '= <number>' or '-> ... = <number>', drop the computed result tail so Hint 2 guides setup without spoiling answer
        val lastEqIdx = s.lastIndexOf("=")
        if (lastEqIdx > 0) {
            val rhs = s.substring(lastEqIdx + 1).trim()
            val rhsNum = AnswerEvaluator.parseMathNumber(rhs)
            val spoilsExpected = expectedAnswer != null && rhsNum != null &&
                kotlin.math.abs(rhsNum - expectedAnswer) <= maxOf(0.05, kotlin.math.abs(expectedAnswer) * 0.02)
            if (spoilsExpected || s.count { it == '=' } >= 2) {
                s = s.substring(0, lastEqIdx).trim().trimEnd('-', '>', ':', ',') + "."
            }
        }
        return s.take(150)
    }

    private fun defaultConceptSummary(nodeId: String, level: Int): String = when (nodeId) {
        "math_b1_algebra" -> when (level) {
            1 -> "Isolasi variabel dengan operasi invers yang sama pada kedua ruas, atau pakai rumus Vieta (x1+x2 = -b/a, x1*x2 = c/a)."
            2 -> "Eliminasi satu variabel pada SPLDV, atau samakan basis pangkat/logaritma: a^m = a^n -> m = n dan log_a(b) = c -> a^c = b."
            3 -> "Gunakan identitas (x1+x2)^2 - 2x1x2, syarat domain sqrt(u) = v (wajib v >= 0), atau Teorema Sisa P(a)."
            else -> "Substitusi variabel baru (mis. u = 2^x > 0) atau ubah pecahan simetris ke bentuk (x1+x2) dan (x1*x2)."
        }
        "math_b2_functions" -> when (level) {
            1 -> "Untuk f^(-1)(y), cari x yang memenuhi f(x) = y; untuk domain akar sqrt(g(x)), syaratnya g(x) >= 0."
            2 -> "Pada bentuk kuadrat a(x - h)^2 + k, titik puncak di (h, k) memberi minimum (a > 0) atau maksimum (a < 0)."
            3 -> "Komposisi (f o g)(x) selalu dikerjakan dari DALAM ke LUAR: hitung g(x) dulu baru masukkan ke f."
            else -> "Untuk invers fungsi rasional di satu titik y0, langsung selesaikan persamaan f(x) = y0 lalu cek x tidak membuat penyebut 0."
        }
        "math_b3_trig" -> when (level) {
            1 -> "Hafalkan sudut istimewa: sin(30)=1/2, cos(60)=1/2, tan(45)=1, sin(60)=cos(30)=sqrt(3)/2."
            2 -> "Gunakan identitas Pythagoras sin^2(t) + cos^2(t) = 1 dan Aturan Kosinus c^2 = a^2 + b^2 - 2ab cos(C)."
            3 -> "Di Kuadran II (90-180 derajat), sin positif tetapi cos dan tan bernilai NEGATIF."
            else -> "Sudut rangkap: sin(2t) = 2*sin(t)*cos(t) dan cos(2t) = 1 - 2*sin^2(t); selalu cek tanda kuadran."
        }
        "math_b4_calculus" -> when (level) {
            1 -> "Limit 0/0 diselesaikan dengan memfaktorkan pembuat nol; turunan polinomial memakai aturan pangkat d/dx(x^n) = n*x^(n-1)."
            2 -> "Gradien garis singgung = f'(x0); integral tentu F(b) - F(a); limit x->tak hingga pecahan polinomial = rasio koefisien pangkat tertinggi."
            3 -> "Aturan rantai: d/dx[g(u)] = g'(u) * u'(x); integral fungsi ganjil pada [-a, a] selalu 0."
            else -> "Optimasi: nyatakan target dalam 1 variabel memakai kendala, cari titik stasioner f'(x) = 0, lalu pastikan maksimum/minimum."
        }
        "math_b5_sequences" -> when (level) {
            1 -> "Barisan aritmetika: a_n = a_1 + (n - 1)d; barisan geometri: a_n = a_1 * r^(n-1)."
            2 -> "Jumlah deret aritmetika: S_n = (n/2)(2a_1 + (n - 1)d)."
            3 -> "Jika diketahui a_p dan a_q, beda d = (a_q - a_p) / (q - p); perhatikan tanda negatif bila barisan menurun."
            else -> "Deret geometri tak hingga konvergen (|r| < 1): S_inf = a / (1 - r). Waspadai tanda ganda bila r negatif."
        }
        "math_b6_combinatorics" -> when (level) {
            1 -> "Jika urutan TIDAK penting pakai Kombinasi C(n, k) = n! / (k!(n-k)!)."
            2 -> "Jika posisi/jabatan BERBEDA, urutan penting -> pakai Permutasi P(n, k) = n! / (n-k)!."
            3 -> "Jika 1 orang wajib masuk, kurangi n dan k masing-masing 1 sebelum menghitung kombinasi sisa."
            else -> "Untuk 'minimal 1', pakai komplemen: Total semua cara dikurangi cara yang TIDAK memuat sama sekali."
        }
        "math_b7_matrices_vectors" -> when (level) {
            1 -> "Dot product: u . v = u1*v1 + u2*v2. Dua vektor tegak lurus jika dan hanya jika u . v = 0."
            2 -> "Determinan matriks 2x2: det([[a, b], [c, d]]) = ad - bc."
            3 -> "Matriks singular (tidak punya invers) terjadi tepat saat det(A) = 0."
            else -> "Sifat skala determinan matriks n x n: det(kA) = k^n * det(A)."
        }
        "math_b8_logic" -> when (level) {
            1 -> "Kontraposisi dari P -> Q adalah ~Q -> ~P (balik urutan lalu negasikan keduanya)."
            2 -> "Negasi 'Untuk semua x, P(x)' adalah 'Terdapat x sehingga ~P(x)' (ingat negasi '>' adalah '<=')."
            3 -> "Hukum De Morgan: ~(P DAN Q) ekuivalen dengan (~P ATAU ~Q)."
            else -> "Dalam P -> Q, P adalah syarat CUKUP bagi Q, sedangkan Q adalah syarat PERLU bagi P."
        }
        "phys_mext_core" -> when (level) {
            1 -> "GLBB: v = v0 + at; Energi Kinetik: Ek = 1/2 m v^2; Gelombang: v = f * lambda."
            2 -> "Hukum Newton II: a = F_net / m; Kontrol P: u_P = Kp * (setpoint - sensor); Daya listrik: P = V^2 / R."
            3 -> "Selalu konversi km/jam ke m/s (bagi 3.6); resistor paralel R_eq = (R1*R2)/(R1+R2)."
            else -> "Kekekalan momentum: m1*v1 = (m1+m2)*v'; Kekekalan energi mekanik: mgh = 1/2 m v^2 -> v = sqrt(2gh)."
        }
        else -> "Identifikasi besaran diketahui, tulis rumus utama di baris 1 Canvas, lalu substitusi bertahap."
    }

    private fun generateAlgebra(rng: Random, nodeId: String, level: Int): PracticeProblem {
        return when (level) {
            1 -> {
                if (rng.nextInt(2) == 0) {
                    val a = rng.nextInt(2, 6)
                    val x = rng.nextInt(2, 9)
                    val b = rng.nextInt(3, 12)
                    val c = a * x + b
                    PracticeProblem(
                        id = "alg1_lin_${a}_${x}_$b",
                        nodeId = nodeId,
                        topicLabel = "Aljabar · Lv 1 Persamaan Linear",
                        question = "Selesaikan untuk x: ${a}x + $b = $c.",
                        expectedNumericAnswer = x.toDouble(),
                        solutionSteps = listOf(
                            "Kurangkan kedua ruas dengan $b: ${a}x = $c - $b = ${a * x}",
                            "Bagi kedua ruas dengan $a: x = ${a * x} / $a = $x"
                        ),
                        oralEnglishHint = "First subtract $b from both sides to isolate ${a}x, then divide both sides by $a."
                    )
                } else {
                    val r1 = rng.nextInt(1, 5)
                    val r2 = rng.nextInt(r1 + 1, 8)
                    val b = -(r1 + r2)
                    val c = r1 * r2
                    PracticeProblem(
                        id = "alg1_quad_${r1}_$r2",
                        nodeId = nodeId,
                        topicLabel = "Aljabar · Lv 1 Akar Kuadrat",
                        question = "Tentukan jumlah dari semua akar real persamaan x^2 - ${-b}x + $c = 0.",
                        expectedNumericAnswer = (r1 + r2).toDouble(),
                        solutionSteps = listOf(
                            "Faktorkan: (x - $r1)(x - $r2) = 0 -> x1 = $r1, x2 = $r2",
                            "Cek diskriminan D = (${b})^2 - 4(1)($c) = ${b * b - 4 * c} > 0",
                            "Jumlah akar = -b/a = ${r1 + r2}"
                        ),
                        oralEnglishHint = "Since the discriminant D = b^2 - 4ac is positive, by Vieta's formulas the sum of roots is -b/a."
                    )
                }
            }
            2 -> {
                when (rng.nextInt(3)) {
                    0 -> {
                        val a = rng.nextInt(2, 6)
                        val x = rng.nextInt(2, 9)
                        val b = rng.nextInt(3, 12)
                        PracticeProblem(
                            id = "alg2_sys_${a}_${x}_$b",
                            nodeId = nodeId,
                            topicLabel = "Aljabar · Lv 2 Sistem Linear",
                            question = "Jika ${a}x + y = ${a * x + b} dan x - y = ${x - b}, berapakah nilai x?",
                            expectedNumericAnswer = x.toDouble(),
                            solutionSteps = listOf(
                                "Jumlahkan kedua persamaan untuk mengeliminasi y: (${a + 1})x = ${(a + 1) * x}",
                                "Bagi dengan ${a + 1}: x = $x"
                            ),
                            oralEnglishHint = "Adding the two equations directly cancels y and yields ${(a + 1)}x = ${(a + 1) * x}.",
                            examTag = "SH Debrecen CS · MEXT Math B",
                            trapDiagnostics = listOf(
                                b.toDouble() to "Nilai $b adalah y, bukan x! Soal menanyakan nilai x."
                            )
                        )
                    }
                    1 -> {
                        val base = rng.nextInt(2, 5)
                        val p = rng.nextInt(2, 5)
                        val k = rng.nextInt(1, 5)
                        val target = base.toDouble().pow(p + 2).toInt()
                        PracticeProblem(
                            id = "alg2_exp_${base}_${p}_$k",
                            nodeId = nodeId,
                            topicLabel = "Aljabar · Lv 2 Eksponen",
                            question = "Selesaikan untuk x: $base^(2x - $k) = $target.",
                            expectedNumericAnswer = (p + 2 + k) / 2.0,
                            solutionSteps = listOf(
                                "Ubah ruas kanan ke basis $base: $target = $base^${p + 2}",
                                "Samakan pangkat: 2x - $k = ${p + 2} -> 2x = ${p + 2 + k}",
                                "x = ${(p + 2 + k) / 2.0}"
                            ),
                            oralEnglishHint = "Rewrite both sides with the same base $base, then equate the exponents.",
                            examTag = "SH Debrecen CS · MEXT Math B",
                            trapDiagnostics = listOf(
                                ((p + 2 - k) / 2.0) to "Tanda minus saat memindahkan -$k terbalik! Seharusnya ditambah $k menjadi ${p + 2 + k}."
                            )
                        )
                    }
                    else -> {
                        // Logarithm equation (classic SH Debrecen CS & MEXT Math B)
                        val p = rng.nextInt(3, 6)
                        val k = rng.nextInt(2, 9)
                        val rhs = 1 shl p
                        val x = (rhs + k) / 2.0
                        PracticeProblem(
                            id = "alg2_log_${p}_$k",
                            nodeId = nodeId,
                            topicLabel = "Aljabar · Lv 2 Persamaan Logaritma",
                            question = "Selesaikan untuk x: log_2(2x - $k) = $p. (Basis logaritma adalah 2)",
                            expectedNumericAnswer = x,
                            solutionSteps = listOf(
                                "Ubah bentuk logaritma ke eksponen: 2x - $k = 2^$p = $rhs.",
                                "Pindahkan -$k: 2x = $rhs + $k = ${rhs + k}.",
                                "Bagi 2: x = $x (cek domain: 2x - $k = $rhs > 0, valid)."
                            ),
                            oralEnglishHint = "Convert the base-2 logarithm to exponential form: 2x - $k = 2^$p = $rhs, then solve for x.",
                            examTag = "SH Debrecen CS · MEXT Math B",
                            trapDiagnostics = listOf(
                                ((2 * p + k) / 2.0) to "Hati-hati! log_2(u) = $p berarti u = 2^$p ($rhs), BUKAN 2 * $p (${2 * p})."
                            )
                        )
                    }
                }
            }
            3 -> {
                when (rng.nextInt(3)) {
                    0 -> {
                        // Tricky Vieta sum-of-squares trap: students often compute (x1+x2)^2 and forget -2*x1*x2!
                        val r1 = rng.nextInt(2, 6)
                        val r2 = rng.nextInt(r1 + 1, 9)
                        val s = r1 + r2
                        val p = r1 * r2
                        val ans = r1 * r1 + r2 * r2
                        PracticeProblem(
                            id = "alg3_vieta_sq_${r1}_$r2",
                            nodeId = nodeId,
                            topicLabel = "Aljabar · Lv 3 Tricky (Vieta Kuadrat)",
                            question = "Jika x1 dan x2 adalah akar-akar x^2 - ${s}x + $p = 0, hitung nilai x1^2 + x2^2.",
                            expectedNumericAnswer = ans.toDouble(),
                            solutionSteps = listOf(
                                "Dari Vieta: x1 + x2 = $s dan x1 * x2 = $p.",
                                "Gunakan identitas aljabar: x1^2 + x2^2 = (x1 + x2)^2 - 2(x1*x2).",
                                "Substitusi: ${s}^2 - 2($p) = ${s * s} - ${2 * p} = $ans."
                            ),
                            oralEnglishHint = "Apply the algebraic identity x1^2 + x2^2 = (x1 + x2)^2 - 2*x1*x2 using Vieta's formulas instead of solving each root.",
                            examTag = "SH Debrecen CS · GKS-U POSTECH",
                            trapDiagnostics = listOf(
                                (s * s).toDouble() to "Jebakan klasik! (x1 + x2)^2 = x1^2 + 2*x1*x2 + x2^2, jadi kamu lupa mengurangi 2*x1*x2 = ${2 * p}.",
                                (s * s - p).toDouble() to "Hampir tepat, tapi suku pengurang pada identitas adalah 2*x1*x2 (faktor 2), bukan 1*x1*x2."
                            )
                        )
                    }
                    1 -> {
                        // Tricky radical extraneous-root trap: sqrt(x + offset) = x - b -> valid root satisfies x >= b
                        val b = rng.nextInt(2, 6)
                        val k = rng.nextInt(2, 6)
                        val xValid = b + k
                        val offset = k * k - xValid
                        val xExtraneous = (2 * b + 1) - xValid
                        val offsetText = if (offset >= 0) "+ $offset" else "- ${-offset}"
                        PracticeProblem(
                            id = "alg3_rad_${b}_$k",
                            nodeId = nodeId,
                            topicLabel = "Aljabar · Lv 3 Tricky (Akar Palsu)",
                            question = "Tentukan nilai x real yang memenuhi persamaan akar sqrt(x $offsetText) = x - $b.",
                            expectedNumericAnswer = xValid.toDouble(),
                            solutionSteps = listOf(
                                "Syarat domain ruas kanan non-negatif: x - $b >= 0 -> x >= $b.",
                                "Kuadratkan kedua ruas: x $offsetText = (x - $b)^2 -> x^2 - ${2 * b + 1}x + ${b * b - offset} = 0.",
                                "Faktorkan: akar yang memenuhi x >= $b hanyalah x = $xValid (x = $xExtraneous ditolak karena $xExtraneous < $b)."
                            ),
                            oralEnglishHint = "Because a square root is non-negative, we must enforce x >= $b before squaring both sides to reject the extraneous root.",
                            examTag = "MEXT Math B · SH Debrecen CS",
                            trapDiagnostics = listOf(
                                xExtraneous.toDouble() to "Terjebak akar palsu! x = $xExtraneous membuat ruas kanan ($xExtraneous - $b = ${xExtraneous - b}) bernilai negatif, padahal hasil akar kuadrat selalu >= 0."
                            )
                        )
                    }
                    else -> {
                        // Polynomial Remainder Theorem (classic SH Debrecen & MEXT)
                        val a = rng.nextInt(1, 4)
                        val c2 = rng.nextInt(2, 5)
                        val c1 = rng.nextInt(2, 7)
                        val c0 = rng.nextInt(1, 9)
                        val rem = a * a * a - c2 * a * a + c1 * a + c0
                        val remNeg = (-a) * (-a) * (-a) - c2 * (-a) * (-a) + c1 * (-a) + c0
                        PracticeProblem(
                            id = "alg3_rem_${a}_${c2}_$c1",
                            nodeId = nodeId,
                            topicLabel = "Aljabar · Lv 3 Tricky (Teorema Sisa)",
                            question = "Berapakah sisa pembagian polinomial P(x) = x^3 - ${c2}x^2 + ${c1}x + $c0 oleh (x - $a)?",
                            expectedNumericAnswer = rem.toDouble(),
                            solutionSteps = listOf(
                                "Teorema Sisa: sisa pembagian P(x) oleh (x - $a) adalah P($a).",
                                "Substitusi x = $a: P($a) = ($a)^3 - $c2($a)^2 + $c1($a) + $c0 = ${a * a * a} - ${c2 * a * a} + ${c1 * a} + $c0.",
                                "Sisa = $rem."
                            ),
                            oralEnglishHint = "By the Polynomial Remainder Theorem, dividing P(x) by (x - $a) leaves remainder P($a).",
                            examTag = "MEXT Math B · SH Debrecen CS",
                            trapDiagnostics = listOf(
                                remNeg.toDouble() to "Tanda substitusi terbalik! Pembagi (x - $a) berakar di x = +$a (bukan -$a)."
                            )
                        )
                    }
                }
            }
            else -> {
                if (rng.nextInt(2) == 0) {
                    // Master Lv 4: exponential quadratic substitution 4^x - (2^a + 2^b)*2^x + 2^(a+b) = 0
                    val a = rng.nextInt(1, 4)
                    val b = rng.nextInt(a + 1, 6)
                    val t1 = 1 shl a
                    val t2 = 1 shl b
                    PracticeProblem(
                        id = "alg4_expsub_${a}_$b",
                        nodeId = nodeId,
                        topicLabel = "Aljabar · Lv 4 Master (Substitusi Eksponen)",
                        question = "Tentukan jumlah semua solusi real x dari persamaan 4^x - ${t1 + t2} * 2^x + ${t1 * t2} = 0.",
                        expectedNumericAnswer = (a + b).toDouble(),
                        solutionSteps = listOf(
                            "Misalkan u = 2^x > 0, maka 4^x = u^2 -> u^2 - ${t1 + t2}u + ${t1 * t2} = 0.",
                            "Faktorkan: (u - $t1)(u - $t2) = 0 -> u1 = $t1 = 2^$a dan u2 = $t2 = 2^$b.",
                            "Maka x1 = $a dan x2 = $b -> x1 + x2 = ${a + b}."
                        ),
                        oralEnglishHint = "Substitute u = 2^x to reduce the exponential equation to a quadratic, then convert both positive u-roots back to exponents."
                    )
                } else {
                    // Master Lv 4: symmetric reciprocal roots 1/x1 + 1/x2
                    val r1 = rng.nextInt(1, 5)
                    val r2 = rng.nextInt(r1 + 1, 7)
                    val s = r1 + r2
                    val p = r1 * r2
                    PracticeProblem(
                        id = "alg4_recip_${r1}_$r2",
                        nodeId = nodeId,
                        topicLabel = "Aljabar · Lv 4 Master (Polinom Simetris)",
                        question = "Akar-akar persamaan x^2 - ${s}x + $p = 0 adalah x1 dan x2. Hitung nilai eksak (1/x1) + (1/x2) (boleh dalam pecahan).",
                        expectedNumericAnswer = s.toDouble() / p.toDouble(),
                        solutionSteps = listOf(
                            "Samakan penyebut: 1/x1 + 1/x2 = (x1 + x2) / (x1 * x2).",
                            "Dari Vieta: x1 + x2 = $s dan x1 * x2 = $p.",
                            "Hasil eksak = $s/$p = ${"%.4f".format(s.toDouble() / p.toDouble())}."
                        ),
                        oralEnglishHint = "Combine the reciprocals over a common denominator to get (x1 + x2)/(x1 * x2), then substitute Vieta's sum and product."
                    )
                }
            }
        }
    }

    private fun generateFunctions(rng: Random, nodeId: String, level: Int): PracticeProblem {
        return when (level) {
            1 -> {
                val m = rng.nextInt(2, 7)
                val c = rng.nextInt(1, 12)
                val x0 = rng.nextInt(2, 9)
                val y = m * x0 + c
                PracticeProblem(
                    id = "fn1_inv_${m}_${c}_$y",
                    nodeId = nodeId,
                    topicLabel = "Fungsi · Lv 1 Invers Linear",
                    question = "Diberikan f(x) = ${m}x + $c. Hitung nilai f^(-1)($y).",
                    expectedNumericAnswer = x0.toDouble(),
                    solutionSteps = listOf(
                        "Tukar x dan y: y = ${m}x + $c -> f^(-1)(y) = (y - $c) / $m.",
                        "f^(-1)($y) = ($y - $c) / $m = $x0."
                    ),
                    oralEnglishHint = "Since f(x) is strictly linear with non-zero slope, invert it by subtracting $c and dividing by $m."
                )
            }
            2 -> {
                val h = rng.nextInt(1, 8)
                val k = rng.nextInt(2, 12)
                val a = rng.nextInt(2, 6)
                PracticeProblem(
                    id = "fn2_quad_${a}_${h}_$k",
                    nodeId = nodeId,
                    topicLabel = "Fungsi · Lv 2 Nilai Minimum Kuadrat",
                    question = "Diberikan f(x) = $a(x - $h)^2 + $k. Berapakah nilai minimum fungsi f(x) pada bilangan real?",
                    expectedNumericAnswer = k.toDouble(),
                    solutionSteps = listOf(
                        "Karena $a > 0 dan (x - $h)^2 >= 0 untuk semua x real, nilai minimum tercapai saat x = $h.",
                        "f($h) = $a(0)^2 + $k = $k."
                    ),
                    oralEnglishHint = "Because the squared term is non-negative and the leading coefficient is positive, the vertex at x = $h gives minimum $k."
                )
            }
            3 -> {
                if (rng.nextInt(2) == 0) {
                    // Tricky: non-commutative composition f(g(x)) vs g(f(x))
                    val c = rng.nextInt(1, 6)
                    val d = rng.nextInt(1, 6)
                    val x0 = rng.nextInt(2, 5)
                    val gx = x0 * x0 + d
                    val fgx = 2 * gx - c
                    val fx = 2 * x0 - c
                    val gfx = fx * fx + d
                    PracticeProblem(
                        id = "fn3_comp_${c}_${d}_$x0",
                        nodeId = nodeId,
                        topicLabel = "Fungsi · Lv 3 Tricky (Komposisi f(g(x)))",
                        question = "Diketahui f(x) = 2x - $c dan g(x) = x^2 + $d. Hitung nilai (f o g)($x0).",
                        expectedNumericAnswer = fgx.toDouble(),
                        solutionSteps = listOf(
                            "(f o g)($x0) berarti f(g($x0)), jadi hitung fungsi dalam g($x0) lebih dulu.",
                            "g($x0) = ${x0}^2 + $d = $gx.",
                            "f($gx) = 2($gx) - $c = $fgx."
                        ),
                        oralEnglishHint = "Evaluate composition from the inside out: compute g($x0) first, then plug that result into f.",
                        examTag = "SH Debrecen CS · MEXT Math B",
                        trapDiagnostics = listOf(
                            gfx.toDouble() to "Urutan komposisi terbalik! Kamu menghitung (g o f)($x0) = $gfx, padahal soal meminta (f o g)($x0) = f(g($x0))."
                        )
                    )
                } else {
                    // Tricky: downward parabola MAXIMUM with negative leading coefficient
                    val a = rng.nextInt(2, 5)
                    val h = rng.nextInt(2, 7)
                    val k = rng.nextInt(5, 16)
                    PracticeProblem(
                        id = "fn3_max_${a}_${h}_$k",
                        nodeId = nodeId,
                        topicLabel = "Fungsi · Lv 3 Tricky (Parabola Terbalik)",
                        question = "Diketahui f(x) = -${a}x^2 + ${2 * a * h}x + ${k - a * h * h}. Tentukan nilai MAKSIMUM f(x) pada bilangan real.",
                        expectedNumericAnswer = k.toDouble(),
                        solutionSteps = listOf(
                            "Koefisien x^2 negatif (-$a < 0), jadi parabola terbuka ke bawah dan punya nilai maksimum di puncak.",
                            "Absis puncak x_p = -b / (2a) = -(${2 * a * h}) / (-${2 * a}) = $h.",
                            "Substitusi x = $h: f($h) = -$a(0)^2 + $k = $k."
                        ),
                        oralEnglishHint = "With a negative leading coefficient, complete the square or find the vertex x = -b/(2a) = $h to get maximum value $k.",
                        examTag = "SH Debrecen CS · GKS-U POSTECH",
                        trapDiagnostics = listOf(
                            h.toDouble() to "Nilai $h adalah absis puncak x_p! Soal meminta NILAI MAKSIMUM f(x_p), jadi masukkan x = $h kembali ke f(x)."
                        )
                    )
                }
            }
            else -> {
                // Master Lv 4: Inverse of rational function f(x) = (a*x + b)/(x - c) with exact integer result
                val a = rng.nextInt(2, 5)
                val c = rng.nextInt(1, 4)
                val x0 = c + rng.nextInt(2, 5)
                val y0 = a + rng.nextInt(2, 6)
                val b = y0 * (x0 - c) - a * x0
                val bText = if (b >= 0) "+ $b" else "- ${-b}"
                PracticeProblem(
                    id = "fn4_ratinv_${a}_${c}_${x0}_$y0",
                    nodeId = nodeId,
                    topicLabel = "Fungsi · Lv 4 Master (Invers Rasional)",
                    question = "Diberikan fungsi rasional f(x) = (${a}x $bText) / (x - $c) untuk x != $c. Hitung nilai eksak f^(-1)($y0).",
                    expectedNumericAnswer = x0.toDouble(),
                    solutionSteps = listOf(
                        "f^(-1)($y0) = x artinya f(x) = $y0, sehingga (${a}x $bText) / (x - $c) = $y0.",
                        "Kalikan silang: ${a}x $bText = ${y0}x - ${y0 * c}.",
                        "(${y0 - a})x = ${b + y0 * c} -> x = $x0 (valid karena $x0 != $c)."
                    ),
                    oralEnglishHint = "Rather than computing the general inverse formula first, set f(x) = $y0, cross-multiply, and solve directly for x."
                )
            }
        }
    }

    private fun generateTrig(rng: Random, nodeId: String, level: Int): PracticeProblem {
        return when (level) {
            1 -> {
                val angles = listOf(30, 60, 45)
                val pick = angles[rng.nextInt(angles.size)]
                val k = rng.nextInt(2, 7)
                val question = when (pick) {
                    30 -> "Hitung nilai eksak dari $k * sin(30°) + ${k * 2} * cos(60°)."
                    60 -> "Hitung nilai eksak dari $k * cos(60°) + $k * sin(30°)."
                    else -> "Hitung nilai eksak dari $k * tan(45°) + ${k * 2} * sin^2(30°)."
                }
                val ans = when (pick) {
                    30 -> k * 0.5 + (k * 2) * 0.5
                    60 -> k * 0.5 + k * 0.5
                    else -> k * 1.0 + (k * 2) * 0.25
                }
                PracticeProblem(
                    id = "trig1_${pick}_$k",
                    nodeId = nodeId,
                    topicLabel = "Trigonometri · Lv 1 Sudut Istimewa",
                    question = question,
                    expectedNumericAnswer = ans,
                    solutionSteps = listOf(
                        "Gunakan nilai lingkaran satuan: sin(30°)=1/2, cos(60°)=1/2, tan(45°)=1.",
                        "Substitusi langsung menghasilkan $ans."
                    ),
                    oralEnglishHint = "Use exact unit circle values at 30, 45, and 60 degrees and simplify term by term."
                )
            }
            2 -> {
                if (rng.nextInt(2) == 0) {
                    val k = rng.nextInt(3, 9)
                    val m = rng.nextInt(2, 8)
                    val ans = k + m * 0.5
                    PracticeProblem(
                        id = "trig2_pyth_${k}_$m",
                        nodeId = nodeId,
                        topicLabel = "Trigonometri · Lv 2 Identitas Pythagoras",
                        question = "Sederhanakan dan hitung nilai eksak: $k * sin^2(37°) + $k * cos^2(37°) + $m * cos(60°).",
                        expectedNumericAnswer = ans,
                        solutionSteps = listOf(
                            "Faktorkan $k: $k * (sin^2(37°) + cos^2(37°)) = $k * 1 = $k (identitas Pythagoras).",
                            "Tambahkan $m * cos(60°) = $m * 0.5 = ${m * 0.5}.",
                            "Total = $ans."
                        ),
                        oralEnglishHint = "Factor out $k and apply the Pythagorean identity sin^2(theta) + cos^2(theta) = 1 before adding $m * cos(60°).",
                        examTag = "SH Debrecen CS · MEXT Math B"
                    )
                } else {
                    // Law of Cosines at 60 deg: c^2 = a^2 + b^2 - 2ab*cos(60) = a^2 + b^2 - ab -> pick clean integer triples (3,8,7) or (5,8,7) or (7,8,7)
                    val triples = listOf(Triple(3, 8, 7), Triple(5, 8, 7), Triple(6, 16, 14), Triple(10, 16, 14))
                    val (a, b, c) = triples[rng.nextInt(triples.size)]
                    PracticeProblem(
                        id = "trig2_loc_${a}_$b",
                        nodeId = nodeId,
                        topicLabel = "Trigonometri · Lv 2 Aturan Kosinus",
                        question = "Pada segitiga dengan sisi a = $a, b = $b, dan sudut apit C = 60 derajat, hitung panjang sisi c di depan sudut C.",
                        expectedNumericAnswer = c.toDouble(),
                        solutionSteps = listOf(
                            "Aturan Kosinus: c^2 = a^2 + b^2 - 2*a*b*cos(60°).",
                            "Karena cos(60°) = 1/2: c^2 = ${a * a} + ${b * b} - ${a * b} = ${c * c}.",
                            "c = sqrt(${c * c}) = $c."
                        ),
                        oralEnglishHint = "Apply the Law of Cosines c^2 = a^2 + b^2 - 2ab cos(60°), then take the positive square root.",
                        examTag = "SH Debrecen CS · MEXT Math B",
                        trapDiagnostics = listOf(
                            (c * c).toDouble() to "Nilai ${c * c} masih berupa c^2! Jangan lupa menarik akar kuadrat untuk memperoleh c."
                        )
                    )
                }
            }
            3 -> {
                // Tricky Quadrant II/III negative sign traps!
                val k = rng.nextInt(2, 7)
                val m = rng.nextInt(2, 7)
                if (rng.nextInt(2) == 0) {
                    val ans = (m - k).toDouble()
                    PracticeProblem(
                        id = "trig3_q2_${k}_$m",
                        nodeId = nodeId,
                        topicLabel = "Trigonometri · Lv 3 Tricky (Tanda Kuadran II)",
                        question = "Hitung nilai eksak dari ${2 * k} * cos(120°) + ${2 * m} * sin(30°).",
                        expectedNumericAnswer = ans,
                        solutionSteps = listOf(
                            "120° berada di Kuadran II sehingga cos(120°) = -cos(60°) = -1/2 (bukan +1/2!).",
                            "${2 * k} * (-1/2) + ${2 * m} * (1/2) = -$k + $m = ${m - k}."
                        ),
                        oralEnglishHint = "Since 120 degrees lies in Quadrant II, cosine is negative: cos(120°) = -1/2.",
                        examTag = "MEXT Math B · SH Debrecen CS",
                        trapDiagnostics = listOf(
                            (k + m).toDouble() to "Terjebak tanda Kuadran II! Kamu memakai cos(120°) = +1/2, padahal di Kuadran II kosinus bernilai NEGATIF (-1/2)."
                        )
                    )
                } else {
                    val ans = (-k + m).toDouble()
                    PracticeProblem(
                        id = "trig3_tan135_${k}_$m",
                        nodeId = nodeId,
                        topicLabel = "Trigonometri · Lv 3 Tricky (Sudut Tumpul)",
                        question = "Hitung nilai eksak dari $k * tan(135°) + ${2 * m} * cos(60°).",
                        expectedNumericAnswer = ans,
                        solutionSteps = listOf(
                            "135° berada di Kuadran II -> tan(135°) = -tan(45°) = -1.",
                            "cos(60°) = 1/2 -> ${2 * m} * (1/2) = $m.",
                            "Total = -$k + $m = ${m - k}."
                        ),
                        oralEnglishHint = "In Quadrant II tangent is negative, so tan(135°) equals -1.",
                        examTag = "MEXT Math B · SH Debrecen CS",
                        trapDiagnostics = listOf(
                            (k + m).toDouble() to "Terjebak tanda tan(135°)! Di Kuadran II tangen bernilai NEGATIF (-1), bukan +1."
                        )
                    )
                }
            }
            else -> {
                // Master Lv 4: Double angle with Quadrant II sign trap
                if (rng.nextInt(2) == 0) {
                    PracticeProblem(
                        id = "trig4_dbl_sin",
                        nodeId = nodeId,
                        topicLabel = "Trigonometri · Lv 4 Master (Sudut Rangkap + Kuadran)",
                        question = "Diketahui sin(θ) = 3/5 dengan θ di Kuadran II (90° < θ < 180°). Hitung nilai eksak 25 * sin(2θ).",
                        expectedNumericAnswer = -24.0,
                        solutionSteps = listOf(
                            "Karena θ di Kuadran II, cos(θ) bernilai NEGATIF: cos(θ) = -sqrt(1 - (3/5)^2) = -4/5.",
                            "Gunakan rumus sudut rangkap: sin(2θ) = 2 * sin(θ) * cos(θ) = 2 * (3/5) * (-4/5) = -24/25.",
                            "Kalikan 25 -> hasil = -24."
                        ),
                        oralEnglishHint = "Find cos(theta) = -4/5 using Quadrant II sign, then apply the double-angle identity sin(2*theta) = 2*sin(theta)*cos(theta)."
                    )
                } else {
                    PracticeProblem(
                        id = "trig4_dbl_cos",
                        nodeId = nodeId,
                        topicLabel = "Trigonometri · Lv 4 Master (Cos Sudut Rangkap)",
                        question = "Diketahui sin(θ) = 3/5. Hitung nilai eksak 25 * cos(2θ).",
                        expectedNumericAnswer = 7.0,
                        solutionSteps = listOf(
                            "Gunakan identitas cos(2θ) = 1 - 2*sin^2(θ) (tidak bergantung tanda kuadran cos).",
                            "cos(2θ) = 1 - 2*(9/25) = 1 - 18/25 = 7/25.",
                            "25 * (7/25) = 7."
                        ),
                        oralEnglishHint = "Use cos(2*theta) = 1 - 2*sin^2(theta) directly, giving 1 - 18/25 = 7/25."
                    )
                }
            }
        }
    }

    private fun generateCalculus(rng: Random, nodeId: String, level: Int): PracticeProblem {
        return when (level) {
            1 -> {
                if (rng.nextInt(2) == 0) {
                    // Authentic 0/0 Limit (matches Blok 4: Limit, Turunan & Integral!)
                    val a = rng.nextInt(2, 8)
                    val ans = 2 * a
                    PracticeProblem(
                        id = "calc1_lim00_$a",
                        nodeId = nodeId,
                        topicLabel = "Kalkulus · Lv 1 Limit Bentuk 0/0",
                        question = "Hitung nilai limit: lim(x -> $a) dari (x^2 - ${a * a}) / (x - $a).",
                        expectedNumericAnswer = ans.toDouble(),
                        solutionSteps = listOf(
                            "Substitusi langsung memberi 0/0 (bentuk tak tentu), jadi faktorkan pembilang: x^2 - ${a * a} = (x - $a)(x + $a).",
                            "Coret faktor pembuat nol (x - $a) sehingga tersisa (x + $a).",
                            "Substitusi x = $a: $a + $a = $ans."
                        ),
                        oralEnglishHint = "Factor the numerator as a difference of squares (x - $a)(x + $a), cancel (x - $a), then substitute x = $a.",
                        examTag = "SH Debrecen CS · MEXT Math B",
                        trapDiagnostics = listOf(
                            0.0 to "Bentuk 0/0 BUKAN berarti nilainya 0! Faktorkan pembilang untuk mencoret (x - $a) terlebih dahulu."
                        )
                    )
                } else {
                    val a = rng.nextInt(2, 6)
                    val b = rng.nextInt(1, 8)
                    val x0 = rng.nextInt(1, 5)
                    val ans = 2 * a * x0 + b
                    PracticeProblem(
                        id = "calc1_pow_${a}_${b}_$x0",
                        nodeId = nodeId,
                        topicLabel = "Kalkulus · Lv 1 Aturan Pangkat Turunan",
                        question = "Diberikan f(x) = ${a}x^2 + ${b}x. Hitung nilai turunan pertama f'($x0).",
                        expectedNumericAnswer = ans.toDouble(),
                        solutionSteps = listOf(
                            "Gunakan aturan pangkat: f'(x) = ${2 * a}x + $b.",
                            "Substitusi x = $x0: f'($x0) = ${2 * a}($x0) + $b = $ans."
                        ),
                        oralEnglishHint = "Differentiate term by term using the power rule to get ${2 * a}x + $b, then evaluate at x = $x0.",
                        examTag = "SH Debrecen CS · MEXT Math B"
                    )
                }
            }
            2 -> {
                when (rng.nextInt(3)) {
                    0 -> {
                        val a = rng.nextInt(2, 6)
                        val b = rng.nextInt(1, 8)
                        val x0 = rng.nextInt(1, 5)
                        val deriv = 3 * a * x0 * x0 + 2 * b * x0
                        PracticeProblem(
                            id = "calc2_tan_${a}_${b}_$x0",
                            nodeId = nodeId,
                            topicLabel = "Kalkulus · Lv 2 Garis Singgung",
                            question = "Tentukan gradien garis singgung kurva f(x) = ${a}x^3 + ${b}x^2 di x = $x0.",
                            expectedNumericAnswer = deriv.toDouble(),
                            solutionSteps = listOf(
                                "Turunkan terhadap x: f'(x) = ${3 * a}x^2 + ${2 * b}x.",
                                "Evaluasi di x = $x0: f'($x0) = ${3 * a}(${x0 * x0}) + ${2 * b}($x0) = $deriv."
                            ),
                            oralEnglishHint = "The tangent slope equals the first derivative evaluated at x = $x0.",
                            examTag = "SH Debrecen CS · MEXT Math B"
                        )
                    }
                    1 -> {
                        val a = rng.nextInt(2, 6)
                        val upper = rng.nextInt(2, 5)
                        val integralVal = a * upper * upper * upper
                        PracticeProblem(
                            id = "calc2_int_${a}_$upper",
                            nodeId = nodeId,
                            topicLabel = "Kalkulus · Lv 2 Integral Tentu",
                            question = "Hitung integral tentu dari 0 sampai $upper untuk fungsi f(x) = ${a * 3}x^2 dx.",
                            expectedNumericAnswer = integralVal.toDouble(),
                            solutionSteps = listOf(
                                "Antiturunan dari ${a * 3}x^2 adalah ${a}x^3.",
                                "Evaluasi batas [0, $upper]: ${a}($upper)^3 - 0 = $integralVal."
                            ),
                            oralEnglishHint = "By the Fundamental Theorem of Calculus, integrate ${a * 3}x^2 to ${a}x^3 and evaluate from 0 to $upper.",
                            examTag = "SH Debrecen CS · MEXT Math B"
                        )
                    }
                    else -> {
                        // Limit at infinity (SH Debrecen CS & MEXT Math B staple)
                        val c = rng.nextInt(2, 6)
                        val mult = rng.nextInt(2, 6)
                        val a = c * mult
                        val b = rng.nextInt(3, 11)
                        val d = rng.nextInt(1, 9)
                        PracticeProblem(
                            id = "calc2_liminf_${a}_$c",
                            nodeId = nodeId,
                            topicLabel = "Kalkulus · Lv 2 Limit Tak Hingga",
                            question = "Hitung nilai limit: lim(x -> tak hingga) dari (${a}x^2 + ${b}x) / (${c}x^2 + $d).",
                            expectedNumericAnswer = mult.toDouble(),
                            solutionSteps = listOf(
                                "Bagi pembilang dan penyebut dengan pangkat tertinggi x^2.",
                                "Diperoleh ($a + $b/x) / ($c + $d/x^2); saat x -> tak hingga, suku 1/x dan 1/x^2 menuju 0.",
                                "Hasil = $a / $c = $mult."
                            ),
                            oralEnglishHint = "Divide numerator and denominator by the highest power x^2; lower-order terms vanish, leaving the ratio of leading coefficients $a/$c.",
                            examTag = "SH Debrecen CS · MEXT Math B"
                        )
                    }
                }
            }
            3 -> {
                if (rng.nextInt(2) == 0) {
                    // Tricky: Chain rule inner derivative trap!
                    val a = rng.nextInt(2, 5)
                    val b = rng.nextInt(1, 5)
                    val x0 = rng.nextInt(1, 3)
                    val inner = a * x0 + b
                    val ans = 3 * a * inner * inner
                    val noChainTrap = 3 * inner * inner
                    PracticeProblem(
                        id = "calc3_chain_${a}_${b}_$x0",
                        nodeId = nodeId,
                        topicLabel = "Kalkulus · Lv 3 Tricky (Aturan Rantai)",
                        question = "Jika f(x) = (${a}x + $b)^3, hitung f'($x0).",
                        expectedNumericAnswer = ans.toDouble(),
                        solutionSteps = listOf(
                            "Aturan rantai: f'(x) = 3(${a}x + $b)^2 * d/dx(${a}x + $b) = ${3 * a}(${a}x + $b)^2.",
                            "Substitusi x = $x0: ${3 * a} * (${inner})^2 = ${3 * a} * ${inner * inner} = $ans."
                        ),
                        oralEnglishHint = "Apply the chain rule: differentiate the outer cube and multiply by the inner derivative $a.",
                        examTag = "MEXT Math B · GKS-U POSTECH",
                        trapDiagnostics = listOf(
                            noChainTrap.toDouble() to "Lupa Aturan Rantai! Kamu menurunkan pangkat luar 3(${a}x+$b)^2 = $noChainTrap tetapi lupa mengalikan turunan dalam d/dx(${a}x+$b) = $a."
                        )
                    )
                } else {
                    // Tricky: symmetric odd-function integral trap
                    val a = rng.nextInt(2, 5)
                    val k = rng.nextInt(3, 9)
                    val c = rng.nextInt(2, 6)
                    val ans = 2 * a * c
                    PracticeProblem(
                        id = "calc3_sym_${a}_${k}_$c",
                        nodeId = nodeId,
                        topicLabel = "Kalkulus · Lv 3 Tricky (Integral Fungsi Ganjil)",
                        question = "Hitung integral tentu dari -$a sampai $a untuk fungsi (${k}x^3 + $c) dx.",
                        expectedNumericAnswer = ans.toDouble(),
                        solutionSteps = listOf(
                            "Suku ${k}x^3 adalah fungsi GANJIL, sehingga integralnya pada batas simetris [-$a, $a] tepat bernilai 0.",
                            "Tersisa integral konstanta $c pada panjang interval ($a - (-$a)) = ${2 * a}.",
                            "Hasil = $c * ${2 * a} = $ans."
                        ),
                        oralEnglishHint = "Since ${k}x^3 is an odd function over a symmetric interval [-$a, $a], its integral vanishes, leaving only the constant term integrated over length ${2 * a}.",
                        examTag = "MEXT Math B · GKS-U UNIST",
                        trapDiagnostics = listOf(
                            (a * c).toDouble() to "Panjang interval dari -$a ke $a adalah ${2 * a} (bukan $a)! Kamu lupa menggandakan integral konstanta pada [-$a, $a]."
                        )
                    )
                }
            }
            else -> {
                // Master Lv 4: Optimization / critical point synthesis
                val s = rng.nextInt(5, 13)
                val p = 4 * s
                val maxArea = s * s
                PracticeProblem(
                    id = "calc4_opt_$s",
                    nodeId = nodeId,
                    topicLabel = "Kalkulus · Lv 4 Master (Optimasi Turunan)",
                    question = "Sebuah lahan persegi panjang dipagari kawat sepanjang keliling $p meter. Dengan kalkulus turunan, berapakah LUAS MAKSIMUM yang dapat dicapai (m^2)?",
                    expectedNumericAnswer = maxArea.toDouble(),
                    solutionSteps = listOf(
                        "Keliling 2x + 2y = $p -> y = ${p / 2} - x.",
                        "Luas A(x) = x(${p / 2} - x) = ${p / 2}x - x^2.",
                        "Syarat stasioner A'(x) = ${p / 2} - 2x = 0 -> x = $s, y = $s (A''(x) = -2 < 0 -> maksimum).",
                        "Luas maksimum = $s * $s = $maxArea m^2."
                    ),
                    oralEnglishHint = "Express area A(x) in one variable using the perimeter constraint, set A'(x) = 0, and confirm A''(x) < 0 for a maximum."
                )
            }
        }
    }

    private fun generateSequences(rng: Random, nodeId: String, level: Int): PracticeProblem {
        return when (level) {
            1 -> {
                val a1 = rng.nextInt(2, 10)
                val d = rng.nextInt(2, 7)
                val n = rng.nextInt(6, 12)
                val an = a1 + (n - 1) * d
                PracticeProblem(
                    id = "seq1_${a1}_${d}_$n",
                    nodeId = nodeId,
                    topicLabel = "Barisan · Lv 1 Suku ke-n Aritmetika",
                    question = "Barisan aritmetika memiliki suku pertama a1 = $a1 dan beda d = $d. Tentukan suku ke-$n (a_$n).",
                    expectedNumericAnswer = an.toDouble(),
                    solutionSteps = listOf(
                        "a_n = a1 + (n - 1) * d.",
                        "a_$n = $a1 + (${n - 1}) * $d = $an."
                    ),
                    oralEnglishHint = "Use the arithmetic n-th term formula a_n = a_1 + (n - 1)d."
                )
            }
            2 -> {
                val a1 = rng.nextInt(2, 10)
                val d = rng.nextInt(2, 7)
                val n = rng.nextInt(6, 15)
                val sn = n * (2 * a1 + (n - 1) * d) / 2
                PracticeProblem(
                    id = "seq2_${a1}_${d}_$n",
                    nodeId = nodeId,
                    topicLabel = "Barisan · Lv 2 Jumlah Deret Aritmetika",
                    question = "Barisan aritmetika memiliki suku pertama a1 = $a1 dan beda d = $d. Hitung jumlah $n suku pertama (S_$n).",
                    expectedNumericAnswer = sn.toDouble(),
                    solutionSteps = listOf(
                        "S_n = (n/2) * (2*a1 + (n-1)*d).",
                        "S_$n = ($n/2) * (${2 * a1} + ${(n - 1) * d}) = $sn."
                    ),
                    oralEnglishHint = "Apply the arithmetic series sum formula S_n = n/2 * (2a_1 + (n-1)d)."
                )
            }
            3 -> {
                // Tricky: shifted index + negative common difference
                val a1 = rng.nextInt(30, 55)
                val d = -rng.nextInt(3, 7)
                val a3 = a1 + 2 * d
                val a7 = a1 + 6 * d
                val a10 = a1 + 9 * d
                PracticeProblem(
                    id = "seq3_shift_${a3}_$a7",
                    nodeId = nodeId,
                    topicLabel = "Barisan · Lv 3 Tricky (Indeks Geser & Beda Negatif)",
                    question = "Pada barisan aritmetika diketahui a_3 = $a3 dan a_7 = $a7. Tentukan nilai a_10. (Perhatikan tanda beda d!)",
                    expectedNumericAnswer = a10.toDouble(),
                    solutionSteps = listOf(
                        "Selisih 4 langkah: a_7 - a_3 = 4d -> $a7 - $a3 = ${a7 - a3} -> d = $d (negatif!).",
                        "Dari a_7 ke a_10 maju 3 langkah: a_10 = a_7 + 3d = $a7 + 3($d) = $a10."
                    ),
                    oralEnglishHint = "Compute the negative common difference d = (a_7 - a_3)/4 = $d, then add 3d to a_7 to reach a_10."
                )
            }
            else -> {
                // Master Lv 4: infinite alternating convergent geometric series S_inf = a / (1 - r) with r = -1/2
                val k = rng.nextInt(3, 12)
                val a = 3 * k
                val ans = 2 * k
                PracticeProblem(
                    id = "seq4_inf_$a",
                    nodeId = nodeId,
                    topicLabel = "Barisan · Lv 4 Master (Deret Geometri Tak Hingga)",
                    question = "Hitung jumlah deret geometri tak hingga konvergen: $a - ${a / 2.0} + ${a / 4.0} - ... (rasio r = -1/2).",
                    expectedNumericAnswer = ans.toDouble(),
                    solutionSteps = listOf(
                        "Cek konvergensi: |r| = |-1/2| = 0.5 < 1 sehingga deret konvergen.",
                        "Penyebut adalah 1 - (-1/2) = 3/2, BUKAN 1 - 1/2.",
                        "S_inf = a / (1 - r) = $a / (3/2) = $ans."
                    ),
                    oralEnglishHint = "Because |r| = 1/2 < 1, the series converges to a/(1 - r). Watch the double negative: 1 - (-1/2) = 3/2.",
                    examTag = "MEXT Math B · GKS-U POSTECH",
                    trapDiagnostics = listOf(
                        (2 * a).toDouble() to "Terjebak tanda ganda pada 1 - r! Karena r = -1/2, maka 1 - (-1/2) = 3/2 (bukan 1/2)."
                    )
                )
            }
        }
    }

    private fun generateCombinatorics(rng: Random, nodeId: String, level: Int): PracticeProblem {
        return when (level) {
            1 -> {
                val n = rng.nextInt(5, 9)
                val k = rng.nextInt(2, 4)
                val comb = nCr(n, k)
                PracticeProblem(
                    id = "comb1_${n}_$k",
                    nodeId = nodeId,
                    topicLabel = "Kombinatorika · Lv 1 Kombinasi Dasar",
                    question = "Dari $n kandidat teknik, berapa banyak cara memilih tim beranggotakan $k orang (urutan tidak diperhatikan)?",
                    expectedNumericAnswer = comb.toDouble(),
                    solutionSteps = listOf(
                        "Gunakan kombinasi C($n, $k) = $n! / ($k! * (${n - k})!).",
                        "C($n, $k) = $comb."
                    ),
                    oralEnglishHint = "Since selection order does not matter, compute the binomial coefficient $n choose $k."
                )
            }
            2 -> {
                val n = rng.nextInt(5, 8)
                val perm = n * (n - 1) * (n - 2)
                PracticeProblem(
                    id = "comb2_perm_$n",
                    nodeId = nodeId,
                    topicLabel = "Kombinatorika · Lv 2 Permutasi Peran",
                    question = "Dari $n anggota lab robotika, berapa cara memilih 1 Ketua, 1 Hardware Lead, dan 1 Vision Lead (semua posisi berbeda)?",
                    expectedNumericAnswer = perm.toDouble(),
                    solutionSteps = listOf(
                        "Karena jabatan berbeda, urutan DIPERHATIKAN -> gunakan permutasi P($n, 3).",
                        "P($n, 3) = $n * ${n - 1} * ${n - 2} = $perm."
                    ),
                    oralEnglishHint = "Because each role is distinct, order matters, so multiply $n by ${n - 1} by ${n - 2}."
                )
            }
            3 -> {
                // Tricky: mandatory captain included -> choose remaining k-1 from n-1!
                val n = rng.nextInt(6, 10)
                val k = rng.nextInt(3, 5)
                val ans = nCr(n - 1, k - 1)
                PracticeProblem(
                    id = "comb3_must_${n}_$k",
                    nodeId = nodeId,
                    topicLabel = "Kombinatorika · Lv 3 Tricky (Syarat Wajib)",
                    question = "Dari $n insinyur, dipilih tim berisi $k orang dengan syarat 1 ketua tim tertentu WAJIB masuk. Berapa banyak susunan tim yang mungkin?",
                    expectedNumericAnswer = ans.toDouble(),
                    solutionSteps = listOf(
                        "Karena 1 orang wajib masuk, kurangi total kandidat dan kursi kosong masing-masing 1.",
                        "Kita hanya memilih ${k - 1} orang lagi dari ${n - 1} kandidat tersisa: C(${n - 1}, ${k - 1}).",
                        "C(${n - 1}, ${k - 1}) = $ans."
                    ),
                    oralEnglishHint = "Fix the mandatory member first, which reduces the problem to choosing ${k - 1} remaining members from ${n - 1} candidates."
                )
            }
            else -> {
                // Master Lv 4: complement counting ("minimal 1 spesialis AI")
                val aiCount = rng.nextInt(2, 4)
                val mechCount = rng.nextInt(4, 6)
                val total = aiCount + mechCount
                val team = 3
                val ans = nCr(total, team) - nCr(mechCount, team)
                PracticeProblem(
                    id = "comb4_comp_${aiCount}_$mechCount",
                    nodeId = nodeId,
                    topicLabel = "Kombinatorika · Lv 4 Master (Hitung Komplemen)",
                    question = "Ada $aiCount insinyur AI dan $mechCount insinyur Mekanik. Berapa banyak cara membentuk tim 3 orang yang memuat MINIMAL 1 insinyur AI?",
                    expectedNumericAnswer = ans.toDouble(),
                    solutionSteps = listOf(
                        "Gunakan komplemen: (Minimal 1 AI) = (Semua tim 3 orang) - (Tim tanpa AI sama sekali).",
                        "Semua tim = C($total, 3) = ${nCr(total, 3)}; Tanpa AI = C($mechCount, 3) = ${nCr(mechCount, 3)}.",
                        "Hasil = ${nCr(total, 3)} - ${nCr(mechCount, 3)} = $ans."
                    ),
                    oralEnglishHint = "Use complementary counting: subtract the number of all-mechanical teams from the total number of 3-person teams."
                )
            }
        }
    }

    private fun nCr(n: Int, r: Int): Long {
        if (r < 0 || r > n) return 0L
        val k = minOf(r, n - r)
        var res = 1L
        for (i in 1..k) {
            res = res * (n - k + i) / i
        }
        return res
    }

    private fun generateMatrixVector(rng: Random, nodeId: String, level: Int): PracticeProblem {
        return when (level) {
            1 -> {
                val u1 = rng.nextInt(1, 6)
                val u2 = rng.nextInt(1, 6)
                val v1 = rng.nextInt(1, 6)
                val v2 = rng.nextInt(1, 6)
                val dot = u1 * v1 + u2 * v2
                PracticeProblem(
                    id = "mat1_dot_${u1}_${u2}_${v1}_$v2",
                    nodeId = nodeId,
                    topicLabel = "Vektor · Lv 1 Dot Product 2D",
                    question = "Hitung dot product (perkalian titik) vektor u = ($u1, $u2) dan v = ($v1, $v2).",
                    expectedNumericAnswer = dot.toDouble(),
                    solutionSteps = listOf(
                        "u · v = u1*v1 + u2*v2 = ($u1)($v1) + ($u2)($v2) = ${u1 * v1} + ${u2 * v2} = $dot."
                    ),
                    oralEnglishHint = "Multiply corresponding components and add them together: u1*v1 + u2*v2."
                )
            }
            2 -> {
                if (rng.nextInt(2) == 0) {
                    val a = rng.nextInt(1, 6)
                    val b = rng.nextInt(1, 5)
                    val c = rng.nextInt(1, 5)
                    val d = rng.nextInt(2, 7)
                    val det = a * d - b * c
                    PracticeProblem(
                        id = "mat2_det_${a}_${b}_${c}_$d",
                        nodeId = nodeId,
                        topicLabel = "Matriks · Lv 2 Determinan 2x2",
                        question = "Hitung determinan matriks A = [[$a, $b], [$c, $d]].",
                        expectedNumericAnswer = det.toDouble(),
                        solutionSteps = listOf(
                            "det(A) = ad - bc = ($a)($d) - ($b)($c) = $det.",
                            "Matriks punya invers jika dan hanya jika det(A) != 0."
                        ),
                        oralEnglishHint = "The determinant of a 2x2 matrix is ad - bc.",
                        examTag = "SH Debrecen CS · GKS-U UNIST",
                        trapDiagnostics = listOf(
                            (a * d + b * c).toDouble() to "Rumus determinan adalah ad - bc (DIKURANG, bukan ditambah +bc)."
                        )
                    )
                } else {
                    // Orthogonal vectors u . v = 0 (Robotics/CV staple)
                    val m = rng.nextInt(2, 5)
                    val u2 = rng.nextInt(2, 6)
                    val v1 = rng.nextInt(2, 5)
                    val u1 = m * v1
                    val kAns = -(u1 * v1) / u2.toDouble()
                    // Pick u2 dividing u1*v1 cleanly
                    val u1Clean = u2 * m
                    val kClean = -(u1Clean * v1) / u2
                    PracticeProblem(
                        id = "mat2_orth_${u1Clean}_${u2}_$v1",
                        nodeId = nodeId,
                        topicLabel = "Vektor · Lv 2 Vektor Tegak Lurus (Ortogonal)",
                        question = "Tentukan nilai k agar vektor u = ($u1Clean, $u2) dan v = ($v1, k) saling TEGAK LURUS (ortogonal).",
                        expectedNumericAnswer = kClean.toDouble(),
                        solutionSteps = listOf(
                            "Syarat dua vektor tegak lurus: dot product u . v = 0.",
                            "($u1Clean)($v1) + ($u2)(k) = 0 -> ${u2}k = -${u1Clean * v1}.",
                            "k = $kClean."
                        ),
                        oralEnglishHint = "Two vectors are orthogonal precisely when their dot product equals zero: u1*v1 + u2*k = 0.",
                        examTag = "SH Debrecen CS · Robotics CV",
                        trapDiagnostics = listOf(
                            (-kClean).toDouble() to "Tanda minus terbalik saat memindahkan ${u1Clean * v1} ke ruas kanan!"
                        )
                    )
                }
            }
            3 -> {
                // Tricky: Singular matrix parameter trap (det = 0)
                val c = rng.nextInt(2, 5)
                val m = rng.nextInt(2, 5)
                val a = c * m
                val d = rng.nextInt(2, 6)
                val k = m * d
                PracticeProblem(
                    id = "mat3_sing_${a}_${c}_$d",
                    nodeId = nodeId,
                    topicLabel = "Matriks · Lv 3 Tricky (Matriks Singular)",
                    question = "Tentukan nilai k agar matriks A = [[$a, k], [$c, $d]] TIDAK memiliki invers (singular).",
                    expectedNumericAnswer = k.toDouble(),
                    solutionSteps = listOf(
                        "Syarat matriks tidak punya invers adalah det(A) = 0.",
                        "det(A) = ($a)($d) - (k)($c) = 0 -> ${c}k = ${a * d}.",
                        "k = ${a * d} / $c = $k."
                    ),
                    oralEnglishHint = "A matrix is singular (non-invertible) precisely when its determinant equals zero: ad - kc = 0.",
                    examTag = "SH Debrecen CS · MEXT Math B"
                )
            }
            else -> {
                // Master Lv 4: scaling determinant trap det(s * A) = s^2 * det(A) for 2x2!
                val detA = rng.nextInt(2, 7)
                val s = rng.nextInt(2, 5)
                val ans = s * s * detA
                PracticeProblem(
                    id = "mat4_scale_${s}_$detA",
                    nodeId = nodeId,
                    topicLabel = "Matriks · Lv 4 Master (Sifat det(cA))",
                    question = "Diketahui A adalah matriks 2x2 dengan det(A) = $detA. Berapakah nilai det(${s}A)?",
                    expectedNumericAnswer = ans.toDouble(),
                    solutionSteps = listOf(
                        "Untuk matriks n x n, setiap baris dikali skalar $s sehingga det(${s}A) = ${s}^n * det(A).",
                        "Karena matriks 2x2 (n = 2), faktor skalanya adalah ${s}^2 = ${s * s}.",
                        "det(${s}A) = ${s * s} * $detA = $ans."
                    ),
                    oralEnglishHint = "Scaling an n-by-n matrix by c multiplies its determinant by c^n, so for a 2x2 matrix det(${s}A) = ${s}^2 * det(A).",
                    examTag = "MEXT Math B · GKS-U POSTECH",
                    trapDiagnostics = listOf(
                        (s * detA).toDouble() to "Jebakan dimensi matriks! Untuk matriks 2x2, det(${s}A) = ${s}^2 * det(A), BUKAN ${s} * det(A)."
                    )
                )
            }
        }
    }

    private fun generateLogic(rng: Random, nodeId: String, level: Int): PracticeProblem {
        val pick = when (level) {
            1 -> Triple(
                "Pernyataan: 'Jika sistem stabil, maka error menuju nol' (P -> Q). Apa bentuk kontraposisinya?",
                listOf("jika error tidak menuju nol maka sistem tidak stabil", "~q -> ~p", "not q implies not p"),
                "Kontraposisi dari P -> Q adalah ~Q -> ~P (keduanya selalu ekuivalen secara logis)."
            )
            2 -> Triple(
                "Negasi dari pernyataan berkuantor 'Untuk semua x bilangan real, f(x) > 0' adalah...",
                listOf("ada x sehingga f(x) <= 0", "terdapat x sehingga f(x) <= 0", "exists x such that f(x) <= 0"),
                "Negasi kuantor universal (untuk semua) menjadi kuantor eksistensial (terdapat) dengan predikat dinegasikan (f(x) <= 0)."
            )
            3 -> Triple(
                "Menurut Hukum De Morgan, negasi dari 'Sensor aktif DAN baterai penuh' (~(P and Q)) adalah...",
                listOf("sensor tidak aktif atau baterai tidak penuh", "~p atau ~q", "~p or ~q", "not p or not q"),
                "Hukum De Morgan: ~(P dan Q) ekuivalen dengan (~P ATAU ~Q). Jebakan umum adalah tetap memakai kata DAN."
            )
            else -> Triple(
                "Jika implikasi P -> Q bernilai benar, apakah P disebut syarat CUKUP atau syarat PERLU bagi Q? (Jawab: cukup / sufficient)",
                listOf("cukup", "syarat cukup", "sufficient", "sufficient condition"),
                "Dalam P -> Q, P adalah syarat CUKUP (sufficient) bagi Q, sedangkan Q adalah syarat PERLU (necessary) bagi P."
            )
        }
        return PracticeProblem(
            id = "log_L${level}_${rng.nextInt(10000)}",
            nodeId = nodeId,
            topicLabel = "Logika · ${MasteryLevel.fromLevel(level).fullLabel}",
            question = pick.first,
            expectedNumericAnswer = null,
            acceptedTextAnswers = pick.second,
            solutionSteps = listOf(pick.third),
            oralEnglishHint = when (level) {
                1 -> "The contrapositive of P implies Q flips and negates both parts: if not Q, then not P."
                2 -> "To negate a universal statement 'for all x, f(x) > 0', switch to 'there exists x' and negate the inequality to f(x) <= 0."
                3 -> "By De Morgan's Law, the negation of 'P and Q' flips the conjunction into a disjunction: 'not P or not Q'."
                else -> "In a true implication P implies Q, P is a sufficient condition for Q, while Q is a necessary condition for P."
            },
            hints = when (level) {
                1 -> listOf(
                    "Konsep Kontraposisi: Implikasi P -> Q selalu ekuivalen dengan membalik posisi P dan Q sekaligus menegasi keduanya.",
                    "Identifikasi P = 'sistem stabil' dan Q = 'error menuju nol'. Mulailah dari negasi Q terlebih dahulu.",
                    "Cek bentuk akhir: gunakan format 'Jika [negasi Q], maka [negasi P]' atau simbol '~Q -> ~P'."
                )
                2 -> listOf(
                    "Konsep Kuantor: Negasi dari kuantor universal ('Untuk semua') berubah menjadi kuantor eksistensial ('Terdapat / Ada').",
                    "Selain mengubah kuantor, predikat ketaksamaan '> 0' juga WAJIB ikut dinegasikan.",
                    "Cek jebakan: negasi dari '>' BUKAN '<', melainkan '<=' (kurang dari atau sama dengan)."
                )
                3 -> listOf(
                    "Konsep De Morgan: Negasi menembus tanda kurung dan membalik penghubung logika di dalamnya.",
                    "Penghubung 'DAN' berubah menjadi 'ATAU', dan masing-masing pernyataan P serta Q dinegasikan.",
                    "Cek jebakan: jangan tetap menulis kata 'DAN'; jawab dengan '~P atau ~Q' atau kalimat setara."
                )
                else -> listOf(
                    "Konsep Implikasi: Jika P -> Q benar, terjadinya P sudah menjamin Q pasti terjadi.",
                    "Bedakan dua arah: kondisi yang menjamin akibat disebut 'syarat cukup', sedangkan akibat yang wajib ada disebut 'syarat perlu'.",
                    "Cek ulang posisi P pada panah P -> Q (P berada di ruas kiri panah)."
                )
            },
            examTag = "SH Debrecen CS · Discrete Logic"
        )
    }

    private fun generatePhysics(rng: Random, nodeId: String, level: Int): PracticeProblem {
        return when (level) {
            1 -> {
                if (rng.nextInt(2) == 0) {
                    val v0 = rng.nextInt(2, 10)
                    val a = rng.nextInt(2, 6)
                    val t = rng.nextInt(2, 7)
                    val v = v0 + a * t
                    PracticeProblem(
                        id = "phys1_vel_${v0}_${a}_$t",
                        nodeId = nodeId,
                        topicLabel = "Fisika · Lv 1 Kinematika Dasar",
                        question = "Sebuah rover melaju dari kecepatan awal v0 = $v0 m/s dengan percepatan konstan a = $a m/s^2 selama $t detik. Berapa kecepatan akhirnya (m/s)?",
                        expectedNumericAnswer = v.toDouble(),
                        solutionSteps = listOf(
                            "Gunakan rumus GLBB: v = v0 + a * t.",
                            "v = $v0 + ($a * $t) = $v m/s."
                        ),
                        oralEnglishHint = "Under constant acceleration, final velocity equals initial velocity plus acceleration times time."
                    )
                } else {
                    val m = rng.nextInt(2, 8)
                    val v = rng.nextInt(4, 10)
                    val ke = 0.5 * m * v * v
                    PracticeProblem(
                        id = "phys1_ke_${m}_$v",
                        nodeId = nodeId,
                        topicLabel = "Fisika · Lv 1 Energi Kinetik",
                        question = "Sebuah drone bermassa $m kg bergerak dengan kecepatan $v m/s. Berapa energi kinetiknya (dalam Joule)?",
                        expectedNumericAnswer = ke,
                        solutionSteps = listOf(
                            "Rumus energi kinetik: Ek = 1/2 * m * v^2.",
                            "Ek = 0.5 * $m * ${v * v} = $ke J."
                        ),
                        oralEnglishHint = "Kinetic energy equals one-half mass times velocity squared."
                    )
                }
            }
            2 -> {
                when (rng.nextInt(3)) {
                    0 -> {
                        val m = rng.nextInt(2, 9)
                        val fDrive = rng.nextInt(20, 45)
                        val fFriction = rng.nextInt(4, 14)
                        val netF = fDrive - fFriction
                        val accel = netF.toDouble() / m.toDouble()
                        PracticeProblem(
                            id = "phys2_newt_${m}_${fDrive}_$fFriction",
                            nodeId = nodeId,
                            topicLabel = "Fisika · Lv 2 Hukum Newton II",
                            question = "Motor mendorong rover bermassa $m kg dengan gaya $fDrive N melawan gaya gesek $fFriction N. Hitung percepatan rover (m/s^2).",
                            expectedNumericAnswer = accel,
                            solutionSteps = listOf(
                                "Hitung gaya resultan: F_net = F_dorong - F_gesek = $fDrive - $fFriction = $netF N.",
                                "Terapkan Hukum Newton II: a = F_net / m = $netF / $m = ${"%.2f".format(accel)} m/s^2."
                            ),
                            oralEnglishHint = "Subtract friction from the driving force to find net force, then divide by mass.",
                            examTag = "MEXT Physics · GKS-U Engineering",
                            trapDiagnostics = listOf(
                                (fDrive.toDouble() / m.toDouble()) to "Kamu lupa mengurangi gaya gesek $fFriction N sebelum membagi dengan massa!"
                            )
                        )
                    }
                    1 -> {
                        val kp = rng.nextInt(2, 7)
                        val setpoint = rng.nextInt(15, 35)
                        val measured = rng.nextInt(5, setpoint - 2)
                        val err = setpoint - measured
                        val u = kp * err
                        PracticeProblem(
                            id = "phys2_pid_${kp}_${setpoint}_$measured",
                            nodeId = nodeId,
                            topicLabel = "Kontrol · Lv 2 Aksi Proporsional (PID)",
                            question = "Kontroler PID dengan gain Kp = $kp menjaga sudut drone di setpoint $setpoint derajat, sedangkan sensor IMU membaca $measured derajat. Berapakah sinyal kontrol proporsional u_P?",
                            expectedNumericAnswer = u.toDouble(),
                            solutionSteps = listOf(
                                "Hitung error sudut: e(t) = setpoint - measured = $setpoint - $measured = $err.",
                                "u_P = Kp * e(t) = $kp * $err = $u."
                            ),
                            oralEnglishHint = "Multiply the tracking error (setpoint minus measurement) by the proportional gain Kp.",
                            examTag = "Robotics Control · GKS-U UNIST"
                        )
                    }
                    else -> {
                        // Ohm's Law & Electrical Power P = V^2 / R (MEXT Physics / EE foundation)
                        val r = listOf(4, 6, 8, 12)[rng.nextInt(4)]
                        val iAmp = rng.nextInt(2, 5)
                        val vVolt = iAmp * r
                        val power = vVolt * iAmp
                        PracticeProblem(
                            id = "phys2_pwr_${vVolt}_$r",
                            nodeId = nodeId,
                            topicLabel = "Fisika Listrik · Lv 2 Daya & Hukum Ohm",
                            question = "Sebuah aktuator dengan hambatan R = $r Ohm dihubungkan ke sumber tegangan V = $vVolt Volt. Berapa daya listrik yang diserap (Watt)?",
                            expectedNumericAnswer = power.toDouble(),
                            solutionSteps = listOf(
                                "Arus listrik I = V / R = $vVolt / $r = $iAmp Ampere.",
                                "Daya listrik P = V * I = V^2 / R = $vVolt * $iAmp = $power Watt."
                            ),
                            oralEnglishHint = "Compute current I = V/R, then multiply by voltage using P = V*I (or directly V^2/R).",
                            examTag = "MEXT Physics · EE Robotics",
                            trapDiagnostics = listOf(
                                iAmp.toDouble() to "Nilai $iAmp adalah arus listrik I (Ampere), bukan daya P! Kalikan lagi dengan tegangan V = $vVolt."
                            )
                        )
                    }
                }
            }
            3 -> {
                if (rng.nextInt(2) == 0) {
                    // Tricky: km/h -> m/s unit conversion trap!
                    val v0ms = listOf(5, 10, 15)[rng.nextInt(3)]
                    val deltaMs = listOf(10, 15, 20)[rng.nextInt(3)]
                    val v1ms = v0ms + deltaMs
                    val v0Kmh = (v0ms * 3.6).toInt()
                    val v1Kmh = (v1ms * 3.6).toInt()
                    val t = 5
                    val ans = deltaMs.toDouble() / t.toDouble()
                    val noConvTrap = (v1Kmh - v0Kmh).toDouble() / t.toDouble()
                    PracticeProblem(
                        id = "phys3_unit_${v0Kmh}_$v1Kmh",
                        nodeId = nodeId,
                        topicLabel = "Fisika · Lv 3 Tricky (Konversi Satuan SI)",
                        question = "Mobil otonom mempercepat dari $v0Kmh km/jam menjadi $v1Kmh km/jam dalam $t detik. Hitung percepatannya dalam m/s^2.",
                        expectedNumericAnswer = ans,
                        solutionSteps = listOf(
                            "Konversi kecepatan ke satuan SI (m/s) dengan membagi 3.6: v0 = $v0ms m/s, v1 = $v1ms m/s.",
                            "a = ($v1ms - $v0ms) / $t = $ans m/s^2."
                        ),
                        oralEnglishHint = "Convert both velocities from km/h to m/s by dividing by 3.6 before dividing the change in velocity by time.",
                        examTag = "MEXT Physics · GKS-U POSTECH",
                        trapDiagnostics = listOf(
                            noConvTrap to "Terjebak konversi satuan! Kamu membagi selisih km/jam langsung dengan detik tanpa mengubah km/jam -> m/s (bagi 3.6)."
                        )
                    )
                } else {
                    // Tricky: Parallel resistors (1/R_eq = 1/R1 + 1/R2)
                    val pairs = listOf(Triple(6, 3, 2), Triple(12, 4, 3), Triple(15, 10, 6), Triple(20, 5, 4))
                    val (r1, r2, req) = pairs[rng.nextInt(pairs.size)]
                    PracticeProblem(
                        id = "phys3_par_${r1}_$r2",
                        nodeId = nodeId,
                        topicLabel = "Fisika Listrik · Lv 3 Tricky (Resistor Paralel)",
                        question = "Dua resistor $r1 Ohm dan $r2 Ohm dirangkai PARALEL pada papan sensor. Berapa hambatan pengganti totalnya (Ohm)?",
                        expectedNumericAnswer = req.toDouble(),
                        solutionSteps = listOf(
                            "Untuk rangkaian paralel: 1/R_eq = 1/R1 + 1/R2, atau R_eq = (R1 * R2) / (R1 + R2).",
                            "R_eq = (${r1 * r2}) / (${r1 + r2}) = $req Ohm."
                        ),
                        oralEnglishHint = "For two parallel resistors, compute the product divided by the sum: (R1 * R2)/(R1 + R2).",
                        examTag = "MEXT Physics · EE Robotics",
                        trapDiagnostics = listOf(
                            (r1 + r2).toDouble() to "Jebakan rangkaian seri! Menjumlahkan $r1 + $r2 adalah rumus SERI; untuk PARALEL pakai (R1*R2)/(R1+R2)."
                        )
                    )
                }
            }
            else -> {
                if (rng.nextInt(2) == 0) {
                    // Master Lv 4: Inelastic collision momentum conservation
                    val m1 = rng.nextInt(2, 6)
                    val m2 = rng.nextInt(2, 6)
                    val vf = rng.nextInt(2, 6)
                    val v1 = vf * (m1 + m2) / m1.toDouble()
                    // Ensure clean integer v1 by picking m2 = k * m1
                    val mult = rng.nextInt(1, 4)
                    val m2Clean = m1 * mult
                    val v1Clean = vf * (1 + mult)
                    PracticeProblem(
                        id = "phys4_mom_${m1}_${m2Clean}_$v1Clean",
                        nodeId = nodeId,
                        topicLabel = "Fisika · Lv 4 Master (Kekekalan Momentum)",
                        question = "Rover bermassa $m1 kg melaju $v1Clean m/s lalu menumbuk dan menempel pada muatan diam bermassa $m2Clean kg (tumbukan tidak lenting sama sekali). Berapa kecepatan gabungan setelah tumbukan (m/s)?",
                        expectedNumericAnswer = vf.toDouble(),
                        solutionSteps = listOf(
                            "Momentum kekal (meski energi kinetik berkurang): m1*v1 + 0 = (m1 + m2) * v'.",
                            "($m1)($v1Clean) = (${m1 + m2Clean}) * v' -> v' = ${m1 * v1Clean} / ${m1 + m2Clean} = $vf m/s."
                        ),
                        oralEnglishHint = "Apply conservation of linear momentum for a completely inelastic collision: m1*v1 = (m1 + m2)*v_final."
                    )
                } else {
                    // Master Lv 4: Conservation of mechanical energy h -> v
                    val vTarget = listOf(10, 20, 30)[rng.nextInt(3)]
                    val h = (vTarget * vTarget) / 20 // since g = 10 -> v^2 = 2*10*h = 20*h
                    PracticeProblem(
                        id = "phys4_eng_$h",
                        nodeId = nodeId,
                        topicLabel = "Fisika · Lv 4 Master (Kekekalan Energi)",
                        question = "Sebuah sensor jatuh bebas tanpa kecepatan awal dari ketinggian $h meter (g = 10 m/s^2, abaikan gesekan udara). Berapa kelajuannya tepat saat menyentuh tanah (m/s)?",
                        expectedNumericAnswer = vTarget.toDouble(),
                        solutionSteps = listOf(
                            "Energi potensial berubah menjadi energi kinetik: m*g*h = 1/2 * m * v^2 (massa m saling meniadakan).",
                            "v = sqrt(2 * g * h) = sqrt(2 * 10 * $h) = sqrt(${vTarget * vTarget}) = $vTarget m/s."
                        ),
                        oralEnglishHint = "By conservation of mechanical energy, mass cancels out and v = sqrt(2*g*h)."
                    )
                }
            }
        }
    }

    private val ieltsSpeakingBank = listOf(
        IeltsSpeakingPrompt(
            id = "ielts_p1_1",
            part = "Part 1",
            topic = "Study & Technology",
            prompt = "What subject do you find most challenging right now, and how are you improving in it?",
            prepOutline = listOf(
                "Point: Sebutkan 1 subjek (mis. calculus / physics) dengan jujur.",
                "Reason: Jelaskan bagian spesifik yang menantang (kecepatan / pembuktian).",
                "Example: Ceritakan rutinitas latihan harianmu (Canvas + menjelaskan lisan).",
                "Link: Tutup dengan progres kecil yang mulai terasa."
            ),
            bridgePhrases = listOf(
                "To be honest, the most challenging subject for me right now is...",
                "What makes it tricky is that...",
                "To overcome this, I have started practicing..."
            )
        ),
        IeltsSpeakingPrompt(
            id = "ielts_p1_2",
            part = "Part 1",
            topic = "Daily Routine & Focus",
            prompt = "How do you stay focused when studying for a difficult exam?",
            prepOutline = listOf(
                "Point: Sebut metode fokusmu (blok Pomodoro 50 menit + blokir distraksi).",
                "Reason: Mengapa cara ini cocok untuk otakmu (tenang, tidak multitasking).",
                "Example: Ceritakan 1 sesi belajar pagi/malam yang efektif."
            ),
            bridgePhrases = listOf(
                "I rely heavily on structured focus blocks because...",
                "For instance, before starting a math session, I...",
                "As a result, my retention is noticeably higher."
            )
        ),
        IeltsSpeakingPrompt(
            id = "ielts_p2_1",
            part = "Part 2",
            topic = "Cue Card · Engineering Project",
            prompt = "Describe a technical project or problem you solved that made you proud. You should say: what the problem was, what steps you took, what obstacle appeared, and why it mattered to you.",
            prepOutline = listOf(
                "1. Context (15s): Nama proyek/masalah (mis. IMU filter atau sistem kontrol).",
                "2. Steps (30s): Langkah teknis berurutan ('First... Then...').",
                "3. Obstacle & Fix (30s): Bug/hambatan terbesar dan cara mengatasinya.",
                "4. Reflection (20s): Pelajaran yang membuatmu makin mantap ke teknik."
            ),
            bridgePhrases = listOf(
                "I would like to talk about a technical challenge I worked on...",
                "At the beginning, the main obstacle was...",
                "After testing several approaches, I realized that...",
                "Looking back, this experience mattered because..."
            )
        ),
        IeltsSpeakingPrompt(
            id = "ielts_p2_2",
            part = "Part 2",
            topic = "Cue Card · Skill You Are Building",
            prompt = "Describe a skill you are currently working hard to master. You should say: what the skill is, why you need it, how you practice it every week, and what progress you expect in six months.",
            prepOutline = listOf(
                "1. Skill: Menjelaskan konsep matematika/robotika secara terstruktur dalam bahasa Inggris.",
                "2. Why: Syarat wawancara beasiswa dan kuliah teknik internasional.",
                "3. Routine: Latihan soal + rekam suara 15 menit + menulis akademik.",
                "4. 6-month target: Lancar tanpa jeda panjang & IELTS naik."
            ),
            bridgePhrases = listOf(
                "A skill I am deliberately building right now is...",
                "It is essential for my academic goal because...",
                "Every week, I dedicate focused blocks to..."
            )
        ),
        IeltsSpeakingPrompt(
            id = "ielts_p3_1",
            part = "Part 3",
            topic = "Academic Discussion · Robotics & AI",
            prompt = "In your view, why do autonomous robots still struggle in unpredictable real-world environments compared to controlled factories?",
            prepOutline = listOf(
                "Point: Lingkungan nyata penuh noise sensor & kondisi tak terduga.",
                "Mechanism: Di pabrik, pencahayaan & posisi objek konstan; di luar berubah cepat.",
                "Example: Drone/rover perlu sensor fusion (kamera + IMU) & kontrol real-time.",
                "Nuance: Namun kemajuan algoritma persepsi perlahan memperkecil celah ini."
            ),
            bridgePhrases = listOf(
                "That is an interesting question. I think the core difference lies in...",
                "In a controlled factory, variables are predictable, whereas in the real world...",
                "For example, an autonomous drone must handle..."
            )
        ),
        IeltsSpeakingPrompt(
            id = "ielts_p3_2",
            part = "Part 3",
            topic = "Academic Discussion · Studying Abroad",
            prompt = "What qualities help international students succeed in rigorous science and engineering degrees?",
            prepOutline = listOf(
                "Point: Kombinasi fondasi matematika kuat & ketahanan belajar mandiri.",
                "Reason: Kuliah teknik menuntut pemahaman konsep, bukan hafalan rumus.",
                "Example: Kemampuan mendiskusikan masalah di lab dalam bahasa Inggris.",
                "Link: Konsistensi harian jauh lebih menentukan daripada bakat sesaat."
            ),
            bridgePhrases = listOf(
                "From my perspective, two qualities stand out...",
                "Firstly, strong mathematical fundamentals allow students to...",
                "Equally important is the ability to communicate technical ideas clearly..."
            )
        )
    )

    fun nextIeltsSpeakingPrompt(seenIds: Set<String>, seed: Long = System.nanoTime()): IeltsSpeakingPrompt {
        val unseen = ieltsSpeakingBank.filter { it.id !in seenIds }
        val pool = if (unseen.isNotEmpty()) unseen else ieltsSpeakingBank
        return pool[Random(seed).nextInt(pool.size)]
    }

    private val interviewBank = listOf(
        InterviewPrompt("int_1", "Core", "Tell me about yourself in 60 seconds without repeating your CV.", listOf("Fokus minat Perception & Autonomy", "Satu proyek nyata", "Kenapa siap kuliah S1")),
        InterviewPrompt("int_2", "Domain", "Why Perception and Autonomy Engineering instead of general IT?", listOf("Jembatan fisika/kontrol ke AI/CV", "Contoh masalah dunia nyata seperti robot/drone")),
        InterviewPrompt("int_3", "Trap", "Why Hungary / Korea / Turkiye instead of studying in Singapore or Indonesia?", listOf("Alasan kurikulum spesifik (mis. Image Processing Debrecen)", "Bukan pujian kosong")),
        InterviewPrompt("int_4", "Consistency", "Why this university specifically, and how does it match your study plan?", listOf("Sebut nama mata kuliah nyata dari kurikulum kampus")),
        InterviewPrompt("int_5", "Technical", "Explain what Sensor Fusion is and why an IMU alone drifts over time.", listOf("Bias gyroscope/accelerometer terintegrasi", "Kalman/Complementary filter menggabungkan sensor")),
        InterviewPrompt("int_6", "Technical", "Explain Computer Vision vs generic Machine Learning in robotics.", listOf("Camera calibration, feature extraction, homography, SLAM", "Real-time constraint")),
        InterviewPrompt("int_7", "Technical", "What does a PID controller do? Explain P, I, and D intuitively.", listOf("P = error sekarang, I = akumulasi error, D = redaman laju error")),
        InterviewPrompt("int_8", "Portfolio", "Walk me through the hardest bug you fixed in your robotics/CV code.", listOf("Masalah konkret, metode debugging, metrik perbaikan")),
        InterviewPrompt("int_9", "Future", "What is your 5 to 10 year plan after graduating S1?", listOf("S2/R&D di control/vision, kontribusi lab/industri di Indonesia")),
        InterviewPrompt("int_10", "Resilience", "How do you handle failing a technical exam or scholarship cycle?", listOf("Evaluasi gate objektif, iterasi terukur, tetap membangun expertise"))
    )

    fun nextVariedInterviewPrompt(seenIds: Set<String>, seed: Long = System.nanoTime()): InterviewPrompt {
        val unseen = interviewBank.filter { it.id !in seenIds }
        val pool = if (unseen.isNotEmpty()) unseen else interviewBank
        return pool[Random(seed).nextInt(pool.size)]
    }
}
