package com.lockin.app.service

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class AiCoachUiState(
    val isLoading: Boolean = false,
    val activeContext: String = "",
    val responseText: String? = null,
    val errorMessage: String? = null,
    val modelUsed: String = GeminiAiCoach.MODEL_ID
)

/**
 * Tier-2 Optional Multimodal AI Coach powered by Gemini 2.5 Flash (BYOK free Google AI Studio key).
 * Tier-1 deterministic BKT/FSRS, math/unit/trap parser, local Canvas OCR, DSP audio, and Writing NLP
 * remain 100% offline. When an API key is configured, users can invoke deep multimodal analysis:
 * - Handwritten Canvas PNG Vision audit (step-by-step error pinpointing)
 * - Sentence-by-sentence IELTS/Research Writing critique + Band 7.5+ rewrite
 * - Speaking transcript + acoustic DSP coaching
 * - Personalized Socratic hint without spoiling the final answer
 */
class GeminiAiCoach(
    private val http: OkHttpClient,
    private val json: Json
) {
    companion object {
        const val MODEL_ID = "gemini-2.5-flash"
        private const val ENDPOINT =
            "https://generativelanguage.googleapis.com/v1beta/models/$MODEL_ID:generateContent"
    }

    suspend fun testConnection(apiKey: String): Result<String> {
        val clean = apiKey.trim()
        if (clean.length < 15) {
            return Result.failure(IllegalArgumentException("API Key terlalu pendek. Ambil kunci gratis di aistudio.google.com/apikey."))
        }
        return callGemini(
            apiKey = clean,
            systemInstruction = "Jawab sangat singkat dalam Bahasa Indonesia tanpa markdown berlebihan.",
            userPrompt = "Balas persis satu kalimat: Koneksi Gemini 2.5 Flash untuk Scholarin aktif dan siap menganalisis.",
            pngBytes = null,
            maxOutputTokens = 80
        )
    }

    suspend fun auditCanvasHandwriting(
        apiKey: String,
        problemPrompt: String,
        expectedAnswer: String?,
        solutionSteps: List<String>,
        userAnswer: String,
        ocrText: String,
        pngBytes: ByteArray?
    ): Result<String> {
        val system = """
Kamu adalah tutor matematika, fisika, dan masuk universitas riset (SH Debrecen CS, MEXT Math B/Physics, GKS-U POSTECH/UNIST).
Analisis coretan tulisan tangan siswa di gambar secara teliti baris demi baris.
Aturan ketat:
1. Tulis dalam Bahasa Indonesia yang jernih, tegas, langsung ke poin, tanpa basa-basi, dan TANPA em dash atau en dash.
2. Struktur wajib (maksimal 180 kata):
   - Langkah Benar: sebutkan baris/bagian yang sudah tepat.
   - Titik Salah / Kurang Efisien: tunjuk persis baris mana tanda, rumus, atau aljabarnya meleset.
   - Langkah Perbaikan: beri 1-2 langkah konkret untuk membenarkan coretan siswa.
3. Jika gambar kosong atau tidak terbaca, katakan jujur bagian mana yang kabur.
        """.trimIndent()

        val prompt = buildString {
            appendLine("Soal: $problemPrompt")
            if (!expectedAnswer.isNullOrBlank()) appendLine("Kunci jawaban target (jangan sekadar menyalin mentah tanpa analisis): $expectedAnswer")
            if (solutionSteps.isNotEmpty()) appendLine("Alur referensi: ${solutionSteps.joinToString(" -> ")}")
            if (userAnswer.isNotBlank()) appendLine("Jawaban akhir yang diketik siswa: $userAnswer")
            if (ocrText.isNotBlank()) appendLine("Hasil OCR lokal: $ocrText")
            appendLine("Periksa coretan pada gambar dan tunjukkan kesalahan atau ketidak-efisienan terkecil.")
        }
        return callGemini(apiKey, system, prompt, pngBytes, maxOutputTokens = 480)
    }

    suspend fun critiqueWritingDeep(
        apiKey: String,
        promptTitle: String,
        promptTask: String,
        essay: String,
        localBand: Double,
        localWeaknesses: List<String>
    ): Result<String> {
        val system = """
Kamu adalah penguji IELTS Academic Writing (Band 7.5+) dan reviewer esai beasiswa riset STEM (GKS/MEXT/SH).
Analisis tulisan siswa secara bedah kalimat per kalimat.
Aturan ketat:
1. Tulis dalam Bahasa Indonesia (kutipan dan rewrite dalam Bahasa Inggris), langsung ke inti, TANPA em dash atau en dash.
2. Struktur wajib (maksimal 240 kata):
   - 3 Perbaikan Kalimat Spesifik: kutip kalimat asli siswa yang lemah/salah grammar/repetitif lalu tulis versi perbaikannya dan jelaskan singkat kenapa.
   - Kelemahan Struktur & Argumen: cek apakah menjawab prompt, kohesi, dan presisi akademik.
   - Contoh Upgrade Band 7.5+: tulis ulang 1 paragraf terlemah siswa (3-4 kalimat) menjadi standar Band 7.5+ dengan ide asli siswa.
        """.trimIndent()

        val prompt = buildString {
            appendLine("Track/Prompt: $promptTitle")
            appendLine("Instruksi Prompt: $promptTask")
            appendLine("Estimasi lokal: Band ~$localBand | Tag kelemahan lokal: ${localWeaknesses.joinToString(", ")}")
            appendLine("Tulisan siswa:")
            appendLine(essay.take(3500))
        }
        return callGemini(apiKey, system, prompt, pngBytes = null, maxOutputTokens = 620)
    }

    suspend fun critiqueSpeakingDeep(
        apiKey: String,
        promptTitle: String,
        transcript: String,
        dspSummary: String
    ): Result<String> {
        val system = """
Kamu adalah pelatih IELTS Speaking (Band 7.5+) dan pewawancara beasiswa STEM internasional (Debrecen, POSTECH, UNIST, MEXT).
Analisis transkrip ucapan dan data akustik siswa secara detail.
Aturan ketat:
1. Tulis dalam Bahasa Indonesia (contoh kalimat dalam Bahasa Inggris), langsung ke poin, TANPA em dash atau en dash.
2. Struktur wajib (maksimal 220 kata):
   - Diagnosis Diksi & Struktur: tunjukkan frasa yang terbata, terlalu informal, filler, atau kurang jelas logikanya.
   - Kalimat Jembatan Siap Pakai: beri 3 frasa transisi konkret untuk mengganti jeda/filler siswa.
   - Versi Jawaban Band 7.5+: susun ulang jawaban siswa (4-5 kalimat) agar terdengar terstruktur, teknis, dan natural saat diucapkan.
        """.trimIndent()

        val prompt = buildString {
            appendLine("Pertanyaan / Prompt: $promptTitle")
            appendLine("Ringkasan Akustik DSP: $dspSummary")
            appendLine("Transkrip Ucapan Siswa: ${transcript.ifBlank { "(Transkrip kosong, berikan panduan struktur lisan untuk prompt ini)" }}")
        }
        return callGemini(apiKey, system, prompt, pngBytes = null, maxOutputTokens = 560)
    }

    suspend fun explainSocraticHint(
        apiKey: String,
        problemPrompt: String,
        levelLabel: String,
        userDraft: String,
        ocrText: String
    ): Result<String> {
        val system = """
Kamu adalah tutor Sokratik untuk persiapan ujian masuk universitas STEM.
Aturan MUTLAK:
1. JANGAN PERNAH menuliskan jawaban akhir atau angka hasil akhir soal.
2. Sesuaikan kedalaman penjelasan dengan level siswa ($levelLabel).
3. Tulis dalam Bahasa Indonesia, maksimal 110 kata, TANPA em dash atau en dash.
4. Fokus memandu langkah pertama atau menunjukkan jebakan spesifik dari draf siswa agar siswa bisa menemukan jawaban sendiri.
        """.trimIndent()

        val prompt = buildString {
            appendLine("Level siswa: $levelLabel")
            appendLine("Soal: $problemPrompt")
            if (userDraft.isNotBlank()) appendLine("Jawaban / draf saat ini: $userDraft")
            if (ocrText.isNotBlank()) appendLine("Coretan OCR: $ocrText")
            appendLine("Beri 1 panduan Sokratik yang tajam tanpa membocorkan hasil akhir.")
        }
        return callGemini(apiKey, system, prompt, pngBytes = null, maxOutputTokens = 260)
    }

    private suspend fun callGemini(
        apiKey: String,
        systemInstruction: String,
        userPrompt: String,
        pngBytes: ByteArray?,
        maxOutputTokens: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("API Key Gemini belum diisi. Buka tab Recap -> AI Coach untuk memasukkan kunci gratis Google AI Studio.")
            )
        }

        runCatching {
            val parts = buildJsonArray {
                add(buildJsonObject { put("text", JsonPrimitive(userPrompt)) })
                if (pngBytes != null && pngBytes.isNotEmpty()) {
                    val b64 = Base64.encodeToString(pngBytes, Base64.NO_WRAP)
                    add(
                        buildJsonObject {
                            put(
                                "inline_data",
                                buildJsonObject {
                                    put("mime_type", JsonPrimitive("image/png"))
                                    put("data", JsonPrimitive(b64))
                                }
                            )
                        }
                    )
                }
            }

            val bodyObj = buildJsonObject {
                put(
                    "system_instruction",
                    buildJsonObject {
                        put(
                            "parts",
                            buildJsonArray {
                                add(buildJsonObject { put("text", JsonPrimitive(systemInstruction)) })
                            }
                        )
                    }
                )
                put(
                    "contents",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("role", JsonPrimitive("user"))
                                put("parts", parts)
                            }
                        )
                    }
                )
                put(
                    "generationConfig",
                    buildJsonObject {
                        put("temperature", JsonPrimitive(0.25))
                        put("maxOutputTokens", JsonPrimitive(maxOutputTokens))
                    }
                )
            }

            val req = Request.Builder()
                .url(ENDPOINT)
                .header("x-goog-api-key", cleanKey)
                .header("Content-Type", "application/json")
                .post(bodyObj.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val detail = parseGeminiError(raw)
                    val msg = when (resp.code) {
                        400 -> "Permintaan ditolak Gemini (400): $detail"
                        401, 403 -> "API Key Gemini tidak valid atau akses ditolak (${resp.code}). Cek ulang di Google AI Studio."
                        429 -> "Kuota gratis sementara penuh (429). Tunggu 1 menit lalu coba lagi, atau gunakan analisis offline Tier-1."
                        else -> "Server Gemini bermasalah (${resp.code}): $detail"
                    }
                    error(msg)
                }
                extractCandidateText(raw)
                    ?: error("Respon Gemini kosong. Coba ulangi beberapa detik lagi.")
            }
        }
    }

    private fun extractCandidateText(rawJson: String): String? = runCatching {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val candidates = root["candidates"]?.jsonArray ?: return null
        val first = candidates.firstOrNull()?.jsonObject ?: return null
        val content = first["content"]?.jsonObject ?: return null
        val parts = content["parts"]?.jsonArray ?: return null
        val text = parts.mapNotNull { part ->
            (part as? JsonObject)?.get("text")?.jsonPrimitive?.content
        }.joinToString("\n").trim()
        text.replace("\u2014", ",").replace("\u2013", "-").takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun parseGeminiError(rawJson: String): String = runCatching {
        val root = json.parseToJsonElement(rawJson).jsonObject
        root["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content?.take(140)
            ?: "Tidak diketahui"
    }.getOrDefault("Tidak diketahui")
}
