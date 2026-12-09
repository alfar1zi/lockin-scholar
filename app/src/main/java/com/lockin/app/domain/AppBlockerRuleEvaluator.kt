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
    /**
     * Permanently whitelisted study, communication, AI assistant, and Android system apps.
     * These apps are NEVER blocked even when Focus Shield or Strict Mode is active.
     */
    val LAUNCHER_PACKAGES = setOf(
        "com.google.android.apps.nexuslauncher",
        "com.sec.android.app.launcher",
        "com.miui.home",
        "com.mi.android.globallauncher",
        "com.android.launcher3",
        "com.oppo.launcher",
        "com.coloros.launcher",
        "com.bbk.launcher2",
        "com.oneplus.launcher",
        "com.huawei.android.launcher",
        "com.transsion.hilauncher",
        "com.nothing.launcher"
    )

    val PERMANENT_WHITELIST = setOf(
        // Required user-allowed study, messaging & AI apps
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.google.android.apps.bard",
        "com.google.android.googlequicksearchbox",
        "com.openai.chatgpt",
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.google.android.youtube",
        "com.google.android.apps.youtube.music",
        // Lock-In OS & critical OS / keyboard / dialer packages
        "com.lockin.app",
        "com.android.systemui",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.android.phone",
        "com.android.settings",
        "com.google.android.inputmethod.latin",
        "com.samsung.android.honeyboard",
        "com.touchtype.swiftkey"
    ) + LAUNCHER_PACKAGES

    /**
     * Known social media / short-video / mobile game packages blocked by default when Shield is ON,
     * even on upgraded installs where a specific package variant was not seeded yet.
     * Users can still override individual apps via rulesByPackage (isBlocked = false).
     */
    val DEFAULT_BLOCKED_SOCIAL_PACKAGES = mapOf(
        "com.instagram.android" to "Instagram",
        "com.instagram.lite" to "Instagram Lite",
        "com.zhiliaoapp.musically" to "TikTok",
        "com.ss.android.ugc.trill" to "TikTok",
        "com.zhiliaoapp.musically.go" to "TikTok Lite",
        "com.tiktok.lite.go" to "TikTok Lite",
        "com.ss.android.ugc.aweme" to "TikTok",
        "com.twitter.android" to "X / Twitter",
        "com.twitter.android.lite" to "X Lite",
        "com.facebook.katana" to "Facebook",
        "com.facebook.lite" to "Facebook Lite",
        "com.facebook.orca" to "Messenger",
        "com.instagram.barcelona" to "Threads",
        "com.reddit.frontpage" to "Reddit",
        "com.snapchat.android" to "Snapchat",
        "com.pinterest" to "Pinterest",
        "com.discord" to "Discord",
        "com.kwai.video" to "SnackVideo",
        "com.smile.gifmaker" to "Kwai",
        "tv.twitch.android.app" to "Twitch",
        "org.telegram.messenger" to "Telegram",
        "org.thunderdog.challegram" to "Telegram X",
        "org.telegram.plus" to "Telegram Plus",
        "com.mobile.legends" to "Mobile Legends",
        "com.tencent.ig" to "PUBG Mobile",
        "com.dts.freefireth" to "Free Fire",
        "com.roblox.client" to "Roblox",
        "com.miHoYo.GenshinImpact" to "Genshin Impact"
    )

    fun isSystemTransientPackage(packageName: String): Boolean =
        packageName == "com.android.systemui" ||
            packageName.contains("inputmethod", ignoreCase = true) ||
            packageName.contains("honeyboard", ignoreCase = true) ||
            packageName.contains("swiftkey", ignoreCase = true)

    /**
     * Returns the currently active study schedule block (if any), supporting blocks that cross midnight.
     */
    fun findActiveStudyBlock(
        schedules: List<StudyScheduleBlockEntity>,
        now: ZonedDateTime
    ): StudyScheduleBlockEntity? {
        val dayOfWeek = now.dayOfWeek.value // 1=Mon .. 7=Sun
        val prevDayOfWeek = if (dayOfWeek == 1) 7 else dayOfWeek - 1
        val minuteOfDay = now.hour * 60 + now.minute
        return schedules.firstOrNull { block ->
            if (!block.isEnabled || !block.autoBlockApps) return@firstOrNull false
            val endMin = block.startMinuteOfDay + block.durationMinutes
            val matchesToday = block.dayOfWeek == dayOfWeek && minuteOfDay in block.startMinuteOfDay until endMin
            val matchesPrevMidnightSpill = block.dayOfWeek == prevDayOfWeek && endMin > 1440 && minuteOfDay < (endMin - 1440)
            matchesToday || matchesPrevMidnightSpill
        }
    }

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
        val explicitRule = rulesByPackage[packageName]
        val rule = explicitRule ?: DEFAULT_BLOCKED_SOCIAL_PACKAGES[packageName]?.let { label ->
            BlockedAppRuleEntity(
                packageName = packageName,
                appLabel = label,
                category = "SOCIAL",
                isBlocked = true,
                dailyLimitMinutes = 15,
                isWhitelistedLocked = false
            )
        } ?: return BlockEvaluationResult(shouldBlock = false)

        if (rule.isWhitelistedLocked || !rule.isBlocked) {
            return BlockEvaluationResult(shouldBlock = false)
        }

        // 1. Primary rule: block apps during active scheduled study hours
        if (settings.blockDuringSchedule) {
            val activeBlock = findActiveStudyBlock(schedules, now)
            if (activeBlock != null) {
                return BlockEvaluationResult(
                    shouldBlock = true,
                    reason = BlockDecisionReason.SCHEDULE_ACTIVE,
                    activeScheduleTitle = activeBlock.title
                )
            }
        }

        // 2. Outside study hours: do NOT block unless user explicitly opted in (extra focus lock or manual shield)
        val nowEpoch = now.toInstant().toEpochMilli()
        val focusTimerStillActive = settings.focusTimerRunning &&
            (settings.activeFocusEndsAtEpoch <= 0L || nowEpoch < settings.activeFocusEndsAtEpoch)

        if ((focusTimerStillActive && settings.activeFocusBlockApps) || settings.focusShieldManualOn) {
            return BlockEvaluationResult(
                shouldBlock = true,
                reason = BlockDecisionReason.FOCUS_ACTIVE
            )
        }

        // 3. Optional daily quota outside study hours (OFF by default)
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
