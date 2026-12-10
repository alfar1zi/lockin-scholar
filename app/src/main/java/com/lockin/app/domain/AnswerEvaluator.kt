package com.lockin.app.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

enum class LearnerConfidence(val code: String, val label: String) {
    CONFIDENT("YAKIN", "Yakin"),
    UNSURE("RAGU", "Ragu / Ga Pede"),
    NO_CLUE("BELUM_PERNAH", "Belum Pernah / No Clue"),
    SKIPPED("KOSONG", "Lewati / Kosong")
}

data class AnswerEvaluation(
    val isCorrect: Boolean,
    val parsedValue: Double? = null,
    val errorTag: String,
    val diagnosticFeedback: String,
    val confidenceQuad: String = "",
    val processInefficiencies: List<String> = emptyList(),
    val nextTargetPrescription: String = ""
)

/**
 * Evaluates user math/physics/logic answers safely across common formats:
 * "x = 5", "x=5.0", "3/2", "1,5", "12 J", "-4", arithmetic expressions ("1 + 2", "2^3", "sqrt(9)", "(4+6)/2"),
 * and semantic logic equivalences (contrapositive, quantifier negation).
 * Also classifies exact error types (SALAH_TANDA, TERBALIK_RASIO, FAKTOR_DUA, SELISIH_HITUNG)
 * so the weakness engine pinpoints HOW a mistake happened rather than just flagging right/wrong.
 */
object AnswerEvaluator {

