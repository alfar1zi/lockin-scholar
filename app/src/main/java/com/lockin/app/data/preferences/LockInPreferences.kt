package com.lockin.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

val Context.lockInDataStore: DataStore<Preferences> by preferencesDataStore(name = "lockin_prefs")

@Serializable
data class LockInSettings(
    val focusShieldManualOn: Boolean = false,
    val focusTimerRunning: Boolean = false,
    val activeFocusTitle: String = "",
    val activeFocusCategory: String = "MATH",
    val activeFocusLinkedId: String = "",
    val activeFocusMode: String = "DEEP_WORK",
    val activeFocusEndsAtEpoch: Long = 0L,
    val activeFocusBlockApps: Boolean = false,
    val strictModeEnabled: Boolean = true,
    val blockDuringSchedule: Boolean = true,
    val enforceDailyQuota: Boolean = false,
    val mextTrackEnabled: Boolean = false,
    val weeklyGoalHours: Int = 20,
    val githubUsername: String = "",
    val githubToken: String = "",
    val githubTechRepoCount: Int = 0,
    val githubTotalStars: Int = 0,
    val githubSummary: String = "",
    val githubLastSyncEpoch: Long = 0L,
    val scholarshipFeedUrl: String = "",
    val lastFeedSyncEpoch: Long = 0L,
    val lastFeedStatus: String = "",
    val googleEmail: String = "",
    val googleDisplayName: String = "",
    val googleAuthProvider: String = "",
    val lastBackupEpoch: Long = 0L,
    val lastBackupNote: String = "",
    val darkModeEnabled: Boolean = false,
    val diagnosticCompleted: Boolean = false,
    val lastPlannedDateWib: String = "",
    val initialSeedDone: Boolean = false,
    val lastNotifiedUpdateTag: String = "",
    val lastUpdateEtag: String = "",
    val pendingUpdateTag: String = "",
    val pendingUpdateApkPath: String = "",
    val geminiApiKey: String = ""
)

class LockInPreferences(private val context: Context) {
    private object Keys {
        val FOCUS_SHIELD_MANUAL = booleanPreferencesKey("focus_shield_manual")
        val FOCUS_TIMER_RUNNING = booleanPreferencesKey("focus_timer_running")
        val ACTIVE_TITLE = stringPreferencesKey("active_title")
        val ACTIVE_CATEGORY = stringPreferencesKey("active_category")
        val ACTIVE_LINKED_ID = stringPreferencesKey("active_linked_id")
        val ACTIVE_MODE = stringPreferencesKey("active_mode")
        val ACTIVE_ENDS_AT = longPreferencesKey("active_ends_at")
        val ACTIVE_BLOCK_APPS = booleanPreferencesKey("active_block_apps")
        val STRICT_MODE = booleanPreferencesKey("strict_mode")
        val BLOCK_SCHEDULE = booleanPreferencesKey("block_schedule")
        val ENFORCE_QUOTA = booleanPreferencesKey("enforce_quota")
        val MEXT_ENABLED = booleanPreferencesKey("mext_enabled")
        val WEEKLY_GOAL_HOURS = intPreferencesKey("weekly_goal_hours")
        val GH_USER = stringPreferencesKey("gh_username")
        val GH_TOKEN = stringPreferencesKey("gh_token")
        val GH_TECH_REPOS = intPreferencesKey("gh_tech_repos")
        val GH_STARS = intPreferencesKey("gh_stars")
        val GH_SUMMARY = stringPreferencesKey("gh_summary")
        val GH_LAST_SYNC = longPreferencesKey("gh_last_sync")
        val FEED_URL = stringPreferencesKey("feed_url")
        val FEED_LAST_SYNC = longPreferencesKey("feed_last_sync")
        val FEED_STATUS = stringPreferencesKey("feed_status")
        val GOOGLE_EMAIL = stringPreferencesKey("google_email")
        val GOOGLE_DISPLAY_NAME = stringPreferencesKey("google_display_name")
        val GOOGLE_AUTH_PROVIDER = stringPreferencesKey("google_auth_provider")
        val LAST_BACKUP_EPOCH = longPreferencesKey("last_backup_epoch")
        val LAST_BACKUP_NOTE = stringPreferencesKey("last_backup_note")
        val DARK_MODE = booleanPreferencesKey("dark_mode_enabled")
        val DIAGNOSTIC_COMPLETED = booleanPreferencesKey("diagnostic_completed")
        val LAST_PLANNED_DATE_WIB = stringPreferencesKey("last_planned_date_wib")
        val INITIAL_SEED_DONE = booleanPreferencesKey("initial_seed_done")
        val LAST_NOTIFIED_UPDATE_TAG = stringPreferencesKey("last_notified_update_tag")
        val LAST_UPDATE_ETAG = stringPreferencesKey("last_update_etag")
        val PENDING_UPDATE_TAG = stringPreferencesKey("pending_update_tag")
        val PENDING_UPDATE_APK_PATH = stringPreferencesKey("pending_update_apk_path")
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
    }

