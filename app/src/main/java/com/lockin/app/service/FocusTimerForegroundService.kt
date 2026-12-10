package com.lockin.app.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.lockin.app.LockInApp
import com.lockin.app.MainActivity
import com.lockin.app.R
import com.lockin.app.data.local.AppDatabase
import com.lockin.app.data.local.FocusSessionEntity
import com.lockin.app.data.preferences.LockInPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class FocusTimerUiState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val title: String = "",
    val category: String = "MATH",
    val linkedId: String = "",
    val mode: String = "DEEP_WORK", // DEEP_WORK, ORAL_MATH, SHORT_BREAK, LONG_BREAK
    val totalSeconds: Int = 50 * 60,
    val remainingSeconds: Int = 50 * 60,
    val startedAtEpoch: Long = 0L,
    val blockApps: Boolean = false,
    val justFinishedPhase: String? = null
)

object FocusTimerStateHolder {
    private val _state = MutableStateFlow(FocusTimerUiState())
    val state: StateFlow<FocusTimerUiState> = _state.asStateFlow()

    fun update(transform: (FocusTimerUiState) -> FocusTimerUiState) {
        _state.value = transform(_state.value)
    }

    fun consumeFinishedPhase() {
        if (_state.value.justFinishedPhase != null) {
            _state.value = _state.value.copy(justFinishedPhase = null)
        }
    }
}

class FocusTimerForegroundService : Service() {

    private val db: AppDatabase by inject()
    private val prefs: LockInPreferences by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickJob: Job? = null
    private val stoppingGuard = AtomicBoolean(false)
    private val activeSessionToken = AtomicLong(0L)
    @Volatile private var targetEndEpochMs: Long = 0L
    private var cachedLogoBitmap: android.graphics.Bitmap? = null