    fun evaluate(
        problem: PracticeProblem,
        userAnswer: String,
        durationSeconds: Int,
        canvasErases: Int = 0,
        confidence: LearnerConfidence = LearnerConfidence.CONFIDENT,
        hintsUsed: Int = 0
    ): AnswerEvaluation {
        val raw = userAnswer.trim()
        if (confidence == LearnerConfidence.NO_CLUE) {
            return AnswerEvaluation(
                isCorrect = false,
                errorTag = "BELUM_PERNAH",
                diagnosticFeedback = "Belum pernah dipelajari / no clue. Tidak apa-apa: sistem otomatis mengaktifkan mode Fondasi Nol (buka konsep dasar + Hint 1-3 dulu sebelum latihan mandiri).",
                confidenceQuad = "BELUM_PERNAH",
                processInefficiencies = listOf("Materi ini belum punya fondasi awal di memori."),
                nextTargetPrescription = "Pelajari 3 langkah solusi di bawah perlahan, lalu ulang 1 soal setara di Lv 1 dengan Hint 1 terbuka."
            )
        }
        if (raw.isBlank() || confidence == LearnerConfidence.SKIPPED) {
            return AnswerEvaluation(
                isCorrect = false,
                errorTag = "BELUM_TAHU",
                diagnosticFeedback = "Belum dijawab / lupa rumus. Sistem menandai celah dasar di bagian ini tanpa hukuman, agar soal berikutnya mulai dengan panduan langkah pertama.",
                confidenceQuad = "KOSONG",
                processInefficiencies = listOf("Belum mencoba langkah awal pada soal ini."),
                nextTargetPrescription = "Tulis rumus utama di baris pertama Canvas meski belum tahu angka akhirnya."
            )
        }

        val expected = problem.expectedNumericAnswer
        if (expected != null) {
            val parsed = parseMathNumber(raw)
            if (parsed == null) {
                return AnswerEvaluation(
                    isCorrect = false,
                    errorTag = "FORMAT_JAWABAN",
                    diagnosticFeedback = "Format angka tidak terbaca ('$raw'). Tulis angka/ekspresi seperti '5', '3/2', 'sqrt(9)', atau '1.5'.",
                    confidenceQuad = if (confidence == LearnerConfidence.UNSURE) "RAGU_DAN_SALAH" else "YAKIN_TAPI_SALAH",
                    nextTargetPrescription = "Tulis hasil akhir dalam bentuk angka bersih, pecahan 'a/b', atau desimal."
                )
            }

            val tol = maxOf(0.02, abs(expected) * 0.01)
            if (abs(parsed - expected) <= tol) {
                val ineffs = buildList {
                    if (confidence == LearnerConfidence.UNSURE) {
                        add("Tahu tapi kurang pede: jawabanmu BENAR, namun kamu merasa ragu saat mengirim.")
                    }
                    if (hintsUsed >= 2) {
                        add("Ketergantungan Hint: masih membuka $hintsUsed Hint sebelum ketemu hasil akhir.")
                    } else if (hintsUsed == 1) {
                        add("Masih membuka 1 Hint konsep; uji 1 soal serupa tanpa Hint agar rumus menempel penuh.")
                    }
                    if (durationSeconds > 55) {
                        add("Tempo masih lambat (${durationSeconds}d vs target ujian <=45d).")
                    }
                    if (canvasErases >= 3) {
                        add("Banyak coret/hapus ulang di Canvas (${canvasErases}x): rencana langkah awal belum rapi.")
                    }
                    val isUnsimplified = (raw.contains("+") || raw.contains("*") || raw.contains("/") || raw.contains("^")) &&
                        abs(expected - kotlin.math.round(expected)) <= 1e-6
                    if (isUnsimplified) {
                        add("Bentuk akhir belum disederhanakan ('$raw' bisa ditulis bersih sebagai '${kotlin.math.round(expected).toInt()}').")
                    }
                }
                val tag = when {
                    confidence == LearnerConfidence.UNSURE -> "RAGU_TAPI_BENAR"
                    hintsUsed >= 2 -> "BENAR_PAKAI_HINT"
                    durationSeconds > 65 -> "LAMBAT_TAPI_BENAR"
                    canvasErases >= 4 -> "BENAR_BANYAK_HAPUS"
                    else -> "LANCAR"
                }
                val quad = if (confidence == LearnerConfidence.UNSURE) "RAGU_TAPI_BENAR" else "YAKIN_BENAR"
                val note = when (tag) {
                    "RAGU_TAPI_BENAR" -> "Jawabanmu BENAR, tapi kamu masih kurang pede! Konsepnya sebenarnya sudah ada di kepalamu; yang kurang hanya refleks & validasi diri."
                    "BENAR_PAKAI_HINT" -> "Benar, tetapi masih terbantu $hintsUsed Hint. Coba soal setara berikutnya tanpa membuka Hint untuk menguji memori aktif."
                    "LAMBAT_TAPI_BENAR" -> "Benar (${durationSeconds}d), tetapi masih di atas target 45 detik. Biasakan potong langkah hitung yang berulang."
                    "BENAR_BANYAK_HAPUS" -> "Benar, namun ada ${canvasErases}x hapus ulang di Canvas. Susun rumus inti di baris 1 sebelum mulai menghitung."
                    else -> if (ineffs.isEmpty()) "Tepat, yakin, dan efisien (${durationSeconds}d)." else "Benar (${durationSeconds}d), dengan ${ineffs.size} catatan efisiensi proses."
                }
                val targetNext = when {
                    confidence == LearnerConfidence.UNSURE -> "Untuk menghilangkan ragu: kerjakan 2 soal setara tanpa Hint lalu jelaskan langkahnya 15 detik di Speaking Lab."
                    hintsUsed >= 2 -> "Untuk siap naik level: tuntaskan minimal 2 soal beruntun dengan 0 Hint."
                    durationSeconds > 55 -> "Untuk tembus >75% Debrecen / MEXT: turunkan waktu pengerjaan ke <=45 detik pada pola ini."
                    else -> "Pertahankan ritme <45 detik & coba jelaskan solusinya dalam bahasa Inggris di Speaking Lab."
                }
                return AnswerEvaluation(true, parsed, tag, note, quad, ineffs, targetNext)
            }

            // Classify exact mathematical mistake signature (check problem-specific trapDiagnostics FIRST!)
            val matchedTrap = problem.trapDiagnostics.firstOrNull { (trapVal, _) ->
                val trapTol = maxOf(0.02, abs(trapVal) * 0.015)
                abs(parsed - trapVal) <= trapTol
            }
            val rawErrTag: String
            val diag: String
            when {
                matchedTrap != null -> {
                    rawErrTag = "JEBAKAN_KONSEP"
                    diag = matchedTrap.second
                }
                abs(expected) > 0.01 && abs(parsed + expected) <= tol -> {
                    rawErrTag = "SALAH_TANDA"
                    diag = "Nilai magnitudo tepat tetapi tanda terbalik (terbaca $parsed, seharusnya $expected). Periksa minus pada pemindahan ruas."
                }
                abs(parsed) > 0.01 && abs(expected) > 0.01 && abs(parsed - (1.0 / expected)) <= 0.03 -> {
                    rawErrTag = "TERBALIK_RASIO"
                    diag = "Rasio terbalik (1/nilai target: terbaca $parsed vs $expected). Cek pembilang/penyebut atau sin/cos."
                }
                abs(expected) > 0.01 && (abs(parsed - expected * 2.0) <= tol || abs(parsed - expected / 2.0) <= tol) -> {
                    rawErrTag = "FAKTOR_DUA"
                    diag = "Meleset faktor 2x / 1/2 (terbaca $parsed vs $expected). Cek koefisien 2a atau rumus 1/2."
                }
                abs(expected) > 0.01 && (abs(parsed - expected * 10.0) <= tol * 10.0 || abs(parsed - expected / 10.0) <= tol) -> {
                    rawErrTag = "SALAH_DESIMAL_10X"
                    diag = "Meleset faktor 10x / letak koma desimal (terbaca $parsed vs $expected). Periksa konversi satuan atau pangkat 10."
                }
                abs(parsed - expected) <= maxOf(1.5, abs(expected) * 0.15) -> {
                    rawErrTag = "SELISIH_HITUNG"
                    diag = "Pendekatan hampir benar (terbaca $parsed, target $expected). Terjadi salah hitung aritmetika di langkah akhir."
                }
                durationSeconds < 12 -> {
                    rawErrTag = "TERBURU_BURU"
                    diag = "Terjawab dalam ${durationSeconds}d tetapi belum tepat. Cek ulang rumus sebelum submit."
                }
                else -> {
                    rawErrTag = "KONSEP_ATURAN"
                    diag = "Belum tepat ($parsed vs $expected). Tinjau rumus inti dan tulis langkah per baris di Canvas."
                }
            }
            val isHiddenMisconception = confidence == LearnerConfidence.CONFIDENT &&
                rawErrTag in setOf("SALAH_TANDA", "TERBALIK_RASIO", "FAKTOR_DUA", "KONSEP_ATURAN")
            val quad = if (confidence == LearnerConfidence.CONFIDENT) "YAKIN_TAPI_SALAH" else "RAGU_DAN_SALAH"
            val finalDiag = if (isHiddenMisconception) {
                "MISKONSEPSI TERSEMBUNYI (Yakin tapi Salah): $diag"
            } else diag
            val ineffs = buildList {
                if (isHiddenMisconception) add("Miskonsepsi tingkat tinggi: terasa yakin saat menjawab padahal meleset pada $rawErrTag.")
                if (durationSeconds < 12) add("Menjawab terlalu cepat (${durationSeconds}d) tanpa cek substitusi balik.")
                if (canvasErases >= 3) add("Terjadi ${canvasErases}x hapus ulang di Canvas sebelum menyerah.")
            }
            val targetNext = when (rawErrTag) {
                "SALAH_TANDA" -> "Biasakan 5 detik cek tanda (+/-) di setiap perpindahan suku sebelum klik Periksa."
                "TERBALIK_RASIO", "FAKTOR_DUA" -> "Tulis rumus lengkap dengan variabel (bukan langsung angka) di baris 1 Canvas."
                else -> "Baca langkah 1-2 di bawah, klik 'Ulang Pola', lalu selesaikan 1 soal setara sampai tuntas."
            }
            return AnswerEvaluation(false, parsed, rawErrTag, finalDiag, quad, ineffs, targetNext)
        }

        // Non-numeric / logic propositions evaluated semantically (not naive substring matching)
        val matched = evaluateLogicProposition(problem, raw)
        val ineffs = buildList {
            if (matched && confidence == LearnerConfidence.UNSURE) add("Tahu tapi kurang pede: logika benar, tapi kamu masih ragu.")
            if (matched && hintsUsed >= 2) add("Benar dengan bantuan $hintsUsed Hint; latih 1 soal lagi tanpa Hint.")
            if (matched && durationSeconds > 55) add("Benar, tapi masih butuh ${durationSeconds}d (target <=45d).")
        }
        val tag = when {
            matched && confidence == LearnerConfidence.UNSURE -> "RAGU_TAPI_BENAR"
            matched && hintsUsed >= 2 -> "BENAR_PAKAI_HINT"
            matched && durationSeconds > 65 -> "LAMBAT_TAPI_BENAR"
            matched -> "LANCAR"
            durationSeconds < 12 -> "TERBURU_BURU"
            else -> "KONSEP_LOGIKA"
        }
        val quad = when {
            matched && confidence == LearnerConfidence.UNSURE -> "RAGU_TAPI_BENAR"
            matched -> "YAKIN_BENAR"
            confidence == LearnerConfidence.CONFIDENT -> "YAKIN_TAPI_SALAH"
            else -> "RAGU_DAN_SALAH"
        }
        val msg = when {
            matched && confidence == LearnerConfidence.UNSURE -> "Pernyataan logika BENAR, meski kamu sempat ragu. Percayai aturan ekuivalensinya!"
            matched -> "Pernyataan logika tepat."
            confidence == LearnerConfidence.CONFIDENT -> "MISKONSEPSI TERSEMBUNYI (Yakin tapi Salah): ekuivalensi/negasi logika belum tepat. Cek arah (~Q -> ~P), De Morgan (~P atau ~Q), atau syarat cukup vs perlu."
            else -> "Ekuivalensi atau negasi logika belum tepat. Cek arah implikasi (~Q -> ~P), Hukum De Morgan (~P atau ~Q), dan negasi kuantor (<= 0)."
        }
        val targetNext = if (matched) {
            "Coba ucapkan pernyataan logika ini dalam bahasa Inggris ('If not Q, then not P') di Speaking Lab."
        } else {
            "Tulis tabel kebenaran P dan Q singkat (2x2) agar tidak tertukar antara kontraposisi, konvers, dan invers."
        }
        return AnswerEvaluation(matched, null, tag, msg, quad, ineffs, targetNext)
    }