    val settingsFlow: Flow<LockInSettings> = context.lockInDataStore.data.map { prefs ->
        LockInSettings(
            focusShieldManualOn = prefs[Keys.FOCUS_SHIELD_MANUAL] ?: false,
            focusTimerRunning = prefs[Keys.FOCUS_TIMER_RUNNING] ?: false,
            activeFocusTitle = prefs[Keys.ACTIVE_TITLE] ?: "",
            activeFocusCategory = prefs[Keys.ACTIVE_CATEGORY] ?: "MATH",
            activeFocusLinkedId = prefs[Keys.ACTIVE_LINKED_ID] ?: "",
            activeFocusMode = prefs[Keys.ACTIVE_MODE] ?: "DEEP_WORK",
            activeFocusEndsAtEpoch = prefs[Keys.ACTIVE_ENDS_AT] ?: 0L,
            activeFocusBlockApps = prefs[Keys.ACTIVE_BLOCK_APPS] ?: false,
            strictModeEnabled = prefs[Keys.STRICT_MODE] ?: true,
            blockDuringSchedule = prefs[Keys.BLOCK_SCHEDULE] ?: true,
            enforceDailyQuota = prefs[Keys.ENFORCE_QUOTA] ?: false,
            mextTrackEnabled = prefs[Keys.MEXT_ENABLED] ?: false,
            weeklyGoalHours = prefs[Keys.WEEKLY_GOAL_HOURS] ?: 20,
            githubUsername = prefs[Keys.GH_USER] ?: "",
            githubToken = prefs[Keys.GH_TOKEN] ?: "",
            githubTechRepoCount = prefs[Keys.GH_TECH_REPOS] ?: 0,
            githubTotalStars = prefs[Keys.GH_STARS] ?: 0,
            githubSummary = prefs[Keys.GH_SUMMARY] ?: "",
            githubLastSyncEpoch = prefs[Keys.GH_LAST_SYNC] ?: 0L,
            scholarshipFeedUrl = prefs[Keys.FEED_URL] ?: "",
            lastFeedSyncEpoch = prefs[Keys.FEED_LAST_SYNC] ?: 0L,
            lastFeedStatus = prefs[Keys.FEED_STATUS] ?: "",
            googleEmail = prefs[Keys.GOOGLE_EMAIL] ?: "",
            googleDisplayName = prefs[Keys.GOOGLE_DISPLAY_NAME] ?: "",
            googleAuthProvider = prefs[Keys.GOOGLE_AUTH_PROVIDER] ?: "",
            lastBackupEpoch = prefs[Keys.LAST_BACKUP_EPOCH] ?: 0L,
            lastBackupNote = prefs[Keys.LAST_BACKUP_NOTE] ?: "",
            darkModeEnabled = prefs[Keys.DARK_MODE] ?: false,
            diagnosticCompleted = prefs[Keys.DIAGNOSTIC_COMPLETED] ?: false,
            lastPlannedDateWib = prefs[Keys.LAST_PLANNED_DATE_WIB] ?: "",
            initialSeedDone = prefs[Keys.INITIAL_SEED_DONE] ?: false,
            lastNotifiedUpdateTag = prefs[Keys.LAST_NOTIFIED_UPDATE_TAG] ?: "",
            lastUpdateEtag = prefs[Keys.LAST_UPDATE_ETAG] ?: "",
            pendingUpdateTag = prefs[Keys.PENDING_UPDATE_TAG] ?: "",
            pendingUpdateApkPath = prefs[Keys.PENDING_UPDATE_APK_PATH] ?: "",
            geminiApiKey = prefs[Keys.GEMINI_API_KEY] ?: ""
        )
    }

