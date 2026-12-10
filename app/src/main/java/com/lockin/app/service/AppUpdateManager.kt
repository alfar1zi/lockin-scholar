package com.lockin.app.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.lockin.app.BuildConfig
import com.lockin.app.data.local.AppDatabase
import com.lockin.app.data.preferences.LockInPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

@Serializable
private data class GitHubReleaseResponse(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubReleaseAsset> = emptyList()
)

@Serializable
private data class GitHubReleaseAsset(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val downloadUrl: String = ""
)

data class AppUpdateInfo(
    val tagName: String,
    val versionName: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkName: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val checksumsUrl: String?
)

data class AppUpdateState(
    val checking: Boolean = false,
    val downloading: Boolean = false,
    val downloadProgress: Int = 0,
    val availableUpdate: AppUpdateInfo? = null,
    val verifiedApkPath: String? = null,
    val needsInstallPermission: Boolean = false,
    val statusMessage: String? = null,
    val lastCheckedEpoch: Long = 0L
)

/**
 * Zero-data-loss GitHub Releases auto-updater:
 * 1. Queries latest published GitHub Release and compares SemVer strictly.
 * 2. Streams APK into cache/updates/ and verifies APK magic header + SHA-256 against checksums.txt.
 * 3. Runs SQLite PRAGMA wal_checkpoint(FULL) and saves an automatic pre-update JSON backup
 *    before invoking Android's PackageInstaller so BKT progress, recordings, and settings stay intact.
 */
