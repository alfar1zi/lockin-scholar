package com.lockin.app.service

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Process
import com.lockin.app.domain.WibTimeConverter
import java.time.LocalDate
import java.time.ZonedDateTime

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val isLikelySocialOrGame: Boolean
)

object UsageStatsQuotaTracker {

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun getTodayUsageMinutesByPackage(context: Context): Map<String, Int> {
        if (!hasUsageStatsPermission(context)) return emptyMap()
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return emptyMap()
        val start = LocalDate.now(WibTimeConverter.WIB_ZONE)
            .atStartOfDay(WibTimeConverter.WIB_ZONE)
            .toInstant()
            .toEpochMilli()
        val end = System.currentTimeMillis().coerceAtLeast(start + 1L)

        // Exact multi-activity foreground aggregation (prevents ActivityA.STOPPED from erasing ActivityB.RESUMED)
        // and recovers sessions spanning across 00:00 WIB midnight
        val events = runCatching { usm.queryEvents(start, end) }.getOrNull() ?: return emptyMap()
        val activeActivities = mutableMapOf<String, MutableSet<String>>()
        val pkgSessionStart = mutableMapOf<String, Long>()
        val seenPkg = mutableSetOf<String>()
        val totalMs = mutableMapOf<String, Long>()
        val ev = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            val pkg = ev.packageName ?: continue
            val cls = ev.className ?: "_default"
            when (ev.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    seenPkg.add(pkg)
                    val set = activeActivities.getOrPut(pkg) { mutableSetOf() }
                    if (set.isEmpty()) {
                        pkgSessionStart[pkg] = ev.timeStamp
                    }
                    set.add(cls)
                }
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> {
                    val set = activeActivities[pkg]
                    if (set != null && set.remove(cls)) {
                        if (set.isEmpty()) {
                            val s = pkgSessionStart.remove(pkg)
                            if (s != null && ev.timeStamp > s) {
                                totalMs[pkg] = (totalMs[pkg] ?: 0L) + (ev.timeStamp - s)
                            }
                        }
                    } else if (pkg !in seenPkg && ev.timeStamp > start) {
                        // Session was already open before midnight 00:00 WIB
                        seenPkg.add(pkg)
                        totalMs[pkg] = (totalMs[pkg] ?: 0L) + (ev.timeStamp - start)
                    }
                }
            }
        }
        pkgSessionStart.forEach { (pkg, s) ->
            if (end > s) {
                totalMs[pkg] = (totalMs[pkg] ?: 0L) + (end - s)
            }
        }

        val result = mutableMapOf<String, Int>()
        totalMs.forEach { (pkg, ms) ->
            val mins = (ms / 60_000L).toInt()
            if (mins > 0) result[pkg] = mins
        }
        return result
    }

    fun getLaunchableInstalledApps(context: Context): List<InstalledAppInfo> {
        val pm = context.packageManager
        val launchIntent = android.content.Intent(android.content.Intent.ACTION_MAIN, null).apply {
            addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = pm.queryIntentActivities(launchIntent, PackageManager.MATCH_ALL)
        val socialHints = setOf(
            "instagram", "tiktok", "musically", "twitter", "facebook", "reddit",
            "threads", "barcelona", "snapchat", "discord", "telegram", "twitch",
            "game", "mobilelegends", "pubg", "freefire", "roblox", "genshin"
        )
        return resolveInfos
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != context.packageName }
            .map { appInfo ->
                val label = pm.getApplicationLabel(appInfo).toString()
                val pkgLower = appInfo.packageName.lowercase()
                val isGame = (appInfo.category == ApplicationInfo.CATEGORY_GAME) ||
                    (appInfo.category == ApplicationInfo.CATEGORY_SOCIAL)
                val isHint = socialHints.any { pkgLower.contains(it) || label.lowercase().contains(it) }
                InstalledAppInfo(
                    packageName = appInfo.packageName,
                    label = label,
                    isLikelySocialOrGame = isGame || isHint
                )
            }
            .sortedBy { it.label.lowercase() }
    }
}
