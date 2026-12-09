package com.lockin.app.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.os.ParcelFileDescriptor
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import kotlin.coroutines.resume

data class VerificationResult(
    val accepted: Boolean,
    val reason: String,
    val extractedScore: Double? = null,
    val verifiedPoints: Int = 0,
    val detectedKeywords: List<String> = emptyList(),
    val wordCount: Int = 0,
    val sha256: String = ""
)

object UploadVerificationEngine {

    @Volatile
    private var pdfBoxReady = false

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Pure deterministic verification of extracted text + metadata.
     * Prevents random/blank/irrelevant uploads from inflating scores or document readiness.
     */
    fun verifyExtractedText(
        category: String,
        rawText: String,
        byteSize: Long,
        docTitleHint: String = ""
    ): VerificationResult {
        if (byteSize < 256L) {
            return VerificationResult(false, "Berkas terlalu kecil atau rusak (<256 bytes).")
        }

        val normalized = rawText.trim().replace(Regex("\\s+"), " ")
        val lower = normalized.lowercase()
        val words = if (normalized.isBlank()) emptyList() else normalized.split(" ")
        val wordCount = words.size

        if (wordCount < 4) {
            return VerificationResult(
                accepted = false,
                reason = "Teks tidak terbaca atau berkas kosong. Unggah PDF asli atau foto jelas beresolusi tinggi.",
                wordCount = wordCount
            )
        }

        return when (category.uppercase()) {
            "LANGUAGE", "LANGUAGE_IELTS", "LANGUAGE_TOEIC", "LANGUAGE_TOPIK", "LANGUAGE_JLPT" -> {
                verifyLanguageCertificate(category.uppercase(), lower, normalized, wordCount)
            }
            "STANDARDIZED_TEST" -> verifyStandardizedTest(lower, normalized, wordCount)
            "LEGAL" -> verifyLegalDocument(lower, docTitleHint.lowercase(), wordCount)
            "REFERENCE" -> {
                val hits = listOf("recommend", "reference", "rekomendasi", "referensi", "sincerely", "teacher", "principal", "kepala sekolah", "guru", "student", "applicant").filter { it in lower }
                if (wordCount < 35 || hits.isEmpty()) {
                    VerificationResult(false, "Tidak terdeteksi isi surat referensi yang valid (minimal ~35 kata & konteks rekomendasi).", wordCount = wordCount)
                } else {
                    VerificationResult(true, "Surat referensi terverifikasi ($wordCount kata).", detectedKeywords = hits, wordCount = wordCount)
                }
            }
            "MEDICAL" -> {
                val hits = listOf("medical", "health", "sehat", "kesehatan", "doctor", "dokter", "clinic", "klinik", "hospital", "rumah sakit", "puskesmas", "fit", "examination").filter { it in lower }
                if (wordCount < 15 || hits.isEmpty()) {
                    VerificationResult(false, "Tidak terdeteksi keterangan medis / surat sehat yang valid.", wordCount = wordCount)
                } else {
                    VerificationResult(true, "Medical certificate terverifikasi (${hits.take(3).joinToString()}).", detectedKeywords = hits, wordCount = wordCount)
                }
            }
            "ESSAY" -> {
                val hits = listOf("motivation", "engineering", "computer", "robotics", "study", "university", "research", "goal", "scholarship", "autonomy", "vision", "control").filter { it in lower }
                if (wordCount < 100 || hits.size < 2) {
                    VerificationResult(false, "Motivation letter terlalu pendek ($wordCount kata) atau belum memuat konteks studi/tujuan akademik.", wordCount = wordCount)
                } else {
                    VerificationResult(true, "Esai terverifikasi ($wordCount kata, ${hits.size} kata kunci relevan).", detectedKeywords = hits, wordCount = wordCount)
                }
            }
            "CV" -> {
                val hits = listOf("education", "experience", "project", "skills", "github", "python", "c++", "school", "achievement", "award", "email").filter { it in lower }
                if (wordCount < 45 || hits.size < 2) {
                    VerificationResult(false, "CV belum memuat bagian pendidikan/proyek/skill yang memadai ($wordCount kata).", wordCount = wordCount)
                } else {
                    VerificationResult(true, "CV terverifikasi ($wordCount kata).", detectedKeywords = hits, wordCount = wordCount)
                }
            }
            "FORM" -> {
                val hits = listOf("application", "form", "applicant", "signature", "date", "university", "scholarship", "kaist", "declaration").filter { it in lower }
                if (wordCount < 20 || hits.isEmpty()) {
                    VerificationResult(false, "Formulir pendaftaran tidak terdeteksi pada berkas ini.", wordCount = wordCount)
                } else {
                    VerificationResult(true, "Formulir aplikasi terverifikasi.", detectedKeywords = hits, wordCount = wordCount)
                }
            }
            "COMPETITION" -> {
                val hits = listOf("certificate", "sertifikat", "winner", "juara", "finalist", "medal", "medali", "olympiad", "olimpiade", "osn", "robotics", "robot", "hackathon", "competition", "lomba", "award", "piagam").filter { it in lower }
                if (hits.size < 2 || wordCount < 8) {
                    VerificationResult(false, "Tidak terdeteksi sertifikat lomba/kompetisi yang valid (butuh kata kunci sertifikat + penghargaan).", wordCount = wordCount)
                } else {
                    val isNationalOrIntl = listOf("international", "internasional", "national", "nasional", "osn", "gold", "silver", "1st", "juara 1", "juara 2").any { it in lower }
                    val pts = if (isNationalOrIntl) 15 else 8
                    VerificationResult(true, "Sertifikat kompetisi terverifikasi (+$pts poin holistik).", verifiedPoints = pts, detectedKeywords = hits, wordCount = wordCount)
                }
            }
            "VOLUNTEERING" -> {
                val hits = listOf("volunteer", "volunteering", "relawan", "community", "social", "pengabdian", "certificate", "sertifikat", "hours", "organization", "organisasi").filter { it in lower }
                if (hits.size < 2 || wordCount < 8) {
                    VerificationResult(false, "Tidak terdeteksi bukti volunteering/organisasi yang valid.", wordCount = wordCount)
                } else {
                    VerificationResult(true, "Bukti volunteering terverifikasi (+8 poin holistik).", verifiedPoints = 8, detectedKeywords = hits, wordCount = wordCount)
                }
            }
            "COURSE" -> {
                val hits = listOf("certificate", "completed", "successfully", "course", "specialization", "coursera", "edx", "mit", "udemy", "opencv", "ros", "robotics", "control", "linear algebra").filter { it in lower }
                if (hits.size < 2 || wordCount < 8) {
                    VerificationResult(false, "Tidak terdeteksi sertifikat kursus/MOOC yang valid.", wordCount = wordCount)
                } else {
                    val isTechRelevant = listOf("robotics", "vision", "opencv", "control", "ros", "embedded", "python", "c++", "calculus", "linear algebra", "machine learning", "ai").any { it in lower }
                    val pts = if (isTechRelevant) 10 else 5
                    VerificationResult(true, "Sertifikat kursus terverifikasi (+$pts poin).", verifiedPoints = pts, detectedKeywords = hits, wordCount = wordCount)
                }
            }
            else -> {
                if (wordCount < 12) {
                    VerificationResult(false, "Teks dokumen terlalu sedikit ($wordCount kata). Unggah dokumen asli yang lengkap.", wordCount = wordCount)
                } else {
                    VerificationResult(true, "Berkas terbaca ($wordCount kata).", wordCount = wordCount)
                }
            }
        }
    }