    suspend fun getCurrentSettings(): LockInSettings = settingsFlow.first()

    suspend fun setManualShield(enabled: Boolean) {
        context.lockInDataStore.edit { it[Keys.FOCUS_SHIELD_MANUAL] = enabled }
    }

    suspend fun setActiveTimerState(
        running: Boolean,
        title: String = "",
        category: String = "MATH",
        linkedId: String = "",
        mode: String = "DEEP_WORK",
        endsAtEpoch: Long = 0L,
        blockApps: Boolean = false
    ) {
        context.lockInDataStore.edit {
            it[Keys.FOCUS_TIMER_RUNNING] = running
            it[Keys.ACTIVE_TITLE] = title
            it[Keys.ACTIVE_CATEGORY] = category
            it[Keys.ACTIVE_LINKED_ID] = linkedId
            it[Keys.ACTIVE_MODE] = mode
            it[Keys.ACTIVE_ENDS_AT] = endsAtEpoch
            it[Keys.ACTIVE_BLOCK_APPS] = running && blockApps
        }
    }

    suspend fun setStrictMode(enabled: Boolean) {
        context.lockInDataStore.edit { it[Keys.STRICT_MODE] = enabled }
    }

    suspend fun setBlockDuringSchedule(enabled: Boolean) {
        context.lockInDataStore.edit { it[Keys.BLOCK_SCHEDULE] = enabled }
    }

    suspend fun setEnforceDailyQuota(enabled: Boolean) {
        context.lockInDataStore.edit { it[Keys.ENFORCE_QUOTA] = enabled }
    }

    suspend fun setMextEnabled(enabled: Boolean) {
        context.lockInDataStore.edit { it[Keys.MEXT_ENABLED] = enabled }
    }

    suspend fun setDarkModeEnabled(enabled: Boolean) {
        context.lockInDataStore.edit { it[Keys.DARK_MODE] = enabled }
    }

    suspend fun setDiagnosticCompleted(done: Boolean) {
        context.lockInDataStore.edit { it[Keys.DIAGNOSTIC_COMPLETED] = done }
    }

    suspend fun setLastPlannedDateWib(dateIso: String) {
        context.lockInDataStore.edit { it[Keys.LAST_PLANNED_DATE_WIB] = dateIso.trim() }
    }

    suspend fun setInitialSeedDone(done: Boolean) {
        context.lockInDataStore.edit { it[Keys.INITIAL_SEED_DONE] = done }
    }

    suspend fun setLastNotifiedUpdateTag(tag: String) {
        context.lockInDataStore.edit { it[Keys.LAST_NOTIFIED_UPDATE_TAG] = tag.trim() }
    }

    suspend fun setLastUpdateEtag(etag: String) {
        context.lockInDataStore.edit { it[Keys.LAST_UPDATE_ETAG] = etag.trim() }
    }

    suspend fun setPendingUpdateInstall(tag: String, apkPath: String) {
        context.lockInDataStore.edit {
            it[Keys.PENDING_UPDATE_TAG] = tag.trim()
            it[Keys.PENDING_UPDATE_APK_PATH] = apkPath.trim()
        }
    }

    suspend fun setGeminiApiKey(apiKey: String) {
        context.lockInDataStore.edit {
            it[Keys.GEMINI_API_KEY] = apiKey.trim()
        }
    }

