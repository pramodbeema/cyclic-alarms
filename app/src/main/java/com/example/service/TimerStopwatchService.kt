package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.audio.SynthPlayer
import com.example.util.WidgetTileSyncHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// ─────────────────────────────────────────────────────────────────────────────
//  Data model for a single timer instance
// ─────────────────────────────────────────────────────────────────────────────
data class TimerInstance(
    val id: Int,
    val label: String = "Timer ${id + 1}",
    val totalMs: Long = 0L,
    val remainingMs: Long = 0L,
    val isRunning: Boolean = false,
    val isFinished: Boolean = false,
    val isCustomLabel: Boolean = false,
)

data class StopwatchInstance(
    val id: Int,
    val label: String = "Stopwatch ${id + 1}",
    val elapsedMs: Long = 0L,
    val isRunning: Boolean = false,
    val laps: List<Long> = emptyList(),
    val lastLapMs: Long = 0L,
    val isCustomLabel: Boolean = false,
)

// ─────────────────────────────────────────────────────────────────────────────
//  Singleton state — shared between Service and UI composables
// ─────────────────────────────────────────────────────────────────────────────
object TimerStopwatchState {
    // Unlimited timers
    private val _timers = MutableStateFlow<List<TimerInstance>>(emptyList())
    val timers = _timers.asStateFlow()

    // Unlimited stopwatches
    private val _stopwatches = MutableStateFlow(
        listOf(StopwatchInstance(id = 0, label = "Stopwatch 1", isCustomLabel = false))
    )
    val stopwatches = _stopwatches.asStateFlow()

    // Legacy single-stopwatch mirrors (kept in sync with the primary/first running stopwatch for QS tiles)
    private val _swElapsedMs = MutableStateFlow(0L)
    val swElapsedMs = _swElapsedMs.asStateFlow()

    private val _swRunning = MutableStateFlow(false)
    val swRunning = _swRunning.asStateFlow()

    private val _swLaps = MutableStateFlow<List<Long>>(emptyList())
    val swLaps = _swLaps.asStateFlow()

    private val _swLastLapMs = MutableStateFlow(0L)
    val swLastLapMs = _swLastLapMs.asStateFlow()

    private fun syncPrimaryStopwatchMirror() {
        val list = _stopwatches.value
        val active = list.firstOrNull { it.isRunning } ?: list.firstOrNull()
        _swElapsedMs.value = active?.elapsedMs ?: 0L
        _swRunning.value = list.any { it.isRunning }
        _swLaps.value = active?.laps ?: emptyList()
        _swLastLapMs.value = active?.lastLapMs ?: 0L
    }

    // ── Timer operations ──
    fun addTimer(): Int {
        val newId = (_timers.value.maxOfOrNull { it.id } ?: -1) + 1
        val newIndex = _timers.value.size + 1
        _timers.value = _timers.value + TimerInstance(id = newId, label = "Timer $newIndex", isCustomLabel = false)
        return newId
    }

    fun removeTimer(id: Int) {
        val remaining = _timers.value.filter { it.id != id }
        _timers.value = remaining.mapIndexed { index, timer ->
            if (!timer.isCustomLabel) {
                timer.copy(label = "Timer ${index + 1}")
            } else timer
        }
    }

    fun startTimer(id: Int) {
        _timers.value = _timers.value.map { t ->
            if (t.id == id && !t.isFinished && t.remainingMs > 0) t.copy(isRunning = true) else t
        }
    }

    fun pauseTimer(id: Int) {
        _timers.value = _timers.value.map { t ->
            if (t.id == id) t.copy(isRunning = false) else t
        }
    }

    fun setTimerDuration(id: Int, totalMs: Long) {
        _timers.value = _timers.value.map { t ->
            if (t.id == id) t.copy(totalMs = totalMs, remainingMs = totalMs, isRunning = false, isFinished = false) else t
        }
    }

    fun resetTimer(id: Int) {
        _timers.value = _timers.value.map { t ->
            if (t.id == id) t.copy(remainingMs = t.totalMs, isRunning = false, isFinished = false) else t
        }
    }

    /** Resets ALL finished timers back to their original duration without touching running ones.
     *  Called by the service AFTER releasing the alert wake lock, so the lock screen is re-engaged
     *  before [isAlertActive] transitions to false in the UI. */
    fun resetFinishedTimers() {
        _timers.value = _timers.value.map { t ->
            if (t.isFinished) t.copy(remainingMs = t.totalMs, isRunning = false, isFinished = false) else t
        }
    }

