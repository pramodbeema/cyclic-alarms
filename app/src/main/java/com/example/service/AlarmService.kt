package com.example.service

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.*
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.SynthPlayer
import com.example.data.AlarmLog
import com.example.data.AppDatabase
import com.example.data.AlarmRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object RingingState {
    data class ActiveAlarm(
        val alarmId: Int,
        val label: String,
        val hour: Int,
        val minute: Int,
        val soundPreset: String,
        val customTrackUri: String = "",
        val vibrate: Boolean,
        val volume: Float,
        val snoozeMinutes: Int = 5,
        val isSnoozed: Boolean = false,
        val snoozedAt: Long = 0L,
        val snoozedDurationMinutes: Int = 0
    )
    
    private val _activeAlarm = MutableStateFlow<ActiveAlarm?>(null)
    val activeAlarm = _activeAlarm.asStateFlow()
    
    fun startRinging(alarm: ActiveAlarm) {
        _activeAlarm.value = alarm
    }
    
    fun stopRinging() {
        _activeAlarm.value = null
    }
}

class AlarmService : Service() {
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)
    private lateinit var repository: AlarmRepository
    private var savedAlarmVolume: Int = -1
    private var savedRingerMode: Int = AudioManager.RINGER_MODE_NORMAL

    companion object {
        fun getSnoozeNotificationId(alarmId: Int): Int = (if (alarmId != -1) alarmId else 9999) + 4000

        fun dismissAlarm(context: Context, alarmId: Int, label: String, hour: Int, minute: Int) {
            val intent = Intent(context, AlarmService::class.java).apply {
                action = "DISMISS_ALARM"
                putExtra("ALARM_ID", alarmId)
                putExtra("ALARM_LABEL", label)
                putExtra("ALARM_HOUR", hour)
                putExtra("ALARM_MINUTE", minute)
            }
            context.startService(intent)
        }

        fun snoozeAlarm(
            context: Context,
            alarmId: Int,
            label: String,
            hour: Int,
            minute: Int,
            sound: String,
            vibrate: Boolean,
            volume: Float,
            snoozeMinutes: Int = 5,
            customTrackUri: String = ""
        ) {
            val intent = Intent(context, AlarmService::class.java).apply {
                action = "SNOOZE_ALARM"
                putExtra("ALARM_ID", alarmId)
                putExtra("ALARM_LABEL", label)
                putExtra("ALARM_HOUR", hour)
                putExtra("ALARM_MINUTE", minute)
                putExtra("ALARM_SOUND", sound)
                putExtra("ALARM_CUSTOM_URI", customTrackUri)
                putExtra("ALARM_VIBRATE", vibrate)
                putExtra("ALARM_VOLUME", volume)
                putExtra("ALARM_SNOOZE_MINUTES", snoozeMinutes)
            }
            context.startService(intent)
        }

        fun dismissSnoozedAlarm(context: Context, alarmId: Int, label: String, hour: Int, minute: Int) {
            val intent = Intent(context, AlarmService::class.java).apply {
                action = "DISMISS_SNOOZED_ALARM"
                putExtra("ALARM_ID", alarmId)
                putExtra("ALARM_LABEL", label)
                putExtra("ALARM_HOUR", hour)
                putExtra("ALARM_MINUTE", minute)
            }
            context.startService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val database = AppDatabase.getDatabase(this)
        repository = AlarmRepository(database.alarmDao(), this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val alarmId = intent?.getIntExtra("ALARM_ID", -1) ?: -1
        val label = intent?.getStringExtra("ALARM_LABEL") ?: "Alarm"
        val hour = intent?.getIntExtra("ALARM_HOUR", 0) ?: 0
        val minute = intent?.getIntExtra("ALARM_MINUTE", 0) ?: 0
        val soundPreset = intent?.getStringExtra("ALARM_SOUND") ?: "Zen Bowl"
        val customTrackUri = intent?.getStringExtra("ALARM_CUSTOM_URI") ?: ""
        val vibrate = intent?.getBooleanExtra("ALARM_VIBRATE", true) ?: true
        val volume = intent?.getFloatExtra("ALARM_VOLUME", 0.8f) ?: 0.8f
        val snoozeMinutes = intent?.getIntExtra("ALARM_SNOOZE_MINUTES", 5) ?: 5
        val isSnoozed = intent?.getBooleanExtra("ALARM_IS_SNOOZED", false) ?: false
        val snoozedAt = intent?.getLongExtra("ALARM_SNOOZED_AT", 0L) ?: 0L
        val snoozedDurationMinutes = intent?.getIntExtra("ALARM_SNOOZED_DURATION", 0) ?: 0

        when (action) {
            "START_ALARM" -> {
                startAlarmMode(
                    alarmId = alarmId,
                    label = label,
                    hour = hour,
                    minute = minute,
                    soundPreset = soundPreset,
                    customTrackUri = customTrackUri,
                    vibrate = vibrate,
                    volume = volume,
                    snoozeMinutes = snoozeMinutes,
                    isSnoozed = isSnoozed,
                    snoozedAt = snoozedAt,
                    snoozedDurationMinutes = snoozedDurationMinutes
                )
            }
            "DISMISS_ALARM" -> {
                dismissAlarmMode(alarmId, label, hour, minute)
            }
            "SNOOZE_ALARM" -> {
                snoozeAlarmMode(
                    alarmId = alarmId,
                    label = label,
                    hour = hour,
                    minute = minute,
                    soundPreset = soundPreset,
                    customTrackUri = customTrackUri,
                    vibrate = vibrate,
                    volume = volume,
                    snoozeMinutes = snoozeMinutes
                )
            }
            "DISMISS_SNOOZED_ALARM" -> {
                dismissSnoozedAlarmMode(alarmId, label, hour, minute)
            }
        }

        return START_NOT_STICKY
    }

    private fun startAlarmMode(
        alarmId: Int,
        label: String,
        hour: Int,
        minute: Int,
        soundPreset: String,
        customTrackUri: String,
        vibrate: Boolean,
        volume: Float,
        snoozeMinutes: Int = 5,
        isSnoozed: Boolean = false,
        snoozedAt: Long = 0L,
        snoozedDurationMinutes: Int = 0
    ) {
        // Cancel any pending snooze notification since alarm is now ringing
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(getSnoozeNotificationId(alarmId))
        } catch (_: Exception) {}

        // Acquire a FULL WakeLock to turn on the screen when the alarm fires on a locked device.
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock?.release()
        @Suppress("DEPRECATION")
        wakeLock = pm.newWakeLock(
            PowerManager.FULL_WAKE_LOCK or
            PowerManager.ACQUIRE_CAUSES_WAKEUP or
            PowerManager.ON_AFTER_RELEASE,
            "com.example:AlarmServiceWakeLock"
        ).also { it.acquire(10 * 60 * 1000L /* 10 minutes max */) }

        // Force alarm stream to maximum volume, bypassing silent/DND mode
        try {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            savedRingerMode = audioManager.ringerMode
            savedAlarmVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
            val maxAlarmVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            // Set ringer mode to NORMAL so alarm stream is audible even in silent/vibrate
            audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
            audioManager.setStreamVolume(
                AudioManager.STREAM_ALARM,
                (maxAlarmVol * volume.coerceIn(0.1f, 1.0f)).toInt().coerceAtLeast(1),
                0
            )
        } catch (e: Exception) {
            Log.w("AlarmService", "Could not adjust alarm volume: ${e.message}")
        }

        // Play custom track URI if set, otherwise fall back to synth preset
        val soundToPlay = if (customTrackUri.isNotEmpty()) customTrackUri else soundPreset
        SynthPlayer.playPreset(this, soundToPlay, loop = true, volume = volume)

        // Set the active ringing alarm state
        RingingState.startRinging(
            RingingState.ActiveAlarm(
                alarmId = alarmId,
                label = label,
                hour = hour,
                minute = minute,
                soundPreset = soundPreset,
                customTrackUri = customTrackUri,
                vibrate = vibrate,
                volume = volume,
                snoozeMinutes = snoozeMinutes,
                isSnoozed = isSnoozed,
                snoozedAt = snoozedAt,
                snoozedDurationMinutes = snoozedDurationMinutes
            )
        )

        // For ONE-OFF alarms, automatically mark as disabled immediately when ringing begins
        if (alarmId != -1) {
            serviceScope.launch {
                val alarm = repository.getAlarmById(alarmId)
                if (alarm != null && alarm.isOneOff && alarm.isEnabled) {
                    val updated = alarm.copy(isEnabled = false)
                    repository.updateAlarm(updated)
                }
            }
        }

        if (vibrate) {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vibratorManager.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            
            val pattern = longArrayOf(0, 800, 800, 800)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        }

        createNotificationChannel()

        val dismissIntent = Intent(this, AlarmService::class.java).apply {
            action = "DISMISS_ALARM"
            putExtra("ALARM_ID", alarmId)
            putExtra("ALARM_LABEL", label)
            putExtra("ALARM_HOUR", hour)
            putExtra("ALARM_MINUTE", minute)
        }
        val dismissPendingIntent = PendingIntent.getService(
            this,
            alarmId + 1000,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(this, AlarmService::class.java).apply {
            action = "SNOOZE_ALARM"
            putExtra("ALARM_ID", alarmId)
            putExtra("ALARM_LABEL", label)
            putExtra("ALARM_HOUR", hour)
            putExtra("ALARM_MINUTE", minute)
            putExtra("ALARM_SOUND", soundPreset)
            putExtra("ALARM_CUSTOM_URI", customTrackUri)
            putExtra("ALARM_VIBRATE", vibrate)
            putExtra("ALARM_VOLUME", volume)
            putExtra("ALARM_SNOOZE_MINUTES", snoozeMinutes)
        }
        val snoozePendingIntent = PendingIntent.getService(
            this,
            alarmId + 2000,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // FLAG_ACTIVITY_SINGLE_TOP + FLAG_ACTIVITY_CLEAR_TOP ensures the existing MainActivity
        // instance is reused (onNewIntent is called) rather than recreated, which would trigger
        // onDestroy and kill the audio.
        val contentIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            action = "SHOW_RINGING_SCREEN"
            putExtra("ALARM_ID", alarmId)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            alarmId + 3000,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prefs = getSharedPreferences("alarm_settings", Context.MODE_PRIVATE)
        val timeFormat = prefs.getString("time_format", "12H") ?: "12H"
        val timeStr = if (timeFormat == "24H") {
            String.format("%02d:%02d", hour, minute)
        } else {
            val dh = if (hour == 0) 12 else if (hour > 12) hour - 12 else hour
            String.format("%02d:%02d %s", dh, minute, if (hour >= 12) "PM" else "AM")
        }
        val displayLabel = label.ifEmpty { getString(R.string.ringing_default_label) }
        val notifTitle = if (isSnoozed) {
            getString(R.string.ringing_snoozed_notif_title, displayLabel)
        } else {
            "Alarm: $displayLabel"
        }

        val notifText = if (isSnoozed && snoozedAt > 0) {
            val tfPattern = if (timeFormat == "24H") "HH:mm" else "hh:mm a"
            val snoozedAtStr = SimpleDateFormat(tfPattern, Locale.getDefault()).format(Date(snoozedAt))
            getString(R.string.ringing_snoozed_notif_text, snoozedAtStr, snoozedDurationMinutes)
        } else {
            "Ringing since $timeStr"
        }

        val notification = NotificationCompat.Builder(this, "alarm_channel_v2")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(notifTitle)
            .setContentText(notifText)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setShowWhen(false)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPendingIntent)
            .setFullScreenIntent(contentPendingIntent, true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, getString(R.string.ringing_btn_dismiss), dismissPendingIntent)
            .addAction(android.R.drawable.ic_menu_send, "${getString(R.string.ringing_btn_snooze)} (${snoozeMinutes}m)", snoozePendingIntent)
            .build()

        startForeground(1001, notification)

        // Directly launch MainActivity over the lock screen so the ringing UI shows immediately
        // without the user having to tap the notification. If background launch is restricted,
        // the fullScreenIntent on the notification acts as the primary system fallback.
        try {
            val launchIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                action = "SHOW_RINGING_SCREEN"
                putExtra("ALARM_ID", alarmId)
            }
            startActivity(launchIntent)
        } catch (_: Exception) {}
    }

    private fun dismissAlarmMode(alarmId: Int, label: String, hour: Int, minute: Int) {
        stopAlarmResources()

        // Cancel any snooze notification
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(getSnoozeNotificationId(alarmId))
        } catch (_: Exception) {}

        serviceScope.launch {
            repository.insertLog(
                AlarmLog(
                    alarmId = alarmId,
                    label = label,
                    hour = hour,
                    minute = minute,
                    triggerTime = System.currentTimeMillis(),
                    action = "DISMISSED"
                )
            )

            if (alarmId != -1) {
                val alarm = repository.getAlarmById(alarmId)
                if (alarm != null) {
                    val updated = alarm.copy(
                        isEnabled = if (alarm.isOneOff) false else alarm.isEnabled,
                        lastTriggeredTime = System.currentTimeMillis(),
                        snoozeCount = 0
                    )
                    repository.updateAlarm(updated)
                }
            }
        }

        stopSelf()
    }

    private fun dismissSnoozedAlarmMode(alarmId: Int, label: String, hour: Int, minute: Int) {
        // Cancel the scheduled AlarmReceiver broadcast
        try {
            val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(applicationContext, com.example.receiver.AlarmReceiver::class.java).apply {
                action = "START_ALARM"
            }
            val snoozePendingIntent = PendingIntent.getBroadcast(
                applicationContext,
                alarmId + 5000,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(snoozePendingIntent)
        } catch (e: Exception) {
            Log.e("AlarmService", "Failed to cancel snooze AlarmManager intent", e)
        }

        // Cancel the snooze notification
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(getSnoozeNotificationId(alarmId))
        } catch (_: Exception) {}

        serviceScope.launch {
            repository.insertLog(
                AlarmLog(
                    alarmId = alarmId,
                    label = label,
                    hour = hour,
                    minute = minute,
                    triggerTime = System.currentTimeMillis(),
                    action = "DISMISSED"
                )
            )

            if (alarmId != -1) {
                val alarm = repository.getAlarmById(alarmId)
                if (alarm != null) {
                    val updated = alarm.copy(
                        isEnabled = if (alarm.isOneOff) false else alarm.isEnabled,
                        lastTriggeredTime = System.currentTimeMillis(),
                        snoozeCount = 0
                    )
                    repository.updateAlarm(updated)
                }
            }
        }

        stopSelf()
    }

    private fun snoozeAlarmMode(
        alarmId: Int,
        label: String,
        hour: Int,
        minute: Int,
        soundPreset: String,
        customTrackUri: String = "",
        vibrate: Boolean,
        volume: Float,
        snoozeMinutes: Int = 5
    ) {
        stopAlarmResources()
        val nowMs = System.currentTimeMillis()

        serviceScope.launch {
            repository.insertLog(
                AlarmLog(
                    alarmId = alarmId,
                    label = label,
                    hour = hour,
                    minute = minute,
                    triggerTime = nowMs,
                    action = "SNOOZED"
                )
            )

            val alarm = if (alarmId != -1) repository.getAlarmById(alarmId) else null
            val effectiveSnoozeMins = if (snoozeMinutes > 0) snoozeMinutes else (alarm?.snoozeMinutes ?: 5)
            val snoozeTimeMs = nowMs + effectiveSnoozeMins * 60 * 1000L

            val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(applicationContext, com.example.receiver.AlarmReceiver::class.java).apply {
                action = "START_ALARM"
                putExtra("ALARM_ID", alarmId)
                putExtra("ALARM_LABEL", label)
                putExtra("ALARM_HOUR", hour)
                putExtra("ALARM_MINUTE", minute)
                putExtra("ALARM_SOUND", soundPreset)
                putExtra("ALARM_CUSTOM_URI", customTrackUri)
                putExtra("ALARM_VIBRATE", vibrate)
                putExtra("ALARM_VOLUME", volume)
                putExtra("ALARM_SNOOZE_MINUTES", effectiveSnoozeMins)
                putExtra("ALARM_IS_SNOOZED", true)
                putExtra("ALARM_SNOOZED_AT", nowMs)
                putExtra("ALARM_SNOOZED_DURATION", effectiveSnoozeMins)
            }

            val snoozePendingIntent = PendingIntent.getBroadcast(
                applicationContext,
                alarmId + 5000,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (alarmManager.canScheduleExactAlarms()) {
                        alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            snoozeTimeMs,
                            snoozePendingIntent
                        )
                    } else {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            snoozeTimeMs,
                            snoozePendingIntent
                        )
                    }
                } else {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        snoozeTimeMs,
                        snoozePendingIntent
                    )
                }
            } catch (e: SecurityException) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    snoozeTimeMs,
                    snoozePendingIntent
                )
            }

            if (alarmId != -1) {
                val dbAlarm = repository.getAlarmById(alarmId)
                if (dbAlarm != null) {
                    repository.updateAlarm(dbAlarm.copy(snoozeCount = dbAlarm.snoozeCount + 1))
                }
            }

            // Show active snooze notification with countdown, snoozed-at time, and duration
            showSnoozeNotification(
                alarmId = alarmId,
                label = label,
                hour = hour,
                minute = minute,
                snoozedAtMs = nowMs,
                snoozeTargetMs = snoozeTimeMs,
                snoozeMinutes = effectiveSnoozeMins
            )
        }

        stopSelf()
    }

    private fun showSnoozeNotification(
        alarmId: Int,
        label: String,
        hour: Int,
        minute: Int,
        snoozedAtMs: Long,
        snoozeTargetMs: Long,
        snoozeMinutes: Int
    ) {
        createNotificationChannel()

        val prefs = getSharedPreferences("alarm_settings", Context.MODE_PRIVATE)
        val timeFormat = prefs.getString("time_format", "12H") ?: "12H"
        val tfPattern = if (timeFormat == "24H") "HH:mm" else "hh:mm a"
        val snoozedAtStr = SimpleDateFormat(tfPattern, Locale.getDefault()).format(Date(snoozedAtMs))
        val ringsAtStr = SimpleDateFormat(tfPattern, Locale.getDefault()).format(Date(snoozeTargetMs))
        val displayLabel = label.ifEmpty { getString(R.string.ringing_default_label) }

        val contentIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            alarmId + 6000,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(this, AlarmService::class.java).apply {
            action = "DISMISS_SNOOZED_ALARM"
            putExtra("ALARM_ID", alarmId)
            putExtra("ALARM_LABEL", label)
            putExtra("ALARM_HOUR", hour)
            putExtra("ALARM_MINUTE", minute)
        }
        val dismissPendingIntent = PendingIntent.getService(
            this,
            alarmId + 7000,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = getString(R.string.snooze_notif_title, displayLabel)
        val contentText = getString(R.string.snooze_notif_content, snoozedAtStr, snoozeMinutes, ringsAtStr)
        val subText = getString(R.string.snooze_notif_subtext, snoozeMinutes)
        val bigText = getString(R.string.snooze_notif_big_text, snoozedAtStr, snoozeMinutes, ringsAtStr)

        val builder = NotificationCompat.Builder(this, "alarm_channel_v2")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(contentText)
            .setSubText(subText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setWhen(snoozeTargetMs)
            .setUsesChronometer(true)
            .setShowWhen(true)
            .setOngoing(true)
            .setAutoCancel(false)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(contentPendingIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.ringing_btn_dismiss),
                dismissPendingIntent
            )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            builder.setChronometerCountDown(true)
        }

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(getSnoozeNotificationId(alarmId), builder.build())
    }

    private fun stopAlarmResources() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(1001)
        } catch (_: Exception) {}
        SynthPlayer.stop()
        RingingState.stopRinging()
        try {
            vibrator?.cancel()
        } catch (e: Exception) {
            Log.e("AlarmService", "Error stopping vibrator", e)
        }
        // Restore audio manager to original state
        try {
            if (savedAlarmVolume >= 0) {
                val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, savedAlarmVolume, 0)
                audioManager.ringerMode = savedRingerMode
                savedAlarmVolume = -1
            }
        } catch (e: Exception) {
            Log.w("AlarmService", "Could not restore audio: ${e.message}")
        }
        // Release the WakeLock now that the alarm has been handled.
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (e: Exception) {
            Log.e("AlarmService", "Error releasing WakeLock", e)
        }
        wakeLock = null
        com.example.util.WidgetTileSyncHelper.refreshTilesAndWidgets(this)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            try {
                manager.deleteNotificationChannel("alarm_channel")
            } catch (_: Exception) {}
            val channel = NotificationChannel(
                "alarm_channel_v2",
                "Alarms & Snooze",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications and full-screen alerts for scheduled alarms"
                setBypassDnd(true)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        stopAlarmResources()
        serviceJob.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