    /**
     * Semantic logic evaluator handling contrapositive (~Q -> ~P) and quantifier negation
     * (universal -> existential + negated predicate), accepting symbols (!, ~, ¬, ->, →, <=, ≤)
     * while rejecting wrong predicates such as "terdapat x sehingga f(x) > 0".
     */
    private fun evaluateLogicProposition(problem: PracticeProblem, raw: String): Boolean {
        val canonical = canonicalizeLogic(raw)
        val acceptedCanonical = problem.acceptedTextAnswers.map { canonicalizeLogic(it) }.filter { it.isNotBlank() }

        // Direct exact canonical match
        if (acceptedCanonical.any { canonical == it }) return true

        val isContrapositive = acceptedCanonical.any { it.contains("~q -> ~p") }
        if (isContrapositive) {
            // Symbolic form: ~q -> ~p (already canonicalized from !Q -> !P, ¬Q → ¬P, not q implies not p)
            if (Regex("(^|\\s)~q\\s*->\\s*~p(\\s|$)").containsMatchIn(canonical)) return true
            // Reject conjunctions ("error tidak menuju nol DAN sistem tidak stabil") which are NOT implications
            val usesConjunctionOnly = Regex("\\b(dan|and)\\b").containsMatchIn(canonical) &&
                !canonical.contains("->") && !canonical.contains("jika") && !canonical.contains("if")
            if (usesConjunctionOnly) return false
            // Prose form: "jika error tidak menuju nol maka sistem tidak stabil" or "jika error != 0 maka tidak stabil"
            val hasNegatedError = canonical.contains("error") &&
                (canonical.contains("tidak menuju nol") || canonical.contains("~ menuju nol") || canonical.contains("!= 0") || canonical.contains("~= 0") || canonical.contains("tidak nol"))
            val hasNegatedStable = (canonical.contains("tidak stabil") || canonical.contains("~ stabil") || canonical.contains("tak stabil"))
            if (hasNegatedError && hasNegatedStable) {
                val errPos = canonical.indexOf("error")
                val stabPos = canonical.indexOf("stabil")
                if (errPos in 0 until stabPos) return true
            }
            return false
        }

        val isQuantifierNegation = acceptedCanonical.any { it.contains("<= 0") || it.contains("<=0") }
        if (isQuantifierNegation) {
            val hasExistential = Regex("(^|\\s)(ada|terdapat|beberapa|untuk suatu|suatu|tidak semua|exists|exist|there exists|some|\u2203)\\b.*?\\bx\\b").containsMatchIn(canonical) ||
                canonical.contains("exists x") || canonical.contains("ada x") || canonical.contains("terdapat x") || canonical.contains("untuk suatu x")
            val hasNegatedPredicate = canonical.contains("<= 0") ||
                canonical.contains("<=0") ||
                canonical.contains("kurang dari atau sama dengan 0") ||
                canonical.contains("tidak lebih besar dari 0") ||
                canonical.contains("tidak lebih dari 0") ||
                canonical.contains("tidak > 0") ||
                Regex("~\\s*\\(?f\\(x\\)\\s*>\\s*0\\)?").containsMatchIn(canonical) ||
                canonical.contains("not f(x) > 0")
            val assertsUnnegatedPositive = !hasNegatedPredicate && (canonical.contains("> 0") || canonical.contains(">0"))
            return hasExistential && hasNegatedPredicate && !assertsUnnegatedPositive
        }

        // De Morgan's law semantic check: ~(P and Q) <=> ~P or ~Q (accepts 'v', 'atau', 'or', '||', '∨')
        val isDeMorgan = acceptedCanonical.any { it.contains("~p or ~q") || it.contains("~p atau ~q") }
        if (isDeMorgan) {
            val hasOr = Regex("\\b(atau|or|v)\\b|\\|\\||\\u2228").containsMatchIn(canonical)
            val hasAndOnly = Regex("\\b(dan|and)\\b|&&|\\u2227").containsMatchIn(canonical) && !hasOr
            if (hasAndOnly) return false
            val symbolicMatch = hasOr && canonical.contains("~p") && canonical.contains("~q")
            val proseMatch = hasOr &&
                (canonical.contains("tidak aktif") || canonical.contains("mati") || canonical.contains("nonaktif")) &&
                (canonical.contains("tidak penuh") || canonical.contains("kosong") || canonical.contains("belum penuh"))
            if (symbolicMatch || proseMatch) return true
        }

        // Necessary vs Sufficient condition semantic check (accepts "syarat cukup, bukan syarat perlu", rejects "tidak cukup")
        val isSufficient = acceptedCanonical.any { it == "cukup" || it == "sufficient" }
        if (isSufficient) {
            val negatesSufficient = Regex("\\b(tidak|bukan|not)\\s+(syarat\\s+)?(cukup|sufficient)\\b").containsMatchIn(canonical)
            if (negatesSufficient) return false
            val saysSufficient = Regex("\\b(cukup|sufficient)\\b").containsMatchIn(canonical)
            val explicitlyNegatesNecessary = Regex("\\b(bukan|tidak|not)\\s+(syarat\\s+)?(perlu|necessary)\\b").containsMatchIn(canonical)
            val saysNecessaryPositively = Regex("\\b(perlu|necessary)\\b").containsMatchIn(canonical) && !explicitlyNegatesNecessary
            if (saysSufficient && !saysNecessaryPositively) return true
        }

        // General non-logic text fallback: require exact normalized match or whole-clause containment when >= 12 chars
        val normUser = normalizeProse(raw)
        return problem.acceptedTextAnswers.any { accepted ->
            val normAcc = normalizeProse(accepted)
            normAcc.isNotBlank() && (normUser == normAcc || (normAcc.length >= 12 && normUser.contains(normAcc)))
        }
    }