    fun clearTimer(id: Int) {
        _timers.value = _timers.value.map { t ->
            if (t.id == id) t.copy(totalMs = 0L, remainingMs = 0L, isRunning = false, isFinished = false) else t
        }
    }

    fun updateLabel(id: Int, label: String) {
        val trimmed = label.trim()
        _timers.value = _timers.value.mapIndexed { index, t ->
            if (t.id == id) {
                if (trimmed.isNotEmpty()) {
                    t.copy(label = trimmed, isCustomLabel = true)
                } else {
                    t.copy(label = "Timer ${index + 1}", isCustomLabel = false)
                }
            } else t
        }
    }

    // Internal tick — called by service
    internal fun tickTimers(tickMs: Long): List<Int> {
        val finished = mutableListOf<Int>()
        _timers.value = _timers.value.map { t ->
            if (t.isRunning && t.remainingMs > 0L) {
                val newRemaining = (t.remainingMs - tickMs).coerceAtLeast(0L)
                if (newRemaining == 0L) {
                    finished.add(t.id)
                    t.copy(remainingMs = 0L, isRunning = false, isFinished = true)
                } else {
                    t.copy(remainingMs = newRemaining)
                }
            } else t
        }
        return finished
    }

    // ── Stopwatch operations (unlimited instances) ──
    fun addStopwatch(): Int {
        val newId = (_stopwatches.value.maxOfOrNull { it.id } ?: -1) + 1
        val newIndex = _stopwatches.value.size + 1
        _stopwatches.value = _stopwatches.value + StopwatchInstance(
            id = newId,
            label = "Stopwatch $newIndex",
            isCustomLabel = false
        )
        syncPrimaryStopwatchMirror()
        return newId
    }

    fun removeStopwatch(id: Int) {
        if (_stopwatches.value.size <= 1) return
        val remaining = _stopwatches.value.filter { it.id != id }
        _stopwatches.value = remaining.mapIndexed { index, sw ->
            if (!sw.isCustomLabel) sw.copy(label = "Stopwatch ${index + 1}") else sw
        }
        syncPrimaryStopwatchMirror()
    }

    fun updateStopwatchLabel(id: Int, label: String) {
        val trimmed = label.trim()
        _stopwatches.value = _stopwatches.value.mapIndexed { index, sw ->
            if (sw.id == id) {
                if (trimmed.isNotEmpty()) sw.copy(label = trimmed, isCustomLabel = true)
                else sw.copy(label = "Stopwatch ${index + 1}", isCustomLabel = false)
            } else sw
        }
    }

    fun startStopwatch(id: Int) {
        _stopwatches.value = _stopwatches.value.map { sw ->
            if (sw.id == id) sw.copy(isRunning = true) else sw
        }
        syncPrimaryStopwatchMirror()
    }

    fun pauseStopwatch(id: Int) {
        _stopwatches.value = _stopwatches.value.map { sw ->
            if (sw.id == id) sw.copy(isRunning = false) else sw
        }
        syncPrimaryStopwatchMirror()
    }

    fun resetStopwatch(id: Int) {
        _stopwatches.value = _stopwatches.value.map { sw ->
            if (sw.id == id) sw.copy(elapsedMs = 0L, isRunning = false, laps = emptyList(), lastLapMs = 0L) else sw
        }
        syncPrimaryStopwatchMirror()
    }

    fun lapStopwatch(id: Int) {
        _stopwatches.value = _stopwatches.value.map { sw ->
            if (sw.id == id) {
                val lapTime = sw.elapsedMs - sw.lastLapMs
                sw.copy(laps = sw.laps + lapTime, lastLapMs = sw.elapsedMs)
            } else sw
        }
        syncPrimaryStopwatchMirror()
    }

    // Legacy single-stopwatch helpers (operate on primary stopwatch)
    fun startStopwatch() {
        val firstId = _stopwatches.value.firstOrNull()?.id ?: addStopwatch()
        startStopwatch(firstId)
    }

    fun pauseStopwatch() {
        _stopwatches.value = _stopwatches.value.map { it.copy(isRunning = false) }
        syncPrimaryStopwatchMirror()
    }

    fun resetStopwatch() {
        _stopwatches.value = _stopwatches.value.map {
            it.copy(elapsedMs = 0L, isRunning = false, laps = emptyList(), lastLapMs = 0L)
        }
        syncPrimaryStopwatchMirror()
    }

    fun lapStopwatch() {
        val targetId = (_stopwatches.value.firstOrNull { it.isRunning } ?: _stopwatches.value.firstOrNull())?.id ?: return
        lapStopwatch(targetId)
    }

