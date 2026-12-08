package com.lockin.app.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

data class AnswerEvaluation(
    val isCorrect: Boolean,
    val parsedValue: Double? = null,
    val errorTag: String,
    val diagnosticFeedback: String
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
        canvasErases: Int = 0
    ): AnswerEvaluation {
        val raw = userAnswer.trim()
        if (raw.isBlank()) {
            return AnswerEvaluation(
                isCorrect = false,
                errorTag = "KOSONG",
                diagnosticFeedback = "Masukkan jawaban numerik/pecahan atau kalimat logika terlebih dahulu."
            )
        }

        val expected = problem.expectedNumericAnswer
        if (expected != null) {
            val parsed = parseMathNumber(raw)
            if (parsed == null) {
                return AnswerEvaluation(
                    isCorrect = false,
                    errorTag = "FORMAT_JAWABAN",
                    diagnosticFeedback = "Format angka tidak terbaca ('$raw'). Tulis angka/ekspresi seperti '5', '3/2', 'sqrt(9)', atau '1.5'."
                )
            }

            val tol = maxOf(0.02, abs(expected) * 0.01)
            if (abs(parsed - expected) <= tol) {
                val tag = when {
                    durationSeconds > 65 -> "LAMBAT_TAPI_BENAR"
                    canvasErases >= 4 -> "BENAR_BANYAK_HAPUS"
                    else -> "LANCAR"
                }
                val note = when (tag) {
                    "LAMBAT_TAPI_BENAR" -> "Benar (${durationSeconds}d), tetapi masih di atas target 45 detik."
                    "BENAR_BANYAK_HAPUS" -> "Benar, namun ada ${canvasErases}x hapus ulang di Canvas."
                    else -> "Tepat dan cepat (${durationSeconds}d)."
                }
                return AnswerEvaluation(true, parsed, tag, note)
            }

            // Classify exact mathematical mistake signature
            val errTag: String
            val diag: String
            when {
                abs(expected) > 0.01 && abs(parsed + expected) <= tol -> {
                    errTag = "SALAH_TANDA"
                    diag = "Nilai magnitudo tepat tetapi tanda terbalik (terbaca $parsed, seharusnya $expected). Periksa minus pada pemindahan ruas."
                }
                abs(parsed) > 0.01 && abs(expected) > 0.01 && abs(parsed - (1.0 / expected)) <= 0.03 -> {
                    errTag = "TERBALIK_RASIO"
                    diag = "Rasio terbalik (1/nilai target: terbaca $parsed vs $expected). Cek pembilang/penyebut atau sin/cos."
                }
                abs(expected) > 0.01 && (abs(parsed - expected * 2.0) <= tol || abs(parsed - expected / 2.0) <= tol) -> {
                    errTag = "FAKTOR_DUA"
                    diag = "Meleset faktor 2x / 1/2 (terbaca $parsed vs $expected). Cek koefisien 2a atau rumus 1/2."
                }
                abs(expected) > 0.01 && (abs(parsed - expected * 10.0) <= tol * 10.0 || abs(parsed - expected / 10.0) <= tol) -> {
                    errTag = "SALAH_DESIMAL_10X"
                    diag = "Meleset faktor 10x / letak koma desimal (terbaca $parsed vs $expected). Periksa konversi satuan atau pangkat 10."
                }
                abs(parsed - expected) <= maxOf(1.5, abs(expected) * 0.15) -> {
                    errTag = "SELISIH_HITUNG"
                    diag = "Pendekatan hampir benar (terbaca $parsed, target $expected). Terjadi salah hitung aritmetika di langkah akhir."
                }
                durationSeconds < 12 -> {
                    errTag = "TERBURU_BURU"
                    diag = "Terjawab dalam ${durationSeconds}d tetapi belum tepat. Cek ulang rumus sebelum submit."
                }
                else -> {
                    errTag = "KONSEP_ATURAN"
                    diag = "Belum tepat ($parsed vs $expected). Tinjau rumus inti dan tulis langkah per baris di Canvas."
                }
            }
            return AnswerEvaluation(false, parsed, errTag, diag)
        }

        // Non-numeric / logic propositions evaluated semantically (not naive substring matching)
        val matched = evaluateLogicProposition(problem, raw)
        val tag = when {
            matched && durationSeconds > 65 -> "LAMBAT_TAPI_BENAR"
            matched -> "LANCAR"
            durationSeconds < 12 -> "TERBURU_BURU"
            else -> "KONSEP_LOGIKA"
        }
        val msg = if (matched) {
            "Pernyataan logika tepat."
        } else {
            "Ekuivalensi atau negasi logika belum tepat. Cek arah implikasi (~Q -> ~P) dan negasi kuantor/predikat (mis. <= 0)."
        }
        return AnswerEvaluation(matched, null, tag, msg)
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
            // Prose form: "jika error tidak menuju nol maka sistem tidak stabil"
            val hasNegatedError = canonical.contains("error") &&
                (canonical.contains("tidak menuju nol") || canonical.contains("~ menuju nol") || canonical.contains("!= 0") || canonical.contains("tidak nol"))
            val hasNegatedStable = canonical.contains("sistem") &&
                (canonical.contains("tidak stabil") || canonical.contains("~ stabil") || canonical.contains("tak stabil"))
            if (hasNegatedError && hasNegatedStable) {
                // Ensure correct direction (error clause comes before system clause)
                val errPos = canonical.indexOf("error")
                val sysPos = canonical.indexOf("sistem")
                if (errPos in 0 until sysPos) return true
            }
            return false
        }

        val isQuantifierNegation = acceptedCanonical.any { it.contains("<= 0") || it.contains("<=0") }
        if (isQuantifierNegation) {
            val hasExistential = Regex("(^|\\s)(ada|terdapat|beberapa|exists|exist|there exists|some|\u2203)\\s+x").containsMatchIn(canonical) ||
                canonical.contains("exists x") || canonical.contains("ada x") || canonical.contains("terdapat x")
            val hasNegatedPredicate = canonical.contains("<= 0") ||
                canonical.contains("<=0") ||
                canonical.contains("kurang dari atau sama dengan 0") ||
                canonical.contains("tidak lebih besar dari 0") ||
                canonical.contains("tidak lebih dari 0") ||
                canonical.contains("tidak > 0") ||
                canonical.contains("~ f(x) > 0") ||
                canonical.contains("not f(x) > 0")
            val assertsUnnegatedPositive = !hasNegatedPredicate && (canonical.contains("> 0") || canonical.contains(">0"))
            return hasExistential && hasNegatedPredicate && !assertsUnnegatedPositive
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
            .replace(Regex("\\bnot\\s+([pq])\\b"), "~$1")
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
        // Strip trailing unit tokens such as J, m/s, cm, deg, rad, s, kg
        s = s.replace(Regex("(?i)\\s*(joule|j|m/s\\^?2?|cm|mm|m|deg|rad|kg|s|\u00B0)+\\s*$"), "").trim()
        if (s.isBlank()) return null

        // 1. Try full recursive-descent math expression parser first
        evalMathExpression(s)?.let { if (it.isFinite()) return it }

        // 2. Fallback: extract trailing math expression after prose prefix like "jawabannya adalah 3/2" or "hasil 2^3"
        val afterProse = Regex("(?:^|\\s)([+-]?(?:sqrt\\([^)]+\\)|\\([^)]+\\)|\\d+(?:\\.\\d+)?)(?:\\s*[+\\-*/^]\\s*(?:sqrt\\([^)]+\\)|\\([^)]+\\)|[+-]?\\d+(?:\\.\\d+)?))*)\\s*$")
            .find(s)?.groupValues?.get(1)?.trim()
        if (!afterProse.isNullOrBlank() && afterProse != s) {
            evalMathExpression(afterProse)?.let { if (it.isFinite()) return it }
        }
        return null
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
            return str.substring(start, pos).toDoubleOrNull()
        }
    }

    private fun normalizeProse(text: String): String =
        text.lowercase()
            .replace(Regex("[^a-z0-9~<>=-]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
}
