package com.lockin.app.service

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.lockin.app.data.local.AchievementEntity
import com.lockin.app.data.local.AppDatabase
import com.lockin.app.data.local.BlockedAppRuleEntity
import com.lockin.app.data.local.FocusSessionEntity
import com.lockin.app.data.local.MasteryNodeEntity
import com.lockin.app.data.local.OralDrillRecordingEntity
import com.lockin.app.data.local.PortfolioProjectEntity
import com.lockin.app.data.local.PracticeAttemptEntity
import com.lockin.app.data.local.ScholarshipDocumentEntity
import com.lockin.app.data.local.ScholarshipEntity
import com.lockin.app.data.local.StudyScheduleBlockEntity
import com.lockin.app.data.preferences.LockInPreferences
import com.lockin.app.data.preferences.LockInSettings
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PortableBackupBundle(
    val schemaVersion: Int = 6,
    val exportedAtEpoch: Long = System.currentTimeMillis(),
    val accountEmail: String = "",
    val settings: LockInSettings = LockInSettings(),
    val scholarships: List<ScholarshipEntity> = emptyList(),
    val documents: List<ScholarshipDocumentEntity> = emptyList(),
    val achievements: List<AchievementEntity> = emptyList(),
    val masteryNodes: List<MasteryNodeEntity> = emptyList(),
    val portfolioProjects: List<PortfolioProjectEntity> = emptyList(),
    val schedules: List<StudyScheduleBlockEntity> = emptyList(),
    val focusSessions: List<FocusSessionEntity> = emptyList(),
    val oralRecordings: List<OralDrillRecordingEntity> = emptyList(),
    val practiceAttempts: List<PracticeAttemptEntity> = emptyList(),
    val blockerRules: List<BlockedAppRuleEntity> = emptyList()
)

data class BackupOperationResult(
    val recordCount: Int,
    val accountEmail: String,
    val summary: String
)

/**
 * Exports and restores complete app state (Room tables + DataStore settings)
 * as a single portable JSON snapshot that users can save to Google Drive
 * via Android's document picker or transfer between devices.
 */
class CloudAccountBackupManager(
    private val context: Context,
    private val db: AppDatabase,
    private val prefs: LockInPreferences,
    private val json: Json
) {
    suspend fun buildSnapshot(): PortableBackupBundle {
        val currentSettings = prefs.getCurrentSettings()
        return PortableBackupBundle(
            schemaVersion = 6,
            exportedAtEpoch = System.currentTimeMillis(),
            accountEmail = currentSettings.googleEmail,
            // Never export private API keys into portable JSON backups
            settings = currentSettings.copy(geminiApiKey = ""),
            scholarships = db.scholarshipDao().getAllOnce(),
            documents = db.documentDao().getAllOnce(),
            achievements = db.achievementDao().getAllOnce(),
            masteryNodes = db.masteryDao().getAllOnce(),
            portfolioProjects = db.portfolioDao().getAllOnce(),
            schedules = db.scheduleDao().getAllOnce(),
            focusSessions = db.focusSessionDao().getSinceOnce(0L),
            oralRecordings = db.oralRecordingDao().getAllOnce(),
            practiceAttempts = db.practiceAttemptDao().getAllOnce(),
            blockerRules = db.blockerDao().getRulesOnce()
        )
    }

    suspend fun exportFullSnapshotToUri(uri: Uri): Result<BackupOperationResult> = runCatching {
        val snapshot = buildSnapshot()
        val encoded = json.encodeToString(snapshot)
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(encoded.toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: error("Gagal membuka tujuan penyimpanan.")

        val totalRecords = countRecords(snapshot)
        val note = "Backup $totalRecords item tersimpan"
        prefs.saveBackupStatus(snapshot.exportedAtEpoch, note)
        BackupOperationResult(
            recordCount = totalRecords,
            accountEmail = snapshot.accountEmail,
            summary = note
        )
    }

    suspend fun restoreFullSnapshotFromUri(uri: Uri): Result<BackupOperationResult> = runCatching {
        val raw = context.contentResolver.openInputStream(uri)?.use { inp ->
            inp.bufferedReader(Charsets.UTF_8).readText()
        } ?: error("File cadangan tidak bisa dibaca.")

        val bundle = decodeBundle(raw)
        db.withTransaction {
            if (bundle.scholarships.isNotEmpty()) db.scholarshipDao().upsertAll(bundle.scholarships)
            if (bundle.documents.isNotEmpty()) db.documentDao().upsertAll(bundle.documents)
            if (bundle.achievements.isNotEmpty()) db.achievementDao().upsertAll(bundle.achievements)
            if (bundle.masteryNodes.isNotEmpty()) db.masteryDao().upsertAll(bundle.masteryNodes)
            if (bundle.portfolioProjects.isNotEmpty()) db.portfolioDao().upsertAll(bundle.portfolioProjects)
            if (bundle.schedules.isNotEmpty()) db.scheduleDao().upsertAll(bundle.schedules)
            if (bundle.focusSessions.isNotEmpty()) db.focusSessionDao().upsertAll(bundle.focusSessions)
            if (bundle.oralRecordings.isNotEmpty()) db.oralRecordingDao().upsertAll(bundle.oralRecordings)
            if (bundle.practiceAttempts.isNotEmpty()) db.practiceAttemptDao().upsertAll(bundle.practiceAttempts)
            if (bundle.blockerRules.isNotEmpty()) db.blockerDao().upsertAllRules(bundle.blockerRules)
        }

        val totalRecords = countRecords(bundle)
        val now = System.currentTimeMillis()
        val note = "Dipulihkan $totalRecords item"
        val existingGeminiKey = runCatching { prefs.getCurrentSettings().geminiApiKey }.getOrDefault("")
        prefs.restoreSettings(
            bundle.settings.copy(
                geminiApiKey = bundle.settings.geminiApiKey.ifBlank { existingGeminiKey },
                lastBackupEpoch = now,
                lastBackupNote = note
            )
        )
        BackupOperationResult(
            recordCount = totalRecords,
            accountEmail = bundle.accountEmail.ifBlank { bundle.settings.googleEmail },
            summary = note
        )
    }

    fun decodeBundle(rawJson: String): PortableBackupBundle =
        json.decodeFromString<PortableBackupBundle>(rawJson)

    fun countRecords(bundle: PortableBackupBundle): Int =
        bundle.scholarships.size +
            bundle.documents.size +
            bundle.achievements.size +
            bundle.masteryNodes.size +
            bundle.portfolioProjects.size +
            bundle.schedules.size +
            bundle.focusSessions.size +
            bundle.oralRecordings.size +
            bundle.practiceAttempts.size +
            bundle.blockerRules.size
}