    private fun canonicalizeLogic(text: String): String {
        var s = text.lowercase()
            .replace("\u00AC", "~")
            .replace("!", "~")
            .replace("\u2192", " -> ")
            .replace("=>", " -> ")
            .replace("->", " -> ")
            .replace("\u2264", " <= ")
            .replace("<=", " <= ")
            .replace("\u2265", " >= ")
            .replace(">=", " >= ")
            .replace("\u2203", " exists ")
            .replace("\u2200", " forall ")
            .replace(Regex("\\b(not|tidak)\\s+([pq])\\b"), "~$2")
            .replace(Regex("\\b(implies|maka)\\b"), " -> ")
            .replace(Regex("~\\s+([pq])\\b"), "~$1")
            .replace(Regex("\\s+"), " ")
            .trim()
        // Normalize "f ( x )" -> "f(x)"
        s = s.replace(Regex("f\\s*\\(\\s*x\\s*\\)"), "f(x)")
        return s
    }

    /**
     * Parses numeric values & full arithmetic expressions like:
     * "-3/4", "x = 7.5", "1,5", "18 J", "det(A) = -2", "1 + 2", "2^3", "sqrt(9)", "(4+6)/2", "2(3+1)".
     */
    fun parseMathNumber(input: String): Double? {
        var s = input.trim()
            // Strip comma thousands separators like "1,000" or "12,500" before converting decimal commas ("1,5" -> "1.5")
            .replace(Regex("(?<=\\d),(?=\\d{3}(?:\\D|$))"), "")
            .replace(",", ".")
            .replace("\u2212", "-")
            .replace("\u2013", "-")
            .replace("\u2014", "-")
            .replace("\u00D7", "*")
            .replace("\u00F7", "/")
            .replace("\u221A", "sqrt")
            .replace("\u03C0", "pi")

        if (s.contains("=")) {
            s = s.substringAfterLast("=").trim()
        }
        // Strip trailing physical unit tokens ONLY when preceded by a digit, ')', or whitespace
        s = s.replace(
            Regex("(?i)(?<=\\d|\\)|\\s)(m/s\\^?2|m/s|km/jam|km/h|m\\^2|m2|ohm|\u03A9|joule|newton|watt|volt|ampere|derajat|deg|rad|hz|kg|cm|mm|m|j|n|w|v|a|s|\u00B0|%)\\s*$"),
            ""
        ).trim()
        if (s.isBlank()) return null

        // 0. Normalize spoken English math phrases ("minus three halves", "square root of 2", "sine of 30")
        val spokenNormalized = spokenMathToSymbolic(s)

        // 1. Try full recursive-descent math expression parser first
        evalMathExpression(s)?.let { if (it.isFinite()) return it }
        if (spokenNormalized != s) {
            evalMathExpression(spokenNormalized)?.let { if (it.isFinite()) return it }
        }

        // 2. Fallback: extract trailing math expression after prose prefix like "jawabannya adalah 3/2" or "the answer is -3/2"
        for (cand in listOf(s, spokenNormalized).distinct()) {
            val afterProse = Regex("(?:^|\\s)([+-]?(?:(?:sqrt|sin|cos|tan|ln|log|abs)\\([^)]+\\)|\\([^)]+\\)|\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)(?:\\s*[+\\-*/^]\\s*(?:(?:sqrt|sin|cos|tan|ln|log|abs)\\([^)]+\\)|\\([^)]+\\)|[+-]?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?))*)\\s*$")
                .find(cand)?.groupValues?.get(1)?.trim()
            if (!afterProse.isNullOrBlank() && afterProse != cand) {
                evalMathExpression(afterProse)?.let { if (it.isFinite()) return it }
            }
        }
        return null
    }