    private fun verifyLegalDocument(lower: String, titleHint: String, wordCount: Int): VerificationResult {
        return when {
            "apostille" in titleHint -> {
                val hits = listOf("apostille", "hague", "convention", "kemenkumham", "ahu", "legalisasi", "hayes", "la haye").filter { it in lower }
                if (hits.isEmpty()) {
                    VerificationResult(false, "Dokumen tidak memuat tanda Apostille / Kemenkumham AHU / Hague Convention.", wordCount = wordCount)
                } else {
                    VerificationResult(true, "Dokumen Apostille terverifikasi (${hits.joinToString()}).", detectedKeywords = hits, wordCount = wordCount)
                }
            }
            "paspor" in titleHint || "passport" in titleHint -> {
                val hits = listOf("passport", "paspor", "republik indonesia", "imigrasi", "p<idn", "nationality", "expiry", "date of birth").filter { it in lower }
                if (hits.isEmpty()) {
                    VerificationResult(false, "Tidak terdeteksi identitas paspor yang valid.", wordCount = wordCount)
                } else {
                    VerificationResult(true, "Halaman paspor terverifikasi.", detectedKeywords = hits, wordCount = wordCount)
                }
            }
            else -> {
                val hits = listOf("ijazah", "transkrip", "transcript", "diploma", "certificate", "sworn", "tersumpah", "translator", "penerjemah", "grades", "madrasah", "school").filter { it in lower }
                if (hits.size < 2 || wordCount < 15) {
                    VerificationResult(false, "Tidak terdeteksi ijazah/transkrip terjemahan tersumpah yang valid.", wordCount = wordCount)
                } else {
                    VerificationResult(true, "Ijazah/transkrip terjemahan terverifikasi.", detectedKeywords = hits, wordCount = wordCount)
                }
            }
        }
    }