    override fun onCreate() {
        super.onCreate()
        cachedLogoBitmap = runCatching { BitmapFactory.decodeResource(resources, R.drawable.logo_lockin) }.getOrNull()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent.action) {
            ACTION_START -> {
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "Deep Work"
                val category = intent.getStringExtra(EXTRA_CATEGORY) ?: "MATH"
                val linkedId = intent.getStringExtra(EXTRA_LINKED_ID) ?: ""
                val mode = intent.getStringExtra(EXTRA_MODE) ?: "DEEP_WORK"
                val minutes = intent.getIntExtra(EXTRA_MINUTES, 50).coerceAtLeast(1)
                val blockApps = intent.getBooleanExtra(EXTRA_BLOCK_APPS, false)
                startSession(title, category, linkedId, mode, minutes * 60, blockApps)
            }
            ACTION_PAUSE -> pauseSession()
            ACTION_RESUME -> resumeSession()
            ACTION_STOP -> stopAndPersist(completed = false)
            else -> if (!FocusTimerStateHolder.state.value.isRunning) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startSession(title: String, category: String, linkedId: String, mode: String, totalSec: Int, blockApps: Boolean) {
        val token = activeSessionToken.incrementAndGet()
        stoppingGuard.set(false)
        val now = System.currentTimeMillis()
        targetEndEpochMs = now + totalSec * 1000L
        val isBreak = mode == "SHORT_BREAK" || mode == "LONG_BREAK"
        val effectiveBlock = !isBreak && blockApps
        FocusTimerStateHolder.update {
            FocusTimerUiState(
                isRunning = true,
                isPaused = false,
                title = title,
                category = category,
                linkedId = linkedId,
                mode = mode,
                totalSeconds = totalSec,
                remainingSeconds = totalSec,
                startedAtEpoch = now,
                blockApps = effectiveBlock
            )
        }
        scope.launch {
            if (activeSessionToken.get() != token) return@launch
            prefs.setActiveTimerState(
                running = true,
                title = title,
                category = category,
                linkedId = linkedId,
                mode = mode,
                endsAtEpoch = targetEndEpochMs,
                blockApps = effectiveBlock
            )
        }
        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
        launchTicker()
    }

    private fun pauseSession() {
        val cur = FocusTimerStateHolder.state.value
        if (!cur.isRunning || cur.isPaused) return
        tickJob?.cancel()
        val rem = ((targetEndEpochMs - System.currentTimeMillis() + 999L) / 1000L).toInt().coerceIn(0, cur.totalSeconds)
        FocusTimerStateHolder.update { it.copy(isPaused = true, remainingSeconds = rem) }
        scope.launch {
            prefs.setActiveTimerState(
                running = true,
                title = cur.title,
                category = cur.category,
                linkedId = cur.linkedId,
                mode = cur.mode,
                endsAtEpoch = 0L,
                blockApps = cur.blockApps
            )
        }
        updateNotification()
    }

    private fun resumeSession() {
        val cur = FocusTimerStateHolder.state.value
        if (!cur.isRunning || !cur.isPaused) return
        targetEndEpochMs = System.currentTimeMillis() + cur.remainingSeconds * 1000L
        FocusTimerStateHolder.update { it.copy(isPaused = false) }
        scope.launch {
            prefs.setActiveTimerState(
                running = true,
                title = cur.title,
                category = cur.category,
                linkedId = cur.linkedId,
                mode = cur.mode,
                endsAtEpoch = targetEndEpochMs,
                blockApps = cur.blockApps
            )
        }
        launchTicker()
        updateNotification()
    }

    private fun launchTicker() {
        tickJob?.cancel()
        tickJob = scope.launch {
            while (true) {
                delay(1_000L)
                val cur = FocusTimerStateHolder.state.value
                if (!cur.isRunning) break
                if (cur.isPaused) continue
                // Wall-clock deadline prevents drift if Android Doze pauses coroutine delays
                val next = ((targetEndEpochMs - System.currentTimeMillis() + 999L) / 1000L).toInt().coerceAtLeast(0)
                if (next <= 0) {
                    FocusTimerStateHolder.update { it.copy(remainingSeconds = 0) }
                    stopAndPersist(completed = true)
                    break
                } else {
                    FocusTimerStateHolder.update { it.copy(remainingSeconds = next) }
                    updateNotification()
                }
            }
        }
    }

    private fun stopAndPersist(completed: Boolean) {
        if (!stoppingGuard.compareAndSet(false, true)) return
        val stopToken = activeSessionToken.get()
        tickJob?.cancel()
        val cur = FocusTimerStateHolder.state.value
        val elapsedSeconds = (cur.totalSeconds - cur.remainingSeconds).coerceAtLeast(0)
        val endEpoch = System.currentTimeMillis()

        FocusTimerStateHolder.update {
            FocusTimerUiState(
                isRunning = false,
                mode = if (completed && (cur.mode == "DEEP_WORK" || cur.mode == "ORAL_MATH")) "SHORT_BREAK" else "DEEP_WORK",
                totalSeconds = if (completed && (cur.mode == "DEEP_WORK" || cur.mode == "ORAL_MATH")) 5 * 60 else 50 * 60,
                remainingSeconds = if (completed && (cur.mode == "DEEP_WORK" || cur.mode == "ORAL_MATH")) 5 * 60 else 50 * 60,
                justFinishedPhase = if (completed) cur.mode else null
            )
        }
        scope.launch {
            runCatching {
                if (activeSessionToken.get() == stopToken) {
                    prefs.setActiveTimerState(running = false, blockApps = false)
                }
                val isBreak = cur.mode == "SHORT_BREAK" || cur.mode == "LONG_BREAK"
                if (!isBreak && elapsedSeconds >= 60) {
                    val loggedMins = (elapsedSeconds / 60).coerceAtLeast(1)
                    db.focusSessionDao().insert(
                        FocusSessionEntity(
                            id = UUID.randomUUID().toString(),
                            startedAtEpoch = if (cur.startedAtEpoch > 0L) cur.startedAtEpoch else endEpoch - elapsedSeconds * 1000L,
                            endedAtEpoch = endEpoch,
                            durationSeconds = elapsedSeconds,
                            category = cur.category,
                            linkedId = cur.linkedId,
                            linkedTitle = cur.title,
                            mode = cur.mode,
                            completed = completed
                        )
                    )
                    if (cur.linkedId.isNotBlank()) {
                        if (cur.category == "PROJECT") {
                            db.portfolioDao().addMinutes(cur.linkedId, loggedMins)
                        } else {
                            db.masteryDao().addMinutes(cur.linkedId, loggedMins)
                        }
                    }
                }
                if (completed) {
                    notifyCompleted(cur.title, elapsedSeconds / 60)
                }
            }
            if (activeSessionToken.get() == stopToken) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun notifyCompleted(title: String, mins: Int) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val logoBitmap = cachedLogoBitmap ?: BitmapFactory.decodeResource(resources, R.drawable.logo_lockin)
        val n = NotificationCompat.Builder(this, LockInApp.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_lockin)
            .setLargeIcon(logoBitmap)
            .setColor(0xFF3E523A.toInt())
            .setContentTitle("Sesi Fokus Scholarin Selesai ($mins menit)")
            .setContentText("Tercatat untuk: $title. Istirahat sejenak atau lanjut blok berikutnya.")
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIF_DONE_ID, n)
    }

    private fun buildNotification(): Notification {
        val cur = FocusTimerStateHolder.state.value
        val mins = cur.remainingSeconds / 60
        val secs = cur.remainingSeconds % 60
        val timeText = String.format("%02d:%02d", mins, secs)

        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val toggleActionIntent = PendingIntent.getService(
            this, 1,
            Intent(this, FocusTimerForegroundService::class.java).apply {
                action = if (cur.isPaused) ACTION_RESUME else ACTION_PAUSE
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopActionIntent = PendingIntent.getService(
            this, 2,
            Intent(this, FocusTimerForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val logoBitmap = cachedLogoBitmap ?: BitmapFactory.decodeResource(resources, R.drawable.logo_lockin)
        val isBreak = cur.mode == "SHORT_BREAK" || cur.mode == "LONG_BREAK"
        val notifBody = when {
            isBreak -> "Istirahat sejenak · Sosmed bebas"
            cur.isPaused && cur.blockApps -> "Dijeda · Kunci sosmed sesi masih aktif"
            cur.isPaused -> "Dijeda · Belajar tambahan (sosmed bebas)"
            cur.blockApps -> "Fokus Terkunci · Sosmed diblokir | WhatsApp, AI, Chrome & YouTube bebas"
            else -> "Belajar Tambahan · Timer fokus berjalan tanpa blokir aplikasi"
        }
        return NotificationCompat.Builder(this, LockInApp.CHANNEL_TIMER)
            .setSmallIcon(R.drawable.ic_stat_lockin)
            .setLargeIcon(logoBitmap)
            .setColor(0xFF3E523A.toInt())
            .setContentTitle("${cur.title} · $timeText")
            .setContentText(notifBody)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, if (cur.isPaused) "Lanjut" else "Jeda", toggleActionIntent)
            .addAction(0, "Selesai", stopActionIntent)
            .build()
    }

    private fun updateNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        nm.notify(NOTIF_ID, buildNotification())
    }

    override fun onDestroy() {
        tickJob?.cancel()
        if (FocusTimerStateHolder.state.value.isRunning) {
            FocusTimerStateHolder.update { FocusTimerUiState(isRunning = false) }
            CoroutineScope(Dispatchers.IO).launch {
                runCatching { prefs.setActiveTimerState(running = false, blockApps = false) }
            }
        }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.lockin.app.TIMER_START"
        const val ACTION_PAUSE = "com.lockin.app.TIMER_PAUSE"
        const val ACTION_RESUME = "com.lockin.app.TIMER_RESUME"
        const val ACTION_STOP = "com.lockin.app.TIMER_STOP"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_CATEGORY = "extra_category"
        const val EXTRA_LINKED_ID = "extra_linked_id"
        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_MINUTES = "extra_minutes"
        const val EXTRA_BLOCK_APPS = "extra_block_apps"

        private const val NOTIF_ID = 1001
        private const val NOTIF_DONE_ID = 1002

        fun start(
            context: Context,
            title: String,
            category: String,
            linkedId: String,
            mode: String,
            minutes: Int,
            blockApps: Boolean = false
        ) {
            val intent = Intent(context, FocusTimerForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_CATEGORY, category)
                putExtra(EXTRA_LINKED_ID, linkedId)
                putExtra(EXTRA_MODE, mode)
                putExtra(EXTRA_MINUTES, minutes)
                putExtra(EXTRA_BLOCK_APPS, blockApps)
            }
            context.startForegroundService(intent)
        }

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, FocusTimerForegroundService::class.java).apply {
                this.action = action
            }
            runCatching { context.startService(intent) }
        }
    }
}