    suspend fun saveGitHubSync(
        username: String,
        token: String,
        techRepoCount: Int,
        totalStars: Int,
        summary: String,
        syncEpoch: Long
    ) {
        context.lockInDataStore.edit {
            it[Keys.GH_USER] = username
            it[Keys.GH_TOKEN] = token
            it[Keys.GH_TECH_REPOS] = techRepoCount
            it[Keys.GH_STARS] = totalStars
            it[Keys.GH_SUMMARY] = summary
            it[Keys.GH_LAST_SYNC] = syncEpoch
        }
    }

    suspend fun saveFeedSync(feedUrl: String, status: String, syncEpoch: Long) {
        context.lockInDataStore.edit {
            it[Keys.FEED_URL] = feedUrl
            it[Keys.FEED_STATUS] = status
            it[Keys.FEED_LAST_SYNC] = syncEpoch
        }
    }

    suspend fun saveGoogleAccount(email: String, displayName: String, provider: String) {
        context.lockInDataStore.edit {
            it[Keys.GOOGLE_EMAIL] = email.trim()
            it[Keys.GOOGLE_DISPLAY_NAME] = displayName.trim()
            it[Keys.GOOGLE_AUTH_PROVIDER] = provider
        }
    }

    suspend fun clearGoogleAccount() {
        context.lockInDataStore.edit {
            it[Keys.GOOGLE_EMAIL] = ""
            it[Keys.GOOGLE_DISPLAY_NAME] = ""
            it[Keys.GOOGLE_AUTH_PROVIDER] = ""
        }
    }

    suspend fun saveBackupStatus(epoch: Long, note: String) {
        context.lockInDataStore.edit {
            it[Keys.LAST_BACKUP_EPOCH] = epoch
            it[Keys.LAST_BACKUP_NOTE] = note
        }
    }

    suspend fun restoreSettings(snapshot: LockInSettings) {
        context.lockInDataStore.edit {
            it[Keys.STRICT_MODE] = snapshot.strictModeEnabled
            it[Keys.BLOCK_SCHEDULE] = snapshot.blockDuringSchedule
            it[Keys.ENFORCE_QUOTA] = snapshot.enforceDailyQuota
            it[Keys.MEXT_ENABLED] = snapshot.mextTrackEnabled
            it[Keys.WEEKLY_GOAL_HOURS] = snapshot.weeklyGoalHours
            if (snapshot.githubUsername.isNotBlank()) it[Keys.GH_USER] = snapshot.githubUsername
            if (snapshot.githubToken.isNotBlank()) it[Keys.GH_TOKEN] = snapshot.githubToken
            it[Keys.GH_TECH_REPOS] = snapshot.githubTechRepoCount
            it[Keys.GH_STARS] = snapshot.githubTotalStars
            it[Keys.GH_SUMMARY] = snapshot.githubSummary
            it[Keys.GH_LAST_SYNC] = snapshot.githubLastSyncEpoch
            if (snapshot.scholarshipFeedUrl.isNotBlank()) it[Keys.FEED_URL] = snapshot.scholarshipFeedUrl
            if (snapshot.googleEmail.isNotBlank()) {
                it[Keys.GOOGLE_EMAIL] = snapshot.googleEmail
                it[Keys.GOOGLE_DISPLAY_NAME] = snapshot.googleDisplayName
                it[Keys.GOOGLE_AUTH_PROVIDER] = snapshot.googleAuthProvider
            }
            it[Keys.LAST_BACKUP_EPOCH] = snapshot.lastBackupEpoch
            it[Keys.LAST_BACKUP_NOTE] = snapshot.lastBackupNote
            it[Keys.DARK_MODE] = snapshot.darkModeEnabled
            it[Keys.DIAGNOSTIC_COMPLETED] = snapshot.diagnosticCompleted
            it[Keys.LAST_PLANNED_DATE_WIB] = snapshot.lastPlannedDateWib
        }
    }
}