    /**
     * Converts spoken English math expressions from ASR into symbolic math expressions:
     * e.g. "minus three halves" -> "-3/2", "square root of two" -> "sqrt(2)", "four squared" -> "4^2".
     */
    fun spokenMathToSymbolic(input: String): String {
        var s = input.lowercase().trim()
        val ones = mapOf(
            "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
            "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
            "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15,
            "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19
        )
        val tens = mapOf(
            "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50,
            "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90
        )
        // Compound tens like "twenty five" -> "25"
        for ((tWord, tVal) in tens) {
            for ((oWord, oVal) in ones) {
                if (oVal in 1..9) {
                    s = s.replace(Regex("\\b$tWord[\\s-]+$oWord\\b"), "${tVal + oVal}")
                }
            }
            s = s.replace(Regex("\\b$tWord\\b"), "$tVal")
        }
        for ((oWord, oVal) in ones) {
            s = s.replace(Regex("\\b$oWord\\b"), "$oVal")
        }
        s = s.replace(Regex("\\b(negative|minus)\\s+"), "-")
            .replace(Regex("\\bplus\\b"), "+")
            .replace(Regex("\\b(times|multiplied by)\\b"), "*")
            .replace(Regex("\\b(divided by|over)\\b"), "/")
            .replace(Regex("\\bpoint\\s+(\\d+)"), ".$1")
            .replace(Regex("(-?\\d+(?:\\.\\d+)?)\\s+halves\\b"), "($1/2)")
            .replace(Regex("\\ba\\s+half\\b|\\bone\\s+half\\b|\\b1\\s+half\\b"), "(1/2)")
            .replace(Regex("(-?\\d+(?:\\.\\d+)?)\\s+thirds?\\b"), "($1/3)")
            .replace(Regex("(-?\\d+(?:\\.\\d+)?)\\s+(quarters?|fourths?)\\b"), "($1/4)")
            .replace(Regex("(-?\\d+(?:\\.\\d+)?)\\s+squared\\b"), "($1)^2")
            .replace(Regex("(-?\\d+(?:\\.\\d+)?)\\s+cubed\\b"), "($1)^3")
            .replace(Regex("\\bsquare\\s+root\\s+of\\s+(-?\\d+(?:\\.\\d+)?)"), "sqrt($1)")
            .replace(Regex("\\bsine\\s+of\\s+(-?\\d+(?:\\.\\d+)?)"), "sin($1)")
            .replace(Regex("\\bcosine\\s+of\\s+(-?\\d+(?:\\.\\d+)?)"), "cos($1)")
            .replace(Regex("\\btangent\\s+of\\s+(-?\\d+(?:\\.\\d+)?)"), "tan($1)")
            .replace(Regex("\\s+"), " ")
            .trim()
        return s
    }