    // Internal tick — called by service
    internal fun tickStopwatch(tickMs: Long) {
        if (_stopwatches.value.any { it.isRunning }) {
            _stopwatches.value = _stopwatches.value.map { sw ->
                if (sw.isRunning) sw.copy(elapsedMs = sw.elapsedMs + tickMs) else sw
            }
            syncPrimaryStopwatchMirror()
        }
    }

    fun isAnythingRunning(): Boolean {
        return _timers.value.any { it.isRunning } || _stopwatches.value.any { it.isRunning }
    }

    fun isAnyTimerFinished(): Boolean {
        return _timers.value.any { it.isFinished }
    }

    /** True only when at least one timer/stopwatch is actively running OR a timer is finished & alerting. */
    fun hasActiveForegroundWork(): Boolean {
        return isAnythingRunning() || isAnyTimerFinished()
    }

    fun hasActiveOrPausedSession(): Boolean {
        val hasTimers = _timers.value.any { it.isRunning || (it.remainingMs < it.totalMs && !it.isFinished) }
        val hasStopwatch = _stopwatches.value.any { it.isRunning || it.elapsedMs > 0L }
        return hasTimers || hasStopwatch
    }

    /** Explicitly stop and reset all running or finished timers and the stopwatch. */
    fun stopAll() {
        _timers.value = _timers.value.map { t ->
            t.copy(remainingMs = t.totalMs, isRunning = false, isFinished = false)
        }
        resetStopwatch()
    }
}

