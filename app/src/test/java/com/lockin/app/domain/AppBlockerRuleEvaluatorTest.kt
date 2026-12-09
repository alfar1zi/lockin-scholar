package com.lockin.app.domain

import com.lockin.app.data.local.BlockedAppRuleEntity
import com.lockin.app.data.local.StudyScheduleBlockEntity
import com.lockin.app.data.preferences.LockInSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class AppBlockerRuleEvaluatorTest {

    private val igPkg = "com.instagram.android"
    private val ytPkg = "com.google.android.youtube"
    private val chromePkg = "com.android.chrome"

    private val rules = mapOf(
        igPkg to BlockedAppRuleEntity(igPkg, "Instagram", "SOCIAL", isBlocked = true, dailyLimitMinutes = 15, isWhitelistedLocked = false),
        ytPkg to BlockedAppRuleEntity(ytPkg, "YouTube", "VIDEO", isBlocked = true, dailyLimitMinutes = 5, isWhitelistedLocked = true),
        chromePkg to BlockedAppRuleEntity(chromePkg, "Chrome", "OTHER", isBlocked = true, dailyLimitMinutes = 5, isWhitelistedLocked = true)
    )

    private val monday830 = ZonedDateTime.of(2026, 12, 7, 8, 30, 0, 0, ZoneId.of("Asia/Jakarta"))

    @Test
    fun neverBlocksYoutubeOrChromeEvenDuringFocus() {
        val settings = LockInSettings(focusTimerRunning = true, focusShieldManualOn = true)
        assertFalse(AppBlockerRuleEvaluator.evaluate(ytPkg, settings, rules, emptyList(), monday830).shouldBlock)
        assertFalse(AppBlockerRuleEvaluator.evaluate(chromePkg, settings, rules, emptyList(), monday830).shouldBlock)
    }

    @Test
    fun extraFocusOutsideStudyHoursDoesNotBlockUnlessOptedIn() {
        val extraFreeSettings = LockInSettings(
            focusTimerRunning = true,
            activeFocusBlockApps = false,
            focusShieldManualOn = false,
            blockDuringSchedule = true,
            enforceDailyQuota = false
        )
        assertFalse(
            "Voluntary extra focus outside study hours must NOT block social media by default",
            AppBlockerRuleEvaluator.evaluate(igPkg, extraFreeSettings, rules, emptyList(), monday830).shouldBlock
        )

        val extraOptInLock = extraFreeSettings.copy(activeFocusBlockApps = true)
        val res = AppBlockerRuleEvaluator.evaluate(igPkg, extraOptInLock, rules, emptyList(), monday830)
        assertTrue("Extra focus WITH explicit opt-in lock should block social media", res.shouldBlock)
        assertEquals(BlockDecisionReason.FOCUS_ACTIVE, res.reason)
    }

    @Test
    fun defaultSettingsOutsideScheduleNeverBlockSocialApps() {
        val defaultSettings = LockInSettings()
        assertFalse(
            "Default settings outside study schedule must allow social media",
            AppBlockerRuleEvaluator.evaluate(
                igPkg,
                defaultSettings,
                rules,
                emptyList(),
                monday830,
                todayUsageMinutesByPackage = mapOf(igPkg to 45)
            ).shouldBlock
        )
    }

    @Test
    fun blocksSocialDuringScheduledStudyBlock() {
        val settings = LockInSettings(blockDuringSchedule = true, enforceDailyQuota = false)
        val schedules = listOf(
            StudyScheduleBlockEntity(
                id = "s1",
                dayOfWeek = 1, // Monday
                startMinuteOfDay = 480, // 08:00
                durationMinutes = 90,   // until 09:30
                category = "MATH",
                linkedId = "math_b1_algebra",
                title = "Matematika Debrecen",
                autoBlockApps = true,
                isEnabled = true
            )
        )
        val res = AppBlockerRuleEvaluator.evaluate(igPkg, settings, rules, schedules, monday830)
        assertTrue(res.shouldBlock)
        assertEquals(BlockDecisionReason.SCHEDULE_ACTIVE, res.reason)
    }

    @Test
    fun blocksSocialWhenDailyQuotaExceeded() {
        val settings = LockInSettings(blockDuringSchedule = false, enforceDailyQuota = true)
        val res = AppBlockerRuleEvaluator.evaluate(
            igPkg, settings, rules, emptyList(), monday830,
            todayUsageMinutesByPackage = mapOf(igPkg to 16)
        )
        assertTrue(res.shouldBlock)
        assertEquals(BlockDecisionReason.QUOTA_EXCEEDED, res.reason)
    }

    @Test
    fun permanentlyAllowsWhatsappGeminiChatGptChromeYoutubeAndBlocksUnseededSocials() {
        val settings = LockInSettings(focusTimerRunning = true, focusShieldManualOn = true)
        val allowed = listOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
            "com.google.android.apps.bard",
            "com.openai.chatgpt",
            "com.android.chrome",
            "com.google.android.youtube"
        )
        for (pkg in allowed) {
            assertFalse("Whitelisted $pkg must NEVER be blocked", AppBlockerRuleEvaluator.evaluate(pkg, settings, emptyMap(), emptyList(), monday830).shouldBlock)
        }
        val socials = listOf(
            "com.instagram.android",
            "com.instagram.lite",
            "com.zhiliaoapp.musically",
            "com.zhiliaoapp.musically.go",
            "com.twitter.android",
            "com.facebook.katana",
            "com.instagram.barcelona",
            "org.telegram.messenger",
            "com.mobile.legends"
        )
        for (pkg in socials) {
            val res = AppBlockerRuleEvaluator.evaluate(pkg, settings, emptyMap(), emptyList(), monday830)
            assertTrue("Social/game package $pkg must be blocked when Shield is ON even if unseeded", res.shouldBlock)
            assertEquals(BlockDecisionReason.FOCUS_ACTIVE, res.reason)
        }
    }

    @Test
    fun expiredOrphanTimerDoesNotLockAppsAndMidnightSpillScheduleBlocks() {
        val expiredSettings = LockInSettings(
            focusTimerRunning = true,
            activeFocusEndsAtEpoch = monday830.minusMinutes(10).toInstant().toEpochMilli(),
            focusShieldManualOn = false,
            blockDuringSchedule = false,
            enforceDailyQuota = false
        )
        assertFalse(
            "Orphaned focusTimerRunning past activeFocusEndsAtEpoch must NOT lock apps",
            AppBlockerRuleEvaluator.evaluate(igPkg, expiredSettings, rules, emptyList(), monday830).shouldBlock
        )

        // Sunday 23:30 + 60m spills into Monday 00:15
        val monday0015 = ZonedDateTime.of(2026, 12, 7, 0, 15, 0, 0, ZoneId.of("Asia/Jakarta"))
        val midnightSchedule = listOf(
            StudyScheduleBlockEntity(
                id = "s_mid",
                dayOfWeek = 7, // Sunday
                startMinuteOfDay = 23 * 60 + 30,
                durationMinutes = 60,
                category = "MATH",
                linkedId = "math_b1_algebra",
                title = "Late Review",
                autoBlockApps = true,
                isEnabled = true
            )
        )
        val res = AppBlockerRuleEvaluator.evaluate(
            igPkg,
            LockInSettings(blockDuringSchedule = true, enforceDailyQuota = false),
            rules,
            midnightSchedule,
            monday0015
        )
        assertTrue("Midnight-spanning study block must stay active past 00:00", res.shouldBlock)
        assertEquals(BlockDecisionReason.SCHEDULE_ACTIVE, res.reason)
    }
}