    /**
     * Recursive-descent arithmetic expression evaluator:
     * expr   := term (('+' | '-') term)*
     * term   := power (('*' | '/' | implicit-mult) power)*
     * power  := unary ('^' power)?
     * unary  := ('+' | '-') unary | primary
     * primary:= number | 'pi' | func '(' expr ')' | '(' expr ')'
     */
    private fun evalMathExpression(raw: String): Double? {
        val str = raw.replace(Regex("\\s+"), "").lowercase()
        if (str.isEmpty()) return null
        return ExprParser(str).parseAll()
    }

    private class ExprParser(private val str: String) {
        private var pos = 0

        private fun peek(): Char? = if (pos < str.length) str[pos] else null

        fun parseAll(): Double? {
            val value = parseExpr() ?: return null
            return if (pos == str.length && value.isFinite()) value else null
        }

        private fun parseExpr(): Double? {
            var left = parseTerm() ?: return null
            while (true) {
                when (peek()) {
                    '+' -> {
                        pos++
                        val right = parseTerm() ?: return null
                        left += right
                    }
                    '-' -> {
                        pos++
                        val right = parseTerm() ?: return null
                        left -= right
                    }
                    else -> break
                }
            }
            return left
        }

        private fun parseTerm(): Double? {
            var left = parseUnary() ?: return null
            while (true) {
                val ch = peek()
                when {
                    ch == '*' -> {
                        pos++
                        val right = parseUnary() ?: return null
                        left *= right
                    }
                    ch == '/' -> {
                        pos++
                        val right = parseUnary() ?: return null
                        if (abs(right) <= 1e-12) return null
                        left /= right
                    }
                    ch == '(' || (ch != null && ch.isLetter()) -> {
                        val right = parseUnary() ?: return null
                        left *= right
                    }
                    else -> break
                }
            }
            return left
        }

