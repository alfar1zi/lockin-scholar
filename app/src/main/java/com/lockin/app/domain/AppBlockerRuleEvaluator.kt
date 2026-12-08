package com.lockin.app.domain

import com.lockin.app.data.local.BlockedAppRuleEntity
import com.lockin.app.data.local.StudyScheduleBlockEntity
import com.lockin.app.data.preferences.LockInSettings
import java.time.ZonedDateTime

enum class BlockDecisionReason {
    FOCUS_ACTIVE,
    SCHEDULE_ACTIVE,
    QUOTA_EXCEEDED
}

data class BlockEvaluationResult(
    val shouldBlock: Boolean,
    val reason: BlockDecisionReason? = null,
    val activeScheduleTitle: String? = null
)

object AppBlockerRuleEvaluator {
    val PERMANENT_WHITELIST = setOf(
        "com.google.android.youtube",
        "com.android.chrome",
        "com.lockin.app",
        "com.android.systemui",
        "com.google.android.apps.nexuslauncher",
        "com.sec.android.app.launcher",
        "com.miui.home",
        "com.android.launcher3",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.android.phone",
        "com.android.settings"
    )

    fun evaluate(
        packageName: String,
        settings: LockInSettings,
        rulesByPackage: Map<String, BlockedAppRuleEntity>,
        schedules: List<StudyScheduleBlockEntity>,
        now: ZonedDateTime,
        todayUsageMinutesByPackage: Map<String, Int> = emptyMap()
    ): BlockEvaluationResult {
        if (packageName.isBlank() || packageName in PERMANENT_WHITELIST) {
            return BlockEvaluationResult(shouldBlock = false)
        }
        val rule = rulesByPackage[packageName] ?: return BlockEvaluationResult(shouldBlock = false)
        if (rule.isWhitelistedLocked || !rule.isBlocked) {
            return BlockEvaluationResult(shouldBlock = false)
        }

        if (settings.focusTimerRunning || settings.focusShieldManualOn) {
            return BlockEvaluationResult(
                shouldBlock = true,
                reason = BlockDecisionReason.FOCUS_ACTIVE
            )
        }

        if (settings.blockDuringSchedule) {
            val dayOfWeek = now.dayOfWeek.value // 1=Mon .. 7=Sun
            val minuteOfDay = now.hour * 60 + now.minute
            val activeBlock = schedules.firstOrNull { block ->
                block.isEnabled &&
                    block.autoBlockApps &&
                    block.dayOfWeek == dayOfWeek &&
                    minuteOfDay in block.startMinuteOfDay until (block.startMinuteOfDay + block.durationMinutes)
            }
            if (activeBlock != null) {
                return BlockEvaluationResult(
                    shouldBlock = true,
                    reason = BlockDecisionReason.SCHEDULE_ACTIVE,
                    activeScheduleTitle = activeBlock.title
                )
            }
        }

        if (settings.enforceDailyQuota) {
            val usedMinutes = todayUsageMinutesByPackage[packageName] ?: 0
            if (usedMinutes >= rule.dailyLimitMinutes) {
                return BlockEvaluationResult(
                    shouldBlock = true,
                    reason = BlockDecisionReason.QUOTA_EXCEEDED
                )
            }
        }

        return BlockEvaluationResult(shouldBlock = false)
    }
}
