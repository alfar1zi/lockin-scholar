package com.lockin.app.service

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

class PdfAndDocumentManager(
    private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    private fun pdfDir(): File = File(context.filesDir, "pdfs").apply { mkdirs() }
    private fun docsDir(): File = File(context.filesDir, "docs").apply { mkdirs() }
    private fun tempDir(): File = File(context.cacheDir, "verify_tmp").apply { mkdirs() }

    suspend fun downloadGuidelinePdf(scholarshipId: String, url: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder().url(url).build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        error("HTTP ${resp.code}: Gagal mengunduh PDF resmi")
                    }
                    val contentType = resp.header("Content-Type").orEmpty()
                    val bodyBytes = resp.body?.bytes() ?: error("Respons kosong")
                    val isPdfMagic = bodyBytes.size >= 4 &&
                        bodyBytes[0] == '%'.code.toByte() &&
                        bodyBytes[1] == 'P'.code.toByte() &&
                        bodyBytes[2] == 'D'.code.toByte() &&
                        bodyBytes[3] == 'F'.code.toByte()
                    if (!isPdfMagic && !contentType.contains("pdf", ignoreCase = true)) {
                        error("Tautan mengarah ke halaman web, bukan file PDF langsung. Buka lewat Chrome.")
                    }
                    val outFile = File(pdfDir(), "${scholarshipId}_guideline.pdf")
                    FileOutputStream(outFile).use { it.write(bodyBytes) }
                    outFile.absolutePath
                }
            }
        }

    suspend fun copyUriToTempFile(prefix: String, uri: Uri): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val mime = resolver.getType(uri).orEmpty()
                val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Tidak dapat membaca berkas")
                val isPdfMagic = rawBytes.size >= 4 &&
                    rawBytes[0] == '%'.code.toByte() && rawBytes[1] == 'P'.code.toByte() &&
                    rawBytes[2] == 'D'.code.toByte() && rawBytes[3] == 'F'.code.toByte()
                val isPngMagic = rawBytes.size >= 4 &&
                    rawBytes[0] == 0x89.toByte() && rawBytes[1] == 0x50.toByte() &&
                    rawBytes[2] == 0x4E.toByte() && rawBytes[3] == 0x47.toByte()
                val isJpgMagic = rawBytes.size >= 2 &&
                    rawBytes[0] == 0xFF.toByte() && rawBytes[1] == 0xD8.toByte()
                val ext = when {
                    isPdfMagic || mime.contains("pdf", true) -> "pdf"
                    isPngMagic || mime.contains("png", true) -> "png"
                    isJpgMagic || mime.contains("jpeg", true) || mime.contains("jpg", true) -> "jpg"
                    mime.contains("webp", true) -> "webp"
                    else -> "bin"
                }
                val tmp = File(tempDir(), "${prefix}_${System.currentTimeMillis()}.$ext")
                FileOutputStream(tmp).use { output -> output.write(rawBytes) }
                tmp
            }
        }

    fun promoteTempToVault(tempFile: File, targetId: String): File {
        val ext = tempFile.extension.ifBlank { "pdf" }
        val dest = File(docsDir(), "${targetId}.$ext")
        tempFile.copyTo(dest, overwrite = true)
        tempFile.delete()
        return dest
    }

    fun openFileExternally(path: String) {
        val file = File(path)
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mime = when {
            path.endsWith(".pdf", true) -> "application/pdf"
            path.endsWith(".png", true) -> "image/png"
            path.endsWith(".jpg", true) -> "image/jpeg"
            path.endsWith(".json", true) -> "application/json"
            else -> "*/*"
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    suspend fun renderPdfThumbnails(path: String, maxPages: Int = 15): Result<List<Bitmap>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(path)
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                pfd.use { descriptor ->
                    PdfRenderer(descriptor).use { renderer ->
                        val count = minOf(renderer.pageCount, maxPages)
                        val bitmaps = mutableListOf<Bitmap>()
                        for (i in 0 until count) {
                            renderer.openPage(i).use { page ->
                                val scale = (1100f / page.width.coerceAtLeast(1)).coerceIn(0.8f, 1.5f)
                                val bw = (page.width * scale).toInt().coerceAtLeast(320)
                                val bh = (page.height * scale).toInt().coerceAtLeast(320)
                                val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                bitmaps.add(bmp)
                            }
                        }
                        bitmaps
                    }
                }
            }
        }
}