class AppUpdateManager(
    private val context: Context,
    private val http: OkHttpClient,
    private val json: Json,
    private val db: AppDatabase,
    private val prefs: LockInPreferences,
    private val backupManager: CloudAccountBackupManager
) {
    suspend fun checkLatestRelease(
        repo: String = BuildConfig.GITHUB_UPDATE_REPO,
        currentVersion: String = BuildConfig.VERSION_NAME
    ): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanRepo = repo.trim().removePrefix("https://github.com/").trim('/')
            require(cleanRepo.contains("/")) { "Format repositori update tidak valid." }

            val request = Request.Builder()
                .url("https://api.github.com/repos/$cleanRepo/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Scholarin/$currentVersion")
                .build()

            http.newCall(request).execute().use { resp ->
                if (resp.code == 404) {
                    return@runCatching null
                }
                if (resp.code == 403 || resp.code == 429) {
                    error("Batas akses API GitHub tercapai sementara (HTTP ${resp.code}). Coba lagi beberapa menit lagi.")
                }
                if (!resp.isSuccessful) {
                    error("GitHub merespons HTTP ${resp.code}.")
                }
                val body = resp.body?.string().orEmpty()
                val release = json.decodeFromString<GitHubReleaseResponse>(body)
                if (release.draft || release.prerelease || release.tagName.isBlank()) {
                    return@runCatching null
                }
                if (!isNewerVersion(release.tagName, currentVersion)) {
                    return@runCatching null
                }

                val apkAsset = release.assets.firstOrNull {
                    it.name.endsWith(".apk", ignoreCase = true) && it.downloadUrl.isNotBlank()
                } ?: error("Rilis ${release.tagName} belum melampirkan file APK.")

                val checksumsAsset = release.assets.firstOrNull {
                    val lower = it.name.lowercase()
                    (lower == "checksums.txt" || lower.endsWith(".sha256") || lower.contains("checksum")) &&
                        it.downloadUrl.isNotBlank()
                }

                AppUpdateInfo(
                    tagName = release.tagName,
                    versionName = normalizeVersion(release.tagName),
                    releaseNotes = release.body.trim().ifBlank { "Pembaruan sistem dan peningkatan stabilitas." },
                    htmlUrl = release.htmlUrl,
                    apkName = apkAsset.name,
                    apkUrl = apkAsset.downloadUrl,
                    apkSizeBytes = apkAsset.size,
                    checksumsUrl = checksumsAsset?.downloadUrl
                )
            }
        }
    }

    suspend fun downloadVerifyAndPrepareInstall(
        info: AppUpdateInfo,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { old -> runCatching { old.delete() } }

            val safeName = info.apkName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val partFile = File(updatesDir, "$safeName.part")
            val finalFile = File(updatesDir, safeName)

            val apkReq = Request.Builder()
                .url(info.apkUrl)
                .header("User-Agent", "Scholarin/${BuildConfig.VERSION_NAME}")
                .build()

            val digest = MessageDigest.getInstance("SHA-256")
            var totalRead = 0L
            var firstFour = ByteArray(4)
            var firstFourFilled = 0

            http.newCall(apkReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Unduhan APK gagal (HTTP ${resp.code}).")
                }
                val body = resp.body ?: error("Body unduhan APK kosong.")
                val expectedBytes = body.contentLength().takeIf { it > 0L } ?: info.apkSizeBytes
                var lastPct = -1

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { out ->
                        val buf = ByteArray(8192)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            if (firstFourFilled < 4) {
                                val take = minOf(4 - firstFourFilled, n)
                                System.arraycopy(buf, 0, firstFour, firstFourFilled, take)
                                firstFourFilled += take
                            }
                            out.write(buf, 0, n)
                            digest.update(buf, 0, n)
                            totalRead += n
                            if (expectedBytes > 0L) {
                                val pct = ((totalRead * 100L) / expectedBytes).toInt().coerceIn(0, 99)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    onProgress(pct)
                                }
                            }
                        }
                        out.flush()
                    }
                }
            }

            // 1. Validate ZIP/APK magic bytes ('PK\x03\x04') and minimum reasonable APK size
            val isZipMagic = firstFourFilled == 4 &&
                firstFour[0] == 0x50.toByte() &&
                firstFour[1] == 0x4B.toByte() &&
                firstFour[2] == 0x03.toByte() &&
                firstFour[3] == 0x04.toByte()
            if (!isZipMagic || totalRead < 1_000_000L) {
                partFile.delete()
                error("File APK korup atau tidak lengkap. Pemasangan dibatalkan.")
            }

            // 2. Verify SHA-256 checksum against release checksums.txt (fail closed: never install unverified APK)
            val computedSha = digest.digest().joinToString("") { "%02x".format(it) }
            val checksumsUrl = info.checksumsUrl
            if (checksumsUrl.isNullOrBlank()) {
                partFile.delete()
                error("Rilis ini tidak menyertakan checksums.txt. Pemasangan dibatalkan demi keamanan data.")
            }
            val checksumReq = Request.Builder()
                .url(checksumsUrl)
                .header("User-Agent", "Scholarin/${BuildConfig.VERSION_NAME}")
                .build()
            val checksumText = http.newCall(checksumReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    partFile.delete()
                    error("Gagal mengunduh checksums.txt (HTTP ${resp.code}).")
                }
                resp.body?.string().orEmpty()
            }
            val expectedSha = parseSha256ForAsset(checksumText, info.apkName)
            if (expectedSha == null || !expectedSha.equals(computedSha, ignoreCase = true)) {
                partFile.delete()
                error("Verifikasi SHA-256 tidak cocok! Pemasangan dibatalkan demi integritas data.")
            }

            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            // 3. Flush Room SQLite WAL cleanly into main .db file before upgrade
            runCatching {
                db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { cursor ->
                    cursor.moveToFirst()
                }
            }

            // 4. Write automatic pre-update safety snapshot so progress can never be lost
            val snapshot = backupManager.buildSnapshot()
            val backupDir = File(context.filesDir, "docs").apply { mkdirs() }
            val tmpBackup = File(backupDir, "pre_update_backup.json.tmp")
            val safeVersion = BuildConfig.VERSION_NAME.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val backupFile = File(backupDir, "pre_update_backup_v$safeVersion.json")
            tmpBackup.writeText(json.encodeToString(snapshot), Charsets.UTF_8)
            if (!tmpBackup.renameTo(backupFile)) {
                tmpBackup.copyTo(backupFile, overwrite = true)
                tmpBackup.delete()
            }
            val totalRecords = backupManager.countRecords(snapshot)
            prefs.saveBackupStatus(
                epoch = snapshot.exportedAtEpoch,
                note = "Auto-backup pra-update v${BuildConfig.VERSION_NAME} ($totalRecords item)"
            )
            prefs.setPendingUpdateInstall(info.tagName, finalFile.absolutePath)

            onProgress(100)
            finalFile
        }
    }

    suspend fun cleanupStaleCachedUpdates(currentVersion: String = BuildConfig.VERSION_NAME) = withContext(Dispatchers.IO) {
        val settings = runCatching { prefs.getCurrentSettings() }.getOrNull()
        val pendingTag = settings?.pendingUpdateTag.orEmpty()
        val pendingPath = settings?.pendingUpdateApkPath.orEmpty()
        val pendingStillNewer = pendingTag.isNotBlank() && isNewerVersion(pendingTag, currentVersion)
        if (!pendingStillNewer) {
            if (pendingTag.isNotBlank() || pendingPath.isNotBlank()) {
                runCatching { prefs.setPendingUpdateInstall("", "") }
            }
            val updatesDir = File(context.cacheDir, "updates")
            updatesDir.listFiles()?.forEach { runCatching { it.delete() } }
        }
    }

    fun findVerifiedPendingApk(info: AppUpdateInfo, persistedTag: String, persistedPath: String): File? {
        if (!persistedTag.equals(info.tagName, ignoreCase = true) || persistedPath.isBlank()) return null
        val file = File(persistedPath)
        val safeName = info.apkName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return if (file.exists() && file.name == safeName && file.length() >= 1_000_000L) file else null
    }

    fun canRequestPackageInstalls(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun launchApkInstaller(apkFile: File): Result<Unit> = runCatching {
        require(apkFile.exists() && apkFile.length() > 0L) { "File APK update tidak ditemukan di cache." }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    companion object {
        fun normalizeVersion(raw: String): String =
            raw.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore("-")
                .substringBefore("+")
                .trim()

        fun parseSemVerParts(raw: String): List<Int> {
            val clean = normalizeVersion(raw)
            if (clean.isBlank()) return listOf(0, 0, 0)
            val nums = clean.split(".").map { seg -> seg.filter { it.isDigit() }.toIntOrNull() ?: 0 }
            return List(3) { idx -> nums.getOrElse(idx) { 0 } }
        }

        fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
            val remote = parseSemVerParts(remoteTag)
            val current = parseSemVerParts(currentVersion)
            for (i in 0 until 3) {
                if (remote[i] != current[i]) return remote[i] > current[i]
            }
            val remotePre = remoteTag.trim().removePrefix("v").removePrefix("V").substringBefore("+")
                .substringAfter("-", missingDelimiterValue = "").trim()
            val currentPre = currentVersion.trim().removePrefix("v").removePrefix("V").substringBefore("+")
                .substringAfter("-", missingDelimiterValue = "").trim()
            // Stable release (empty pre-release) is always newer than pre-release of the same X.Y.Z
            if (remotePre.isEmpty() && currentPre.isNotEmpty()) return true
            if (remotePre.isNotEmpty() && currentPre.isEmpty()) return false
            return remotePre > currentPre
        }

        fun parseSha256ForAsset(checksumsText: String, assetName: String): String? {
            val target = assetName.trim()
            if (target.isBlank()) return null
            val shaRegex = Regex("""^([a-fA-F0-9]{64})\s+\*?(.+)$""")
            for (rawLine in checksumsText.lineSequence()) {
                val line = rawLine.trim()
                if (line.isBlank() || line.startsWith("#")) continue
                val match = shaRegex.matchEntire(line) ?: continue
                val hash = match.groupValues[1].lowercase()
                val fileRef = match.groupValues[2].trim().substringAfterLast('/')
                if (fileRef.equals(target, ignoreCase = true)) {
                    return hash
                }
            }
            return null
        }
    }
}
