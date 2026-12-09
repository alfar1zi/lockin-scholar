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
    val adaptiveTip: String = ""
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
        seed: Long = System.nanoTime()
    ): PracticeProblem {
        val targetNode = preferredNodeId?.takeIf { it.isNotBlank() } ?: report.weakestNodeId
        val raw = generateMathOrPhysicsProblem(targetNode, seed, report.recommendedDifficulty)
        val extraTip = report.coachingRules.firstOrNull() ?: report.adaptiveFocusNote
        return raw.copy(
            question = raw.question,
            difficulty = report.recommendedDifficulty,
            adaptiveTip = extraTip
        )
    }

    fun generateMathOrPhysicsProblem(
        nodeId: String,
        seed: Long = System.nanoTime(),
        difficulty: String = "STANDARD"
    ): PracticeProblem {
        val rng = Random(seed)
        val raw = when (nodeId) {
            "math_b1_algebra" -> generateAlgebra(rng, nodeId, difficulty)
            "math_b2_functions" -> generateFunctions(rng, nodeId, difficulty)
            "math_b3_trig" -> generateTrig(rng, nodeId)
            "math_b4_calculus" -> generateCalculus(rng, nodeId)
            "math_b5_sequences" -> generateSequences(rng, nodeId)
            "math_b6_combinatorics" -> generateCombinatorics(rng, nodeId)
            "math_b7_matrices_vectors" -> generateMatrixVector(rng, nodeId)
            "math_b8_logic" -> generateLogic(rng, nodeId)
            "phys_mext_core" -> generatePhysics(rng, nodeId)
            else -> generateAlgebra(rng, "math_b1_algebra", difficulty)
        }
        return enrichScaffolding(raw.copy(id = "${raw.id}_${rng.nextInt(100000)}"))
    }

    private fun enrichScaffolding(p: PracticeProblem): PracticeProblem {
        val autoHints = if (p.hints.isNotEmpty()) p.hints else listOf(
            "Konsep inti: ${p.solutionSteps.firstOrNull() ?: "Identifikasi besaran diketahui dan rumus utamanya."}",
            "Langkah awal: ${p.solutionSteps.getOrNull(1) ?: "Substitusikan angka perlahan satu baris per transformasi di Canvas."}",
            "Versi Inggris: ${p.oralEnglishHint}"
        )
        val autoFrame = if (p.speakingFrame.isNotEmpty()) p.speakingFrame else listOf(
            "1. Buka (Identifikasi): 'First, let me identify the given equation/values for ${p.topicLabel}.'",
            "2. Langkah (Metode): '${p.oralEnglishHint}'",
            "3. Tutup (Verifikasi): 'Therefore, substituting the values gives the final result, which satisfies the condition.'"
        )
        return p.copy(hints = autoHints, speakingFrame = autoFrame)
    }

    private fun generateAlgebra(rng: Random, nodeId: String, difficulty: String = "STANDARD"): PracticeProblem {
        val isBeginner = difficulty == "ZERO_START" || difficulty == "FOUNDATION"
        val variant = if (isBeginner) rng.nextInt(2) else rng.nextInt(3)
        return when (variant) {
            0 -> {
                val r1 = rng.nextInt(1, if (isBeginner) 4 else 7)
                val r2 = rng.nextInt(r1 + 1, if (isBeginner) 7 else 10)
                val b = -(r1 + r2)
                val c = r1 * r2
                PracticeProblem(
                    id = "alg_${r1}_${r2}_${rng.nextInt(1000)}",
                    nodeId = nodeId,
                    topicLabel = "Aljabar: Akar Kuadrat",
                    question = "Tentukan jumlah dari semua akar real persamaan x^2 - ${-b}x + $c = 0, lalu jelaskan diskriminannya secara lisan.",
                    expectedNumericAnswer = (r1 + r2).toDouble(),
                    solutionSteps = listOf(
                        "Faktorkan: (x - $r1)(x - $r2) = 0",
                        "Akar-akarnya adalah x1 = $r1 dan x2 = $r2",
                        "Cek diskriminan D = (${b})^2 - 4(1)($c) = ${b * b - 4 * c} > 0 (dua akar real berbeda)",
                        "Jumlah akar = -b/a = ${r1 + r2}"
                    ),
                    oralEnglishHint = "Since the discriminant D = b^2 - 4ac is positive, there are two distinct real roots. By Vieta's formulas, their sum is -b/a."
                )
            }
            1 -> {
                val a = rng.nextInt(2, 6)
                val x = rng.nextInt(2, 9)
                val rhs = a * x + rng.nextInt(3, 12)
                val b = rhs - a * x
                PracticeProblem(
                    id = "alg_sys_${a}_${x}_${rng.nextInt(1000)}",
                    nodeId = nodeId,
                    topicLabel = "Aljabar: Sistem Linear",
                    question = "Jika ${a}x + y = ${a * x + b} dan x - y = ${x - b}, berapakah nilai x?",
                    expectedNumericAnswer = x.toDouble(),
                    solutionSteps = listOf(
                        "Jumlahkan kedua persamaan: (${a}x + y) + (x - y) = ${(a * x + b) + (x - b)}",
                        "${a + 1}x = ${(a + 1) * x}",
                        "x = $x"
                    ),
                    oralEnglishHint = "Let me start by eliminating y. Adding the two linear equations directly cancels y and yields ${(a + 1)}x = ${(a + 1) * x}."
                )
            }
            else -> {
                val base = rng.nextInt(2, 5)
                val p = rng.nextInt(2, 5)
                val k = rng.nextInt(1, 5)
                val target = base.toDouble().pow(p).toInt()
                PracticeProblem(
                    id = "alg_exp_${base}_${p}_${rng.nextInt(1000)}",
                    nodeId = nodeId,
                    topicLabel = "Eksponen & Persamaan",
                    question = "Selesaikan untuk x: $base^(2x - $k) = ${target * base * base}",
                    expectedNumericAnswer = (p + 2 + k) / 2.0,
                    solutionSteps = listOf(
                        "Tulis ruas kanan sebagai perpangkatan berbasis $base: $base^${p + 2}",
                        "Samakan eksponen: 2x - $k = ${p + 2}",
                        "2x = ${p + 2 + k}, sehingga x = ${(p + 2 + k) / 2.0}"
                    ),
                    oralEnglishHint = "First rewrite both sides with the same base $base, then equate the exponents."
                )
            }
        }
    }

    private fun generateFunctions(rng: Random, nodeId: String, difficulty: String = "STANDARD"): PracticeProblem {
        val isBeginner = difficulty == "ZERO_START" || difficulty == "FOUNDATION"
        val variant = if (isBeginner) 0 else rng.nextInt(3)
        if (variant == 1) {
            val h = rng.nextInt(1, 8)
            val k = rng.nextInt(2, 12)
            val a = rng.nextInt(2, 6)
            val x = h + rng.nextInt(1, 5)
            val fx = a * (x - h) * (x - h) + k
            return PracticeProblem(
                id = "fn_quad_${a}_${h}_${k}_$x",
                nodeId = nodeId,
                topicLabel = "Fungsi Kuadrat & Nilai Minimum",
                question = "Diberikan f(x) = $a(x - $h)^2 + $k. Berapakah nilai minimum fungsi f(x) pada bilangan real? (cek juga f($x) = $fx)",
                expectedNumericAnswer = k.toDouble(),
                solutionSteps = listOf(
                    "Karena $a > 0 dan (x - $h)^2 >= 0 untuk semua x real, nilai minimum tercapai saat x = $h.",
                    "f($h) = $a(0)^2 + $k = $k."
                ),
                oralEnglishHint = "Since the squared term is non-negative and the leading coefficient is positive, the minimum occurs at vertex x = $h, giving $k."
            )
        }
        val m = rng.nextInt(2, if (isBeginner) 6 else 9)
        val c = rng.nextInt(1, 12)
        val y = m * rng.nextInt(2, 10) + c
        val inv = (y - c).toDouble() / m.toDouble()
        return PracticeProblem(
            id = "fn_${m}_${c}_${y}",
            nodeId = nodeId,
            topicLabel = "Fungsi Invers & Logaritma",
            question = "Diberikan f(x) = ${m}x + $c. Hitung nilai f^(-1)($y), lalu jelaskan domain dan range-nya.",
            expectedNumericAnswer = inv,
            solutionSteps = listOf(
                "Tukar x dan y: y = ${m}x + $c -> x = (y - $c) / $m",
                "f^(-1)($y) = ($y - $c) / $m = $inv"
            ),
            oralEnglishHint = "Because f(x) is strictly linear with non-zero slope, it is one-to-one on all real numbers, so its inverse is (x - $c)/$m."
        )
    }

    private fun generateTrig(rng: Random, nodeId: String): PracticeProblem {
        val angles = listOf(30 to 0.5, 60 to 0.5, 45 to 1.0)
        val pick = angles[rng.nextInt(angles.size)]
        val k = rng.nextInt(2, 7)
        val question = when (pick.first) {
            30 -> "Hitung nilai eksak dari $k * sin(30°) + ${k * 2} * cos(60°)."
            60 -> "Hitung nilai eksak dari $k * cos(60°) + $k * sin(30°)."
            else -> "Hitung nilai eksak dari $k * tan(45°) + ${k * 2} * sin^2(30°)."
        }
        val ans = when (pick.first) {
            30 -> k * 0.5 + (k * 2) * 0.5
            60 -> k * 0.5 + k * 0.5
            else -> k * 1.0 + (k * 2) * 0.25
        }
        return PracticeProblem(
            id = "trig_${pick.first}_$k",
            nodeId = nodeId,
            topicLabel = "Trigonometri Sudut Istimewa",
            question = question,
            expectedNumericAnswer = ans,
            solutionSteps = listOf(
                "Gunakan nilai lingkaran satuan: sin(30°)=1/2, cos(60°)=1/2, tan(45°)=1",
                "Substitusi langsung menghasilkan $ans"
            ),
            oralEnglishHint = "Using standard unit circle values at pi/6, pi/3, and pi/4, substitute each ratio carefully."
        )
    }

    private fun generateCalculus(rng: Random, nodeId: String): PracticeProblem {
        return when (rng.nextInt(2)) {
            0 -> {
                val a = rng.nextInt(2, 6)
                val b = rng.nextInt(1, 8)
                val x0 = rng.nextInt(1, 5)
                val deriv = 3 * a * x0 * x0 + 2 * b * x0
                PracticeProblem(
                    id = "calc_d_${a}_${b}_$x0",
                    nodeId = nodeId,
                    topicLabel = "Kalkulus: Turunan & Garis Singgung",
                    question = "Tentukan gradien garis singgung kurva f(x) = ${a}x^3 + ${b}x^2 di x = $x0.",
                    expectedNumericAnswer = deriv.toDouble(),
                    solutionSteps = listOf(
                        "Turunkan terhadap x: f'(x) = ${3 * a}x^2 + ${2 * b}x",
                        "Evaluasi di x = $x0: f'($x0) = ${3 * a}(${x0 * x0}) + ${2 * b}($x0) = $deriv"
                    ),
                    oralEnglishHint = "The slope of the tangent line equals the first derivative evaluated at x = $x0."
                )
            }
            else -> {
                val a = rng.nextInt(2, 6)
                val upper = rng.nextInt(2, 5)
                val integralVal = a * upper * upper * upper
                PracticeProblem(
                    id = "calc_int_${a}_$upper",
                    nodeId = nodeId,
                    topicLabel = "Kalkulus: Integral Tentu",
                    question = "Hitung integral tentu dari 0 sampai $upper untuk fungsi f(x) = ${a * 3}x^2 dx.",
                    expectedNumericAnswer = integralVal.toDouble(),
                    solutionSteps = listOf(
                        "Antiturunan dari ${a * 3}x^2 adalah ${a}x^3",
                        "Evaluasi batas [0, $upper]: ${a}($upper)^3 - 0 = $integralVal"
                    ),
                    oralEnglishHint = "By the Fundamental Theorem of Calculus, integrate ${a * 3}x^2 to ${a}x^3 and evaluate from 0 to $upper."
                )
            }
        }
    }

    private fun generateSequences(rng: Random, nodeId: String): PracticeProblem {
        val a1 = rng.nextInt(2, 10)
        val d = rng.nextInt(2, 7)
        val n = rng.nextInt(6, 15)
        val sn = n * (2 * a1 + (n - 1) * d) / 2
        return PracticeProblem(
            id = "seq_${a1}_${d}_$n",
            nodeId = nodeId,
            topicLabel = "Barisan & Deret Aritmetika",
            question = "Barisan aritmetika memiliki suku pertama a1 = $a1 dan beda d = $d. Hitung jumlah $n suku pertama (S_$n).",
            expectedNumericAnswer = sn.toDouble(),
            solutionSteps = listOf(
                "S_n = (n/2) * (2*a1 + (n-1)*d)",
                "S_$n = ($n/2) * (${2 * a1} + ${(n - 1) * d}) = $sn"
            ),
            oralEnglishHint = "Apply the arithmetic series sum formula S_n = n/2 * (2a_1 + (n-1)d)."
        )
    }

    private fun generateCombinatorics(rng: Random, nodeId: String): PracticeProblem {
        val n = rng.nextInt(5, 9)
        val k = rng.nextInt(2, 4)
        val comb = (0 until k).fold(1L) { acc, i -> acc * (n - i) } / (1..k).fold(1L) { acc, i -> acc * i }
        return PracticeProblem(
            id = "comb_${n}_$k",
            nodeId = nodeId,
            topicLabel = "Kombinatorika: Pemilihan Tim",
            question = "Dari $n kandidat teknik, berapa banyak cara memilih tim beranggotakan $k orang (urutan tidak diperhatikan)?",
            expectedNumericAnswer = comb.toDouble(),
            solutionSteps = listOf(
                "Gunakan kombinasi C($n, $k) = $n! / ($k! * (${n - k})!)",
                "C($n, $k) = $comb"
            ),
            oralEnglishHint = "Since selection order does not matter, compute the binomial coefficient $n choose $k."
        )
    }

    private fun generateMatrixVector(rng: Random, nodeId: String): PracticeProblem {
        val a = rng.nextInt(1, 6)
        val b = rng.nextInt(1, 5)
        val c = rng.nextInt(1, 5)
        val d = rng.nextInt(2, 7)
        val det = a * d - b * c
        return PracticeProblem(
            id = "mat_${a}_${b}_${c}_$d",
            nodeId = nodeId,
            topicLabel = "Matriks: Determinan 2x2",
            question = "Hitung determinan matriks A = [[$a, $b], [$c, $d]]. Jelaskan kapan matriks ini memiliki invers.",
            expectedNumericAnswer = det.toDouble(),
            solutionSteps = listOf(
                "det(A) = ad - bc = ($a)($d) - ($b)($c) = $det",
                "Matriks invertible jika dan hanya jika det(A) != 0."
            ),
            oralEnglishHint = "The determinant of a 2x2 matrix is ad - bc. A non-zero determinant guarantees the matrix is invertible."
        )
    }

    private fun generateLogic(rng: Random, nodeId: String): PracticeProblem {
        val pairs = listOf(
            Triple(
                "Pernyataan: 'Jika sistem stabil, maka error menuju nol' (P -> Q). Apa bentuk kontraposisinya?",
                listOf("jika error tidak menuju nol maka sistem tidak stabil", "~q -> ~p", "not q implies not p"),
                "Kontraposisi dari P -> Q adalah ~Q -> ~P (keduanya selalu ekuivalen secara logis)."
            ),
            Triple(
                "Negasi dari pernyataan berkuantor 'Untuk semua x bilangan real, f(x) > 0' adalah...",
                listOf("ada x sehingga f(x) <= 0", "terdapat x sehingga f(x) <= 0", "exists x such that f(x) <= 0"),
                "Negasi kuantor universal (untuk semua) menjadi kuantor eksistensial (terdapat) dengan predikat dinegasikan (f(x) <= 0)."
            )
        )
        val pick = pairs[rng.nextInt(pairs.size)]
        return PracticeProblem(
            id = "log_${rng.nextInt(10000)}",
            nodeId = nodeId,
            topicLabel = "Logika & Pembuktian",
            question = pick.first,
            expectedNumericAnswer = null,
            acceptedTextAnswers = pick.second,
            solutionSteps = listOf(pick.third),
            oralEnglishHint = pick.third
        )
    }

    private fun generatePhysics(rng: Random, nodeId: String): PracticeProblem {
        return when (rng.nextInt(4)) {
            0 -> {
                val m = rng.nextInt(2, 8)
                val v = rng.nextInt(4, 12)
                val ke = 0.5 * m * v * v
                PracticeProblem(
                    id = "phys_ke_${m}_$v",
                    nodeId = nodeId,
                    topicLabel = "Fisika Mekanika: Energi Kinetik",
                    question = "Sebuah drone bermassa $m kg bergerak dengan kecepatan $v m/s. Berapa energi kinetiknya (dalam Joule)?",
                    expectedNumericAnswer = ke,
                    solutionSteps = listOf(
                        "Rumus energi kinetik: Ek = 1/2 * m * v^2",
                        "Kuadratkan kecepatan dulu: v^2 = ${v * v}",
                        "Ek = 0.5 * $m * ${v * v} = $ke J"
                    ),
                    oralEnglishHint = "Kinetic energy equals one-half mass times velocity squared, so we square v first before multiplying by half the mass."
                )
            }
            1 -> {
                val v0 = rng.nextInt(2, 8)
                val a = rng.nextInt(2, 6)
                val t = rng.nextInt(2, 6)
                val dist = v0 * t + 0.5 * a * t * t
                PracticeProblem(
                    id = "phys_kin_${v0}_${a}_$t",
                    nodeId = nodeId,
                    topicLabel = "Fisika Kinematika: GLBB",
                    question = "Sebuah robot beroda melaju dengan kecepatan awal v0 = $v0 m/s dan percepatan konstan a = $a m/s^2 selama $t detik. Berapa jarak tempuhnya (meter)?",
                    expectedNumericAnswer = dist,
                    solutionSteps = listOf(
                        "Gunakan persamaan kinematika: s = v0 * t + 1/2 * a * t^2",
                        "Hitung tiap suku: ($v0 * $t) + 0.5 * $a * ${t * t} = ${v0 * t} + ${0.5 * a * t * t}",
                        "s = $dist m"
                    ),
                    oralEnglishHint = "Under constant acceleration, displacement equals initial velocity times time plus one-half acceleration times time squared."
                )
            }
            2 -> {
                val m = rng.nextInt(2, 9)
                val fDrive = rng.nextInt(20, 45)
                val fFriction = rng.nextInt(4, 14)
                val netF = fDrive - fFriction
                val accel = netF.toDouble() / m.toDouble()
                PracticeProblem(
                    id = "phys_newt_${m}_${fDrive}_$fFriction",
                    nodeId = nodeId,
                    topicLabel = "Fisika Dinamika: Hukum Newton II",
                    question = "Motor mendorong rover bermassa $m kg dengan gaya $fDrive N melawan gaya gesek $fFriction N. Hitung percepatan rover (m/s^2).",
                    expectedNumericAnswer = accel,
                    solutionSteps = listOf(
                        "Hitung gaya resultan: F_net = F_dorong - F_gesek = $fDrive - $fFriction = $netF N",
                        "Terapkan Hukum Newton II: a = F_net / m = $netF / $m",
                        "a = ${"%.2f".format(accel)} m/s^2 (boleh tulis pecahan $netF/$m)"
                    ),
                    oralEnglishHint = "First compute the net horizontal force by subtracting friction from the driving force, then divide by mass using Newton's second law."
                )
            }
            else -> {
                val kp = rng.nextInt(2, 7)
                val setpoint = rng.nextInt(15, 35)
                val measured = rng.nextInt(5, setpoint - 2)
                val err = setpoint - measured
                val u = kp * err
                PracticeProblem(
                    id = "phys_pid_${kp}_${setpoint}_$measured",
                    nodeId = nodeId,
                    topicLabel = "Kontrol & Embedded: Aksi Proporsional (P)",
                    question = "Kontroler PID dengan gain Kp = $kp menjaga sudut drone di setpoint $setpoint derajat, sedangkan sensor IMU membaca $measured derajat. Berapakah sinyal kontrol proporsional u_P?",
                    expectedNumericAnswer = u.toDouble(),
                    solutionSteps = listOf(
                        "Hitung error sudut: e(t) = setpoint - measured = $setpoint - $measured = $err",
                        "Kalikan dengan gain proporsional: u_P = Kp * e(t) = $kp * $err = $u"
                    ),
                    oralEnglishHint = "A proportional controller multiplies the tracking error (setpoint minus sensor measurement) by the proportional gain Kp."
                )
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