    private fun verifyLanguageCertificate(cat: String, lower: String, raw: String, wordCount: Int): VerificationResult {
        val isIelts = "ielts" in lower || "test report form" in lower || "overall band" in lower
        val isToeic = "toeic" in lower || "listening and reading" in lower
        val isToefl = "toefl" in lower
        val isTopik = "topik" in lower || "test of proficiency in korean" in lower
        val isJlpt = "jlpt" in lower || "japanese-language proficiency" in lower

        if (!isIelts && !isToeic && !isToefl && !isTopik && !isJlpt) {
            return VerificationResult(false, "Tidak ditemukan identitas tes bahasa (IELTS/TOEIC/TOEFL/TOPIK/JLPT) dalam berkas.", wordCount = wordCount)
        }

        // Reject explicit category mismatch (e.g. uploading TOEIC certificate into IELTS slot)
        when (cat) {
            "LANGUAGE_IELTS" -> if (!isIelts) {
                val detected = when {
                    isToeic -> "TOEIC"
                    isToefl -> "TOEFL"
                    isTopik -> "TOPIK"
                    isJlpt -> "JLPT"
                    else -> "tes bahasa lain"
                }
                return VerificationResult(false, "Kategori yang dipilih IELTS, tetapi berkas terdeteksi sebagai $detected. Pilih kategori yang sesuai.", wordCount = wordCount)
            }
            "LANGUAGE_TOEIC" -> if (!isToeic) {
                val detected = when {
                    isIelts -> "IELTS"
                    isToefl -> "TOEFL"
                    isTopik -> "TOPIK"
                    isJlpt -> "JLPT"
                    else -> "tes bahasa lain"
                }
                return VerificationResult(false, "Kategori yang dipilih TOEIC, tetapi berkas terdeteksi sebagai $detected. Pilih kategori yang sesuai.", wordCount = wordCount)
            }
            "LANGUAGE_TOPIK" -> if (!isTopik) {
                return VerificationResult(false, "Kategori yang dipilih TOPIK, tetapi berkas bukan sertifikat TOPIK.", wordCount = wordCount)
            }
            "LANGUAGE_JLPT" -> if (!isJlpt) {
                return VerificationResult(false, "Kategori yang dipilih JLPT, tetapi berkas bukan sertifikat JLPT.", wordCount = wordCount)
            }
        }

        if (isIelts || cat == "LANGUAGE_IELTS") {
            // Strict priority tiers: Overall Band/Score -> Band Score (ignoring "9-band scale") -> IELTS X.0/X.5 -> last X.0/X.5
            val overallMatch = Regex("(?i)overall\\s*(?:band\\s*score|band|score|result)[^0-9]{0,16}([3-9](?:\\.[05])?)(?![0-9])").find(raw)
            val bandScoreMatch = Regex("(?i)(?<!9[-\\s])band\\s*score[^0-9]{0,18}([3-9](?:\\.[05])?)(?![0-9])").find(raw)
            val ieltsDecimalMatch = Regex("(?i)ielts(?!\\s*9\\s*-?\\s*band)[^0-9]{0,20}([3-9]\\.[05])(?![0-9])").find(raw)
            val fallbackLastDecimal = Regex("\\b([4-8]\\.[05]|9\\.0)\\b").findAll(raw).lastOrNull()
            val match = overallMatch ?: bandScoreMatch ?: ieltsDecimalMatch ?: fallbackLastDecimal
            val score = match?.groupValues?.get(1)?.toDoubleOrNull()
            if (score == null || score < 3.0 || score > 9.0) {
                return VerificationResult(false, "Sertifikat IELTS terdeteksi, namun angka Overall Band Score (mis. 5.5 / 6.5) tidak terbaca jelas.", wordCount = wordCount)
            }
            val pts = ((score - 5.0) * 10).toInt().coerceAtLeast(4)
            return VerificationResult(true, "IELTS Band $score terverifikasi.", extractedScore = score, verifiedPoints = pts, detectedKeywords = listOf("IELTS"), wordCount = wordCount)
        }

        if (isToeic || cat == "LANGUAGE_TOEIC") {
            // Strict priority tiers: Total Score -> TOEIC score -> highest valid multiple-of-5 score (200..990)
            val totalMatch = Regex("(?i)total\\s*(?:score)?[^0-9]{0,18}([2-9][0-9]{2})(?![0-9])").find(raw)
            val toeicMatch = Regex("(?i)toeic[^0-9]{0,24}([2-9][0-9]{2})(?![0-9])").find(raw)
            val candidateScores = Regex("\\b([2-9][0-9]{2})\\b").findAll(raw)
                .mapNotNull { it.groupValues[1].toIntOrNull() }
                .filter { it in 200..990 && it % 5 == 0 }
                .toList()
            val score = totalMatch?.groupValues?.get(1)?.toDoubleOrNull()
                ?: toeicMatch?.groupValues?.get(1)?.toDoubleOrNull()
                ?: candidateScores.maxOrNull()?.toDouble()
            if (score == null || score < 200.0 || score > 990.0) {
                return VerificationResult(false, "Sertifikat TOEIC terdeteksi, namun Total Score (200-990) tidak terbaca.", wordCount = wordCount)
            }
            val pts = if (score >= 720) 14 else 7
            return VerificationResult(true, "TOEIC ${score.toInt()} terverifikasi.", extractedScore = score, verifiedPoints = pts, detectedKeywords = listOf("TOEIC"), wordCount = wordCount)
        }

        if (isTopik || cat == "LANGUAGE_TOPIK") {
            val match = Regex("(?i)(?:level|grade|topik)[^1-6]{0,12}([1-6])").find(raw)
            val lvl = match?.groupValues?.get(1)?.toDoubleOrNull() ?: 1.0
            val pts = (lvl * 4).toInt()
            return VerificationResult(true, "TOPIK Level ${lvl.toInt()} terverifikasi.", extractedScore = lvl, verifiedPoints = pts, detectedKeywords = listOf("TOPIK"), wordCount = wordCount)
        }

        if (isJlpt || cat == "LANGUAGE_JLPT") {
            val match = Regex("(?i)\\bN([1-5])\\b").find(raw)
            val lvl = match?.groupValues?.get(1)?.toDoubleOrNull() ?: 5.0
            val pts = ((6 - lvl) * 4).toInt()
            return VerificationResult(true, "JLPT N${lvl.toInt()} terverifikasi.", extractedScore = lvl, verifiedPoints = pts, detectedKeywords = listOf("JLPT"), wordCount = wordCount)
        }

        val toeflMatch = Regex("(?i)(?:total\\s*score|toefl\\s*ibt|score)[^0-9]{0,16}(1[0-2][0-9]|[6-9][0-9])(?![0-9])").find(raw)
        val toeflScore = toeflMatch?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it in 60.0..120.0 }
        return VerificationResult(
            true,
            if (toeflScore != null) "TOEFL iBT ${toeflScore.toInt()} terverifikasi." else "Sertifikat bahasa terverifikasi.",
            extractedScore = toeflScore,
            verifiedPoints = 8,
            detectedKeywords = listOf("TOEFL"),
            wordCount = wordCount
        )
    }

    private fun verifyStandardizedTest(lower: String, raw: String, wordCount: Int): VerificationResult {
        val tokenPatterns = listOf(
            "SAT" to Regex("\\bsat\\b"),
            "ACT" to Regex("\\bact\\b"),
            "UTBK" to Regex("\\butbk\\b"),
            "SNBT" to Regex("\\bsnbt\\b"),
            "AP CALCULUS" to Regex("\\bap\\s+calculus\\b"),
            "IB DIPLOMA" to Regex("\\bib\\s+diploma\\b"),
            "A-LEVEL" to Regex("\\ba-?level\\b"),
            "COLLEGE BOARD" to Regex("\\bcollege\\s+board\\b"),
            "SNPMB" to Regex("\\bsnpmb\\b")
        )
        val hits = tokenPatterns.filter { (_, rx) -> rx.containsMatchIn(lower) }.map { it.first }
        if (hits.isEmpty()) {
            return VerificationResult(false, "Tidak terdeteksi skor Standardized Test resmi (SAT/ACT/UTBK/IB/A-Level).", wordCount = wordCount)
        }
        val labeledScore = Regex("(?i)(?:total|composite|overall|skor|score|sat|utbk)[^0-9]{0,18}(1[0-6][0-9]{2}|[4-9][0-9]{2})(?![0-9])").find(raw)
        val score = labeledScore?.groupValues?.get(1)?.toDoubleOrNull() ?: 1.0
        return VerificationResult(true, "Standardized Test terverifikasi (${hits.first()}).", extractedScore = score, verifiedPoints = 20, detectedKeywords = hits, wordCount = wordCount)
    }

    suspend fun verifyFileOnDevice(
        context: Context,
        file: File,
        category: String,
        docTitleHint: String = ""
    ): VerificationResult = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext VerificationResult(false, "File tidak ditemukan.")
        val bytes = file.readBytes()
        val hash = sha256Hex(bytes)

        val isPdf = bytes.size >= 4 &&
            bytes[0] == '%'.code.toByte() &&
            bytes[1] == 'P'.code.toByte() &&
            bytes[2] == 'D'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()

        val extractedText = if (isPdf) {
            extractTextFromPdf(context, file)
        } else {
            extractTextFromImage(file)
        }

        if (extractedText.isBlank()) {
            return@withContext VerificationResult(
                accepted = false,
                reason = "File gagal diekstrak atau gambar terlalu buram/polos. Unggah PDF asli atau foto beresolusi minimal 400x400px.",
                sha256 = hash
            )
        }

        val res = verifyExtractedText(category, extractedText, file.length(), docTitleHint)
        res.copy(sha256 = hash)
    }

    private suspend fun extractTextFromPdf(context: Context, file: File): String {
        if (!pdfBoxReady) {
            runCatching {
                PDFBoxResourceLoader.init(context.applicationContext)
                pdfBoxReady = true
            }
        }
        val pdfBoxText = runCatching {
            PDDocument.load(file).use { doc ->
                PDFTextStripper().apply {
                    startPage = 1
                    endPage = minOf(doc.numberOfPages, 4)
                }.getText(doc)
            }
        }.getOrDefault("")

        if (pdfBoxText.trim().length >= 25) return pdfBoxText

        // Scanned PDF fallback: render first 3 pages and run offline ML Kit OCR
        val sb = StringBuilder()
        runCatching {
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            pfd.use { d ->
                PdfRenderer(d).use { renderer ->
                    val pages = minOf(renderer.pageCount, 3)
                    for (i in 0 until pages) {
                        renderer.openPage(i).use { page ->
                            val bmp = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            sb.append(runMlKitOcr(bmp)).append("\n")
                            bmp.recycle()
                        }
                    }
                }
            }
        }
        return sb.toString()
    }

    private suspend fun extractTextFromImage(file: File): String {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
        if (boundsOpts.outWidth < 300 || boundsOpts.outHeight < 300) return ""

        // Downsample giant camera images safely to ~2048px max edge so OCR stays fast and OOM-free
        var inSample = 1
        while ((boundsOpts.outWidth / inSample) > 2048 || (boundsOpts.outHeight / inSample) > 2048) {
            inSample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inSampleSize = inSample
        }
        var bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return ""
        bmp = applyExifOrientationIfNeeded(file, bmp)

        if (isBlankImage(bmp)) {
            bmp.recycle()
            return ""
        }
        val ocr = runMlKitOcr(bmp)
        bmp.recycle()
        return ocr
    }

    private fun applyExifOrientationIfNeeded(file: File, src: Bitmap): Bitmap {
        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val deg = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (deg == 0f) return src
        return runCatching {
            val m = Matrix().apply { postRotate(deg) }
            val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
            if (rotated !== src) src.recycle()
            rotated
        }.getOrDefault(src)
    }

    private fun isBlankImage(bmp: Bitmap): Boolean {
        var minLum = 255
        var maxLum = 0
        val stepX = (bmp.width / 20).coerceAtLeast(1)
        val stepY = (bmp.height / 20).coerceAtLeast(1)
        for (x in 0 until bmp.width step stepX) {
            for (y in 0 until bmp.height step stepY) {
                val p = bmp.getPixel(x, y)
                val lum = (Color.red(p) * 30 + Color.green(p) * 59 + Color.blue(p) * 11) / 100
                if (lum < minLum) minLum = lum
                if (lum > maxLum) maxLum = lum
            }
        }
        return (maxLum - minLum) < 18
    }

    private suspend fun runMlKitOcr(bitmap: Bitmap): String = suspendCancellableCoroutine { cont ->
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val image = InputImage.fromBitmap(bitmap, 0)
        cont.invokeOnCancellation { runCatching { recognizer.close() } }
        recognizer.process(image)
            .addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result.text)
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume("")
            }
            .addOnCompleteListener {
                runCatching { recognizer.close() }
            }
    }
}
