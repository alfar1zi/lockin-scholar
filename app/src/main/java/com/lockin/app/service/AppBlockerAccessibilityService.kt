package com.lockin.app.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent
import com.lockin.app.data.local.AppDatabase
import com.lockin.app.data.local.BlockedAppRuleEntity
import com.lockin.app.data.local.BlockedAttemptLogEntity
import com.lockin.app.data.local.StudyScheduleBlockEntity
import com.lockin.app.data.preferences.LockInPreferences
import com.lockin.app.data.preferences.LockInSettings
import com.lockin.app.domain.AppBlockerRuleEvaluator
import com.lockin.app.domain.WibTimeConverter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.time.ZonedDateTime
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class AppBlockerAccessibilityService : AccessibilityService(), KoinComponent {

    private val db: AppDatabase by inject()
    private val prefs: LockInPreferences by inject()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var overlayManager: BlockingOverlayManager

    @Volatile private var latestSettings = LockInSettings()
    @Volatile private var rulesMap: Map<String, BlockedAppRuleEntity> = emptyMap()
    @Volatile private var activeSchedules: List<StudyScheduleBlockEntity> = emptyList()
    @Volatile private var cachedUsageMinutes: Map<String, Int> = emptyMap()
    @Volatile private var lastUsageFetchEpoch = 0L

    private val temporaryUnlocks = ConcurrentHashMap<String, Long>()
    private val lastLoggedAttempt = ConcurrentHashMap<String, Long>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        overlayManager = BlockingOverlayManager(this)

        serviceScope.launch {
            prefs.settingsFlow.collectLatest { latestSettings = it }
        }
        serviceScope.launch {
            db.blockerDao().observeRules().collectLatest { list ->
                rulesMap = list.associateBy { it.packageName }
            }
        }
        serviceScope.launch {
            db.scheduleDao().observeAll().collectLatest { list ->
                activeSchedules = list.filter { it.isEnabled }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val type = event?.eventType ?: return
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && type != AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            return
        }
        val pkg = event.packageName?.toString() ?: return
        if (pkg in AppBlockerRuleEvaluator.PERMANENT_WHITELIST) {
            overlayManager.dismiss()
            return
        }

        val nowEpoch = System.currentTimeMillis()
        val tempExpiry = temporaryUnlocks[pkg] ?: 0L
        if (nowEpoch < tempExpiry) {
            overlayManager.dismiss()
            return
        }

        if (nowEpoch - lastUsageFetchEpoch > 35_000L) {
            lastUsageFetchEpoch = nowEpoch
            serviceScope.launch(Dispatchers.IO) {
                cachedUsageMinutes = UsageStatsQuotaTracker.getTodayUsageMinutesByPackage(this@AppBlockerAccessibilityService)
            }
        }

        val decision = AppBlockerRuleEvaluator.evaluate(
            packageName = pkg,
            settings = latestSettings,
            rulesByPackage = rulesMap,
            schedules = activeSchedules,
            now = ZonedDateTime.now(WibTimeConverter.WIB_ZONE),
            todayUsageMinutesByPackage = cachedUsageMinutes
        )

        if (!decision.shouldBlock || decision.reason == null) return

        val appLabel = rulesMap[pkg]?.appLabel ?: pkg
        val activeTitle = latestSettings.activeFocusTitle.ifBlank {
            decision.activeScheduleTitle.orEmpty()
        }

        val lastLog = lastLoggedAttempt[pkg] ?: 0L
        if (nowEpoch - lastLog > 3_500L) {
            lastLoggedAttempt[pkg] = nowEpoch
            serviceScope.launch(Dispatchers.IO) {
                db.blockerDao().logAttempt(
                    BlockedAttemptLogEntity(
                        id = UUID.randomUUID().toString(),
                        packageName = pkg,
                        appLabel = appLabel,
                        timestampEpoch = nowEpoch,
                        reason = decision.reason.name,
                        bypassed = false
                    )
                )
            }
        }

        overlayManager.show(
            blockedPackage = pkg,
            appLabel = appLabel,
            reason = decision.reason,
            activeGoalTitle = activeTitle,
            strictModeEnabled = latestSettings.strictModeEnabled,
            onTemporaryUnlock = { unlockedPkg ->
                temporaryUnlocks[unlockedPkg] = System.currentTimeMillis() + 5 * 60_000L
                serviceScope.launch(Dispatchers.IO) {
                    db.blockerDao().logAttempt(
                        BlockedAttemptLogEntity(
                            id = UUID.randomUUID().toString(),
                            packageName = unlockedPkg,
                            appLabel = appLabel,
                            timestampEpoch = System.currentTimeMillis(),
                            reason = decision.reason.name,
                            bypassed = true
                        )
                    )
                }
            }
        )
    }

    override fun onInterrupt() {
        overlayManager.dismiss()
    }

    override fun onDestroy() {
        overlayManager.dismiss()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        fun isAccessibilityEnabled(context: Context): Boolean {
            val expected = ComponentName(context, AppBlockerAccessibilityService::class.java)
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabledServices)
            while (splitter.hasNext()) {
                val component = ComponentName.unflattenFromString(splitter.next())
                if (component == expected) return true
            }
            return false
        }
    }
}
