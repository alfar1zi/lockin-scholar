package com.lockin.app.service

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lockin.app.LockInApp
import com.lockin.app.MainActivity
import com.lockin.app.R
import com.lockin.app.data.local.AppDatabase
import com.lockin.app.data.local.StudyScheduleBlockEntity
import com.lockin.app.domain.WibTimeConverter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.time.DayOfWeek
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object ScheduleAlarmScheduler {

    fun scheduleAll(context: Context, blocks: List<StudyScheduleBlockEntity>) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        // First cancel disabled blocks' pending alarms so deleted/toggled-off blocks don't keep ringing
        for (block in blocks.filter { !it.isEnabled }) {
            val pi = PendingIntent.getBroadcast(
                context,
                block.id.hashCode(),
                Intent(context, ScheduleReminderReceiver::class.java),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) am.cancel(pi)
        }
        for (block in blocks.filter { it.isEnabled }) {
            val remMinute = (block.startMinuteOfDay - block.reminderMinutesBefore).coerceAtLeast(0)
            val triggerMillis = nextWeeklyTriggerMillisWib(block.dayOfWeek, remMinute)
            scheduleSingleTrigger(
                context = context,
                am = am,
                reqCode = block.id.hashCode(),
                title = block.title,
                category = block.category,
                duration = block.durationMinutes,
                dayOfWeek = block.dayOfWeek,
                minuteOfDay = remMinute,
                triggerMillis = triggerMillis
            )
        }
    }

    fun scheduleSingleTrigger(
        context: Context,
        am: AlarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager,
        reqCode: Int,
        title: String,
        category: String,
        duration: Int,
        dayOfWeek: Int,
        minuteOfDay: Int,
        triggerMillis: Long
    ) {
        val intent = Intent(context, ScheduleReminderReceiver::class.java).apply {
            putExtra("title", title)
            putExtra("category", category)
            putExtra("duration", duration)
            putExtra("reqCode", reqCode)
            putExtra("dayOfWeek", dayOfWeek)
            putExtra("minuteOfDay", minuteOfDay)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else true
        if (canExact) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
        }
    }

    fun cancelAlarmForBlock(context: Context, blockId: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            context,
            blockId.hashCode(),
            Intent(context, ScheduleReminderReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            am.cancel(pi)
            pi.cancel()
        }
    }

    internal fun nextWeeklyTriggerMillisWib(dayOfWeek: Int, minuteOfDay: Int): Long {
        val nowWib = ZonedDateTime.now(WibTimeConverter.WIB_ZONE)
        val targetDow = DayOfWeek.of(dayOfWeek.coerceIn(1, 7))
        var candidate = nowWib
            .withHour((minuteOfDay / 60).coerceIn(0, 23))
            .withMinute((minuteOfDay % 60).coerceIn(0, 59))
            .withSecond(0)
            .withNano(0)
        val deltaDays = (targetDow.value - candidate.dayOfWeek.value + 7) % 7
        candidate = candidate.plusDays(deltaDays.toLong())
        if (!candidate.isAfter(nowWib)) {
            candidate = candidate.plusWeeks(1)
        }
        return candidate.toInstant().toEpochMilli()
    }

    fun registerPeriodicWorkers(context: Context) {
        val wm = WorkManager.getInstance(context)
        val daily = PeriodicWorkRequestBuilder<DailyBriefingWorker>(24, TimeUnit.HOURS).build()
        wm.enqueueUniquePeriodicWork("daily_lockin_briefing", ExistingPeriodicWorkPolicy.KEEP, daily)

        val weekly = PeriodicWorkRequestBuilder<WeeklyRecapWorker>(7, TimeUnit.DAYS).build()
        wm.enqueueUniquePeriodicWork("weekly_lockin_recap", ExistingPeriodicWorkPolicy.KEEP, weekly)

        val connectedConstraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val feedCheck = PeriodicWorkRequestBuilder<ScholarshipAutoDiscoveryWorker>(24, TimeUnit.HOURS)
            .setConstraints(connectedConstraints)
            .build()
        wm.enqueueUniquePeriodicWork("auto_scholarship_discovery", ExistingPeriodicWorkPolicy.UPDATE, feedCheck)

        val nightlyPlan = PeriodicWorkRequestBuilder<NightlySchedulePlannerWorker>(4, TimeUnit.HOURS).build()
        wm.enqueueUniquePeriodicWork("nightly_schedule_planner", ExistingPeriodicWorkPolicy.KEEP, nightlyPlan)

        val updateCheck = PeriodicWorkRequestBuilder<AppUpdateCheckWorker>(12, TimeUnit.HOURS)
            .setConstraints(connectedConstraints)
            .build()
        wm.enqueueUniquePeriodicWork("github_tag_auto_update_check", ExistingPeriodicWorkPolicy.UPDATE, updateCheck)
    }
}

class ScholarshipAutoDiscoveryWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params), KoinComponent {
    private val db: AppDatabase by inject()
    private val prefs: com.lockin.app.data.preferences.LockInPreferences by inject()
    private val feedUpdater: ScholarshipFeedUpdater by inject()

    override suspend fun doWork(): Result {
        val current = db.scholarshipDao().getAllOnce()
        val savedFeedUrl = runCatching { prefs.getCurrentSettings().scholarshipFeedUrl }.getOrDefault("")
        val (res, upserts) = feedUpdater.syncFeedAndPortals(current, savedFeedUrl)
        if (upserts.isNotEmpty()) {
            db.scholarshipDao().upsertAll(upserts)
        }
        val upcoming = current.filter {
            it.status == "OPEN" && it.deadlineEpoch > System.currentTimeMillis() &&
                ((it.deadlineEpoch - System.currentTimeMillis()) / 86_400_000L) <= 45
        }.minByOrNull { it.deadlineEpoch }
        if (upcoming != null || res.addedOrUpdatedCount > 0) {
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val openIntent = PendingIntent.getActivity(
                applicationContext, 3005,
                Intent(applicationContext, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val title = if (res.addedOrUpdatedCount > 0) {
                "Beasiswa S1 Perception Cocok Baru (+${res.addedOrUpdatedCount})"
            } else {
                "Pengingat Tenggat Beasiswa (WIB)"
            }
            val text = if (upcoming != null) {
                "${upcoming.name}: batas ${WibTimeConverter.convertWindowToWib(upcoming.deadlineApprox)}"
            } else res.statusText
            val n = NotificationCompat.Builder(applicationContext, LockInApp.CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_stat_lockin)
                .setLargeIcon(BitmapFactory.decodeResource(applicationContext.resources, R.drawable.logo_lockin))
                .setColor(0xFF3E523A.toInt())
                .setContentTitle(title)
                .setContentText(text)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(openIntent)
                .setAutoCancel(true)
                .build()
            nm.notify(3005, n)
        }
        return Result.success()
    }
}

class ScheduleReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title") ?: "Jadwal Belajar"
        val category = intent.getStringExtra("category") ?: "SCHOLARIN"
        val duration = intent.getIntExtra("duration", 60)
        val reqCode = intent.getIntExtra("reqCode", 2001)

        val openIntent = PendingIntent.getActivity(
            context, reqCode,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(context, LockInApp.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_lockin)
            .setLargeIcon(BitmapFactory.decodeResource(context.resources, R.drawable.logo_lockin))
            .setColor(0xFF3E523A.toInt())
            .setContentTitle("[$category] $title (${duration}m)")
            .setContentText("Sebentar lagi mulai. Tutup sosmed & klik untuk Start Focus.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .build()
        nm.notify(reqCode, notification)

        // Automatically re-arm next week's recurring WIB alarm without accumulating Doze drift
        val dow = intent.getIntExtra("dayOfWeek", 0)
        val mod = intent.getIntExtra("minuteOfDay", -1)
        if (dow in 1..7 && mod in 0..1439) {
            val nextWeekMs = ScheduleAlarmScheduler.nextWeeklyTriggerMillisWib(dow, mod)
            ScheduleAlarmScheduler.scheduleSingleTrigger(
                context = context,
                reqCode = reqCode,
                title = title,
                category = category,
                duration = duration,
                dayOfWeek = dow,
                minuteOfDay = mod,
                triggerMillis = nextWeekMs
            )
        }
    }
}

class BootRescheduleReceiver : BroadcastReceiver(), KoinComponent {
    private val db: AppDatabase by inject()
    private val prefs: com.lockin.app.data.preferences.LockInPreferences by inject()

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val supported = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON"
        )
        if (action !in supported) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Reconcile orphaned focusTimerRunning after reboot or in-place APK auto-update
                val settings = runCatching { prefs.getCurrentSettings() }.getOrNull()
                if (settings?.focusTimerRunning == true && !FocusTimerStateHolder.state.value.isRunning) {
                    prefs.setActiveTimerState(running = false)
                }
                val blocks = db.scheduleDao().getAllOnce()
                ScheduleAlarmScheduler.scheduleAll(context, blocks)
                ScheduleAlarmScheduler.registerPeriodicWorkers(context)
            } finally {
                pending.finish()
            }
        }
    }
}

class DailyBriefingWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params), KoinComponent {
    private val db: AppDatabase by inject()

    override suspend fun doWork(): Result {
        val docs = db.documentDao().getAllOnce()
        val pendingDocs = docs.count { it.localFileUri.isNullOrBlank() || (it.status != "READY" && it.status != "SUBMITTED") }

        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val openIntent = PendingIntent.getActivity(
            applicationContext, 3001,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(applicationContext, LockInApp.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_lockin)
            .setLargeIcon(BitmapFactory.decodeResource(applicationContext.resources, R.drawable.logo_lockin))
            .setColor(0xFF3E523A.toInt())
            .setContentTitle("Target Belajar Scholarin Hari Ini")
            .setContentText("$pendingDocs dokumen beasiswa masih perlu disiapkan. Jangan lupa slot Portofolio & Math.")
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .build()
        nm.notify(3001, n)
        return Result.success()
    }
}

class WeeklyRecapWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params), KoinComponent {
    private val db: AppDatabase by inject()

    override suspend fun doWork(): Result {
        val weekAgo = System.currentTimeMillis() - 7L * 86_400_000L
        val sessions = db.focusSessionDao().getSinceOnce(weekAgo)
        val totalMins = sessions.sumOf { it.durationSeconds } / 60
        val blockedCount = db.blockerDao().countAttemptsSince(weekAgo)

        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val openIntent = PendingIntent.getActivity(
            applicationContext, 3002,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(applicationContext, LockInApp.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_lockin)
            .setLargeIcon(BitmapFactory.decodeResource(applicationContext.resources, R.drawable.logo_lockin))
            .setColor(0xFF3E523A.toInt())
            .setContentTitle("Weekly Recap Scholarin Siap")
            .setContentText("${totalMins / 60}j ${totalMins % 60}m fokus · $blockedCount distraksi sosmed ditahan minggu ini.")
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .build()
        nm.notify(3002, n)
        return Result.success()
    }
}

/**
 * Reminds the user in the evening (19:00-23:00 WIB) to assign clock times for tomorrow's
 * system-recommended study durations around classes or daily activities.
 */
class NightlySchedulePlannerWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params), KoinComponent {
    private val prefs: com.lockin.app.data.preferences.LockInPreferences by inject()

    override suspend fun doWork(): Result {
        val nowWib = ZonedDateTime.now(WibTimeConverter.WIB_ZONE)
        if (nowWib.hour !in 19..22) return Result.success()
        val tomorrowIso = nowWib.toLocalDate().plusDays(1).toString()
        val settings = prefs.getCurrentSettings()
        if (settings.lastPlannedDateWib == tomorrowIso) return Result.success()

        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val openIntent = PendingIntent.getActivity(
            applicationContext, 3008,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(applicationContext, LockInApp.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_lockin)
            .setLargeIcon(BitmapFactory.decodeResource(applicationContext.resources, R.drawable.logo_lockin))
            .setColor(0xFF3E523A.toInt())
            .setContentTitle("Atur Jam Belajar Besok")
            .setContentText("Materi & durasi belajar besok sudah siap. Pilih jam yang cocok di sela kuliah atau kegiatanmu.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .build()
        nm.notify(3008, n)
        return Result.success()
    }
}

/**
 * Periodically checks GitHub Releases for any newly published tag and notifies the user
 * once per tag so they can install the verified signed update without losing progress.
 */
class AppUpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params), KoinComponent {
    private val updateManager: AppUpdateManager by inject()
    private val prefs: com.lockin.app.data.preferences.LockInPreferences by inject()

    override suspend fun doWork(): Result {
        val result = updateManager.checkLatestRelease()
        val info = result.getOrNull() ?: return Result.success()
        val settings = prefs.getCurrentSettings()
        if (settings.lastNotifiedUpdateTag.equals(info.tagName, ignoreCase = true)) {
            return Result.success()
        }
        prefs.setLastNotifiedUpdateTag(info.tagName)

        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val openIntent = PendingIntent.getActivity(
            applicationContext, 3009,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(applicationContext, LockInApp.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_lockin)
            .setLargeIcon(BitmapFactory.decodeResource(applicationContext.resources, R.drawable.logo_lockin))
            .setColor(0xFF3E523A.toInt())
            .setContentTitle("Update Scholarin ${info.tagName} Tersedia")
            .setContentText("Ketuk untuk unduh & pasang aman (progress BKT & jadwal tetap utuh).")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .build()
        nm.notify(3009, n)
        return Result.success()
    }
}