// ─────────────────────────────────────────────────────────────────────────────
//  Foreground Service
// ─────────────────────────────────────────────────────────────────────────────
class TimerStopwatchService : Service() {
    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Default + serviceJob)
    private var tickJob: Job? = null
    private val TICK_MS = 20L
    private val NOTIF_ID = 2001
    private val SILENT_NOTIF_ID = 2002
    private val ALERT_NOTIF_ID = 2003
    private val CHANNEL_ID = "timer_stopwatch_channel"
    private val ALERT_CHANNEL_ID = "timer_alert_channel_v2"
    private val LEGACY_ALERT_CHANNEL_ID = "timer_alert_channel"
    private val SILENT_CHANNEL_ID = "timer_silent_bg_channel"

    companion object {
        const val ACTION_START = "TS_START"
        const val ACTION_STOP_SELF = "TS_STOP_SELF"
        const val ACTION_STOP_ALERT = "TS_STOP_ALERT"
        const val ACTION_SYNC_OR_STOP = "TS_SYNC_OR_STOP"

        @Volatile
        var isServiceRunning: Boolean = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, TimerStopwatchService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            cancelNotificationsStatic(context)
            if (isServiceRunning) {
                val intent = Intent(context, TimerStopwatchService::class.java).apply {
                    action = ACTION_STOP_SELF
                }
                try {
                    context.startService(intent)
                } catch (_: Exception) {}
            } else {
                TimerStopwatchState.stopAll()
            }
            WidgetTileSyncHelper.refreshTilesAndWidgets(context)
        }

        fun stopAlert(context: Context) {
            if (isServiceRunning) {
                val intent = Intent(context, TimerStopwatchService::class.java).apply {
                    action = ACTION_STOP_ALERT
                }
                try {
                    context.startService(intent)
                } catch (_: Exception) {
                    SynthPlayer.stop()
                    TimerStopwatchState.resetFinishedTimers()
                    cancelNotificationsStatic(context)
                }
            } else {
                SynthPlayer.stop()
                TimerStopwatchState.resetFinishedTimers()
                cancelNotificationsStatic(context)
            }
            WidgetTileSyncHelper.refreshTilesAndWidgets(context)
        }

        /** Synchronizes or tears down the foreground service if nothing is running or finished,
         *  ensuring zero lingering non-running notifications in the shade while keeping paused states in memory. */
        fun syncOrStop(context: Context) {
            if (!TimerStopwatchState.hasActiveForegroundWork()) {
                cancelNotificationsStatic(context)
            }
            if (isServiceRunning) {
                val intent = Intent(context, TimerStopwatchService::class.java).apply {
                    action = ACTION_SYNC_OR_STOP
                }
                try {
                    context.startService(intent)
                } catch (_: Exception) {}
            }
            WidgetTileSyncHelper.refreshTilesAndWidgets(context)
        }

        fun stopIfIdle(context: Context) {
            syncOrStop(context)
        }

        private fun cancelNotificationsStatic(context: Context) {
            try {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(2001)
                nm.cancel(2002)
                nm.cancel(2003)
            } catch (_: Exception) {}
        }
    }

    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_SELF -> {
                stopAlertSound()
                TimerStopwatchState.stopAll()
                stopAndClearNotifications()
                WidgetTileSyncHelper.refreshTilesAndWidgets(this)
                return START_NOT_STICKY
            }
            ACTION_STOP_ALERT -> {
                // 1. Release wake lock FIRST — so the screen is no longer force-kept on.
                stopAlertSound()
                // 2. Reset finished timers AFTER the wake lock is released — this causes
                //    isAlertActive to become false in MainActivity, which then calls
                //    moveTaskToBack(true) AFTER the screen can dim/keyguard can re-engage.
                TimerStopwatchState.resetFinishedTimers()
                WidgetTileSyncHelper.refreshTilesAndWidgets(this)
                if (!TimerStopwatchState.hasActiveForegroundWork()) {
                    stopAndClearNotifications()
                    return START_NOT_STICKY
                } else {
                    val notifMgr = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                    notifMgr.cancel(SILENT_NOTIF_ID)
                    notifMgr.cancel(ALERT_NOTIF_ID)
                    startForeground(NOTIF_ID, buildNotification())
                    return START_STICKY
                }
            }
            ACTION_SYNC_OR_STOP -> {
                WidgetTileSyncHelper.refreshTilesAndWidgets(this)
                if (!TimerStopwatchState.hasActiveForegroundWork() && !isPlayingAlert) {
                    stopAlertSound()
                    stopAndClearNotifications()
                    return START_NOT_STICKY
                } else if (!isFullScreenActivityActive && !TimerStopwatchState.isAnyTimerFinished()) {
                    val notifMgr = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                    notifMgr.cancel(SILENT_NOTIF_ID)
                    notifMgr.cancel(ALERT_NOTIF_ID)
                    startForeground(NOTIF_ID, buildNotification())
                }
                return START_STICKY
            }
        }

        if (!TimerStopwatchState.hasActiveForegroundWork() && !isPlayingAlert) {
            stopAndClearNotifications()
            return START_NOT_STICKY
        }

        startForeground(NOTIF_ID, buildNotification())
        startTicking()
        WidgetTileSyncHelper.refreshTilesAndWidgets(this)
        return START_STICKY
    }

    private fun stopAndClearNotifications() {
        tickJob?.cancel()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (_: Exception) {}
        try {
            val notifMgr = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            notifMgr.cancel(NOTIF_ID)
            notifMgr.cancel(SILENT_NOTIF_ID)
            notifMgr.cancel(ALERT_NOTIF_ID)
        } catch (_: Exception) {}
        isServiceRunning = false
        stopSelf()
    }

    private fun startTicking() {
        tickJob?.cancel()
        tickJob = serviceScope.launch {
            var notifTickCounter = 0
            while (true) {
                delay(TICK_MS)
                val finishedTimers = TimerStopwatchState.tickTimers(TICK_MS)
                TimerStopwatchState.tickStopwatch(TICK_MS)

                // Play alert sound for each finished timer
                if (finishedTimers.isNotEmpty()) {
                    playTimerFinishSound()
                    WidgetTileSyncHelper.refreshTilesAndWidgets(this@TimerStopwatchService)
                }

                // If nothing is actively running AND no timer alert is ringing, shut down service & clear notifications
                if (!TimerStopwatchState.hasActiveForegroundWork() && !isPlayingAlert) {
                    stopAndClearNotifications()
                    WidgetTileSyncHelper.refreshTilesAndWidgets(this@TimerStopwatchService)
                    break
                }

                // Update progress notification every ~500ms ONLY when no finished heads-up/full-screen UI is active
                notifTickCounter++
                if (notifTickCounter >= 25) {
                    notifTickCounter = 0
                    if (!isFullScreenActivityActive && !TimerStopwatchState.isAnyTimerFinished()) {
                        val notifMgr = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                        notifMgr.notify(NOTIF_ID, buildNotification())
                    }
                }
            }
        }
    }

    private var alertWakeLock: PowerManager.WakeLock? = null
    private var isPlayingAlert = false
    private var isFullScreenActivityActive = false

    private fun stopAlertSound() {
        try {
            SynthPlayer.stop()
            isPlayingAlert = false
            isFullScreenActivityActive = false
            alertWakeLock?.let {
                if (it.isHeld) it.release()
            }
            alertWakeLock = null
        } catch (_: Exception) {}
    }

    private fun playTimerFinishSound() {
        try {
            stopAlertSound()

            // Acquire FULL WakeLock to turn on the screen when timer goes off on locked device.
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            @Suppress("DEPRECATION")
            alertWakeLock = pm.newWakeLock(
                PowerManager.FULL_WAKE_LOCK or
                PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "com.example:TimerFinishWakeLock"
            ).also { it.acquire(5 * 60 * 1000L /* 5 min max */) }

            isPlayingAlert = true
            // Play "High Pitch" synth preset in a loop
            SynthPlayer.playPreset(this, "High Pitch", loop = true, volume = 1.0f)

            // Vibrate
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as android.os.VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 500, 300, 500), -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(0, 500, 300, 500), -1)
            }

            val prefs = getSharedPreferences("alarm_settings", Context.MODE_PRIVATE)
            val autoOpenOnFinish = prefs.getBoolean("timer_auto_open_on_finish", false)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
            val isLocked = km?.isKeyguardLocked == true

            val notifMgr = getSystemService(NOTIFICATION_SERVICE) as NotificationManager

            if (autoOpenOnFinish || isLocked) {
                // Launch MainActivity full-screen when user opted in or when device is locked
                val launchIntent = Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP
                    action = "SHOW_TIMER_FINISH"
                    putExtra("NAVIGATE_TO_TAB", 1)
                }
                startActivity(launchIntent)
                isFullScreenActivityActive = true

                // Switch foreground to silent minimal channel and clear NOTIF_ID/ALERT_NOTIF_ID
                startForeground(SILENT_NOTIF_ID, buildSilentNotification())
                notifMgr.cancel(NOTIF_ID)
                notifMgr.cancel(ALERT_NOTIF_ID)
            } else {
                // User is in another app and disabled auto-open: ring in background and
                // post a fresh heads-up push notification on ALERT_NOTIF_ID (no setSilent)
                // so it pops up cleanly at the top of the screen.
                isFullScreenActivityActive = false
                startForeground(ALERT_NOTIF_ID, buildFinishedHeadsUpNotification())
                notifMgr.cancel(NOTIF_ID)
                notifMgr.cancel(SILENT_NOTIF_ID)
            }
        } catch (_: Exception) {
            isFullScreenActivityActive = false
        }
    }

    private fun buildNotification(): android.app.Notification {
        val state = TimerStopwatchState
        val runningTimers = state.timers.value.filter { it.isRunning }
        val finishedTimers = state.timers.value.filter { it.isFinished }
        val runningStopwatches = state.stopwatches.value.filter { it.isRunning }
        val swRunning = runningStopwatches.isNotEmpty()
        val hasFinished = finishedTimers.isNotEmpty() || isPlayingAlert

        val targetTab = if (swRunning && runningTimers.isEmpty() && !hasFinished) 2 else 1

        val notifTitle = when {
            hasFinished -> "Timer Finished!"
            runningTimers.isNotEmpty() && swRunning -> "Timer & Stopwatch"
            runningTimers.isNotEmpty() -> "Timer"
            else -> "Stopwatch"
        }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            action = if (hasFinished) "SHOW_TIMER_FINISH" else "NAVIGATE_TAB_$targetTab"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("NAVIGATE_TO_TAB", targetTab)
        }

        val contentIntent = PendingIntent.getActivity(
            this, targetTab + 8000,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prefs = getSharedPreferences("alarm_settings", Context.MODE_PRIVATE)
        val autoOpenOnFinish = prefs.getBoolean("timer_auto_open_on_finish", false)
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
        val isLocked = km?.isKeyguardLocked == true

        val fullScreenIntent = if (hasFinished && !isFullScreenActivityActive && (autoOpenOnFinish || isLocked)) {
            PendingIntent.getActivity(
                this, 8888,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else null

        val parts = mutableListOf<String>()
        if (hasFinished) {
            val names = finishedTimers.map { it.label }.ifEmpty { listOf("Timer") }
            parts.add("Time's up for ${names.joinToString(", ")}")
        }
        runningTimers.forEach { t ->
            val h = t.remainingMs / 3_600_000L
            val m = (t.remainingMs / 60_000L) % 60
            val s = (t.remainingMs / 1_000L) % 60
            parts.add("${t.label}: ${if (h > 0) "%02d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)}")
        }
        runningStopwatches.forEach { sw ->
            val e = sw.elapsedMs
            val m = (e / 60_000L) % 60
            val s = (e / 1_000L) % 60
            val cs = (e % 1_000L) / 10
            parts.add("${sw.label}: %02d:%02d.%02d".format(m, s, cs))
        }

        val text = if (parts.isNotEmpty()) parts.joinToString("  •  ") else ""
        val channelToUse = if (hasFinished) ALERT_CHANNEL_ID else CHANNEL_ID

        val builder = NotificationCompat.Builder(this, channelToUse)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(notifTitle)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setContentIntent(contentIntent)

        if (hasFinished) {
            val finishedPriority = if (isFullScreenActivityActive)
                NotificationCompat.PRIORITY_DEFAULT
            else
                NotificationCompat.PRIORITY_MAX
            builder.setPriority(finishedPriority)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            if (fullScreenIntent != null) {
                builder.setFullScreenIntent(fullScreenIntent, true)
            }
        } else {
            builder.setPriority(NotificationCompat.PRIORITY_LOW)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        }

        val isActive = TimerStopwatchState.hasActiveForegroundWork() || isPlayingAlert
        if (isActive) {
            val stopIntent = PendingIntent.getService(
                this, 9999,
                Intent(this, TimerStopwatchService::class.java).apply { action = ACTION_STOP_SELF },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.setOngoing(true)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop All", stopIntent)
        } else {
            builder.setOngoing(false)
        }

        val notif = builder.build()
        if (isActive) {
            notif.flags = notif.flags or
                android.app.Notification.FLAG_NO_CLEAR or
                android.app.Notification.FLAG_ONGOING_EVENT
        }
        return notif
    }

    private fun buildFinishedHeadsUpNotification(): android.app.Notification {
        val finishedTimers = TimerStopwatchState.timers.value.filter { it.isFinished }
        val names = finishedTimers.map { it.label }.ifEmpty { listOf("Timer") }
        val text = "Time's up for ${names.joinToString(", ")} • Tap to open"

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            action = "SHOW_TIMER_FINISH"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("NAVIGATE_TO_TAB", 1)
        }
        val contentIntent = PendingIntent.getActivity(
            this, 8892,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopAlertIntent = PendingIntent.getService(
            this, 8893,
            Intent(this, TimerStopwatchService::class.java).apply { action = ACTION_STOP_ALERT },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Timer Finished!")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setShowWhen(true)
            .setOngoing(true)
            .setContentIntent(contentIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopAlertIntent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        }

        val notif = builder.build()
        notif.flags = notif.flags or
            android.app.Notification.FLAG_NO_CLEAR or
            android.app.Notification.FLAG_ONGOING_EVENT
        return notif
    }

    private fun buildSilentNotification(): android.app.Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            action = "SHOW_TIMER_FINISH"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("NAVIGATE_TO_TAB", 1)
        }
        val contentIntent = PendingIntent.getActivity(
            this, 8890,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopAlertIntent = PendingIntent.getService(
            this, 8891,
            Intent(this, TimerStopwatchService::class.java).apply { action = ACTION_STOP_ALERT },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, SILENT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Timer")
            .setContentText("Timer alert active • Tap to open")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setSilent(true)
            .setContentIntent(contentIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopAlertIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager

            // Delete legacy alert channel that had system notification sound enabled
            try {
                manager.deleteNotificationChannel(LEGACY_ALERT_CHANNEL_ID)
            } catch (_: Exception) {}

            val standardChannel = NotificationChannel(
                CHANNEL_ID,
                "Timer & Stopwatch",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows running timers and stopwatch in background"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(standardChannel)

            // Silent alert channel (sound = null): SynthPlayer plays the actual alarm audio;
            // Android MUST NOT play the default notification sound on top of the ringing timer!
            val alertChannel = NotificationChannel(
                ALERT_CHANNEL_ID,
                "Timer Finish Alert",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Shows lock screen popup when timer finishes (audio handled by app engine)"
                setShowBadge(true)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(alertChannel)

            val silentChannel = NotificationChannel(
                SILENT_CHANNEL_ID,
                "Timer Background (Silent)",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Silent foreground-service placeholder used when full-screen timer alert is active"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_SECRET
            }
            manager.createNotificationChannel(silentChannel)
        }
    }

    override fun onDestroy() {
        isServiceRunning = false
        stopAlertSound()
        tickJob?.cancel()
        serviceJob.cancel()
        val notifMgr = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        notifMgr.cancel(NOTIF_ID)
        notifMgr.cancel(SILENT_NOTIF_ID)
        notifMgr.cancel(ALERT_NOTIF_ID)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
