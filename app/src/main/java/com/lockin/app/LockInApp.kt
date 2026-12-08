package com.lockin.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.lockin.app.data.local.DatabaseInitializer
import com.lockin.app.di.appModule
import com.lockin.app.service.ScheduleAlarmScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class LockInApp : Application() {

    private val initializer: DatabaseInitializer by inject()
    private val db: com.lockin.app.data.local.AppDatabase by inject()
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@LockInApp)
            modules(appModule)
        }
        createNotificationChannels()
        appScope.launch {
            initializer.ensureSeeded()
            ScheduleAlarmScheduler.scheduleAll(this@LockInApp, db.scheduleDao().getEnabledOnce())
            ScheduleAlarmScheduler.registerPeriodicWorkers(this@LockInApp)
        }
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val timerChannel = NotificationChannel(
            CHANNEL_TIMER,
            "Focus Timer",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Timer Deep Work dan Lock-In yang berjalan di latar belakang"
        }
        val reminderChannel = NotificationChannel(
            CHANNEL_REMINDERS,
            "Jadwal & Recap Beasiswa",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Pengingat jadwal belajar, portofolio, dan recap mingguan"
        }
        nm.createNotificationChannel(timerChannel)
        nm.createNotificationChannel(reminderChannel)
    }

    companion object {
        const val CHANNEL_TIMER = "lockin_timer_channel"
        const val CHANNEL_REMINDERS = "lockin_reminders_channel"
    }
}