        private fun parseUnary(): Double? = when (peek()) {
            '+' -> {
                pos++
                parseUnary()
            }
            '-' -> {
                pos++
                parseUnary()?.let { -it }
            }
            else -> parsePower()
        }

        private fun parsePower(): Double? {
            val base = parsePrimary() ?: return null
            if (peek() == '^') {
                pos++
                val exp = parseUnary() ?: return null
                return base.pow(exp)
            }
            return base
        }

        private fun parsePrimary(): Double? {
            val ch = peek() ?: return null
            if (ch == '(') {
                pos++
                val v = parseExpr() ?: return null
                if (peek() != ')') return null
                pos++
                return v
            }
            if (str.startsWith("sqrt", pos)) {
                pos += 4
                val arg = if (peek() == '(') {
                    pos++
                    val inner = parseExpr() ?: return null
                    if (peek() != ')') return null
                    pos++
                    inner
                } else {
                    parsePrimary() ?: return null
                }
                return if (arg < 0.0) null else sqrt(arg)
            }
            if (str.startsWith("abs", pos)) {
                pos += 3
                if (peek() != '(') return null
                pos++
                val inner = parseExpr() ?: return null
                if (peek() != ')') return null
                pos++
                return abs(inner)
            }
            if (str.startsWith("sin", pos) || str.startsWith("cos", pos) || str.startsWith("tan", pos)) {
                val fn = str.substring(pos, pos + 3)
                pos += 3
                if (peek() != '(') return null
                pos++
                val argStart = pos
                val inner = parseExpr() ?: return null
                val argRaw = str.substring(argStart, pos)
                if (peek() != ')') return null
                pos++
                // If expression explicitly uses pi, keep radians (e.g., sin(3*pi)); otherwise treat common degree angles as degrees
                val usesPi = argRaw.contains("pi")
                val rad = if (!usesPi && (abs(inner) > 2.0 * PI || (abs(inner) >= 15.0 && abs(inner % 15.0) < 1e-6))) {
                    Math.toRadians(inner)
                } else inner
                return when (fn) {
                    "sin" -> kotlin.math.sin(rad)
                    "cos" -> kotlin.math.cos(rad)
                    else -> kotlin.math.tan(rad)
                }
            }
            if (str.startsWith("ln", pos)) {
                pos += 2
                if (peek() != '(') return null
                pos++
                val inner = parseExpr() ?: return null
                if (peek() != ')') return null
                pos++
                return if (inner <= 0.0) null else kotlin.math.ln(inner)
            }
            if (str.startsWith("log", pos)) {
                pos += 3
                if (peek() != '(') return null
                pos++
                val inner = parseExpr() ?: return null
                if (peek() != ')') return null
                pos++
                return if (inner <= 0.0) null else kotlin.math.log10(inner)
            }
            if (str.startsWith("pi", pos)) {
                pos += 2
                return PI
            }
            val start = pos
            var hasDot = false
            while (pos < str.length) {
                val c = str[pos]
                if (c.isDigit()) {
                    pos++
                } else if (c == '.' && !hasDot) {
                    hasDot = true
                    pos++
                } else {
                    break
                }
            }
            if (pos == start) return null
            // Support scientific notation like 1.5e-3 or 2e4
            if (pos < str.length && str[pos] == 'e') {
                val expStart = pos
                pos++
                if (pos < str.length && (str[pos] == '+' || str[pos] == '-')) pos++
                val digitStart = pos
                while (pos < str.length && str[pos].isDigit()) pos++
                if (pos == digitStart) {
                    pos = expStart
                }
            }
            return str.substring(start, pos).toDoubleOrNull()
        }
    }

    private fun normalizeProse(text: String): String =
        text.lowercase()
            .replace(Regex("[^a-z0-9~<>=-]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
}
