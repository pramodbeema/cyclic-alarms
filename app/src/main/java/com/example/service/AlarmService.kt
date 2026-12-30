package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.SynthPlayer
import com.example.data.AlarmLog
import com.example.data.AlarmRepository
import com.example.data.AlarmScheduler
import com.example.data.AppDatabase
import com.example.data.WakeUpSession
import com.example.data.WakeUpSessionDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object RingingState {
    data class ActiveAlarm(
        val sessionId: String,
        val requestCode: Int,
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
        val snoozedDurationMinutes: Int = 0,
        val originalTriggerTime: Long = 0L,
        // Wake-Up Assurance fields (v2.9.2)
        val wakeUpAssuranceEnabled: Boolean = false,
        val wakeUpMaxSnoozes: Int = 3,
        val snoozeUsed: Int = 0,
        val wakeUpChallengeType: String = WakeUpSession.CHALLENGE_QR,
        val wakeUpMathDifficulty: String = WakeUpSession.DIFFICULTY_MEDIUM,
        val wakeUpMathCount: Int = 3,
        val wakeUpStepsTarget: Int = 25,
        val wakeUpQrCode: String = "",
        val isChallengeActive: Boolean = false
    ) {
        val snoozesRemaining: Int
            get() = if (wakeUpAssuranceEnabled) (wakeUpMaxSnoozes - snoozeUsed).coerceAtLeast(0) else Int.MAX_VALUE

        val canSnooze: Boolean
            get() = !wakeUpAssuranceEnabled || snoozeUsed < wakeUpMaxSnoozes

        val isChallengeRequired: Boolean
            get() = wakeUpAssuranceEnabled && snoozeUsed >= wakeUpMaxSnoozes

        val effectiveChallengeType: String
            get() = when {
                wakeUpChallengeType == WakeUpSession.CHALLENGE_QR && wakeUpQrCode.isBlank() ->
                    WakeUpSession.CHALLENGE_MATH
                wakeUpChallengeType in listOf(
                    WakeUpSession.CHALLENGE_QR,
                    WakeUpSession.CHALLENGE_MATH,
                    WakeUpSession.CHALLENGE_STEPS
                ) -> wakeUpChallengeType
                else -> WakeUpSession.CHALLENGE_MATH
            }
    }

    private val stateScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val _sessions = MutableStateFlow<List<ActiveAlarm>>(emptyList())
    val sessions: StateFlow<List<ActiveAlarm>> = _sessions.asStateFlow()

    val activeAlarm: StateFlow<ActiveAlarm?> = _sessions
        .map { it.firstOrNull() }
        .stateIn(stateScope, SharingStarted.Eagerly, null)

    fun startRinging(alarm: ActiveAlarm) {
        val current = _sessions.value.toMutableList()
        val existingIdx = current.indexOfFirst { it.sessionId == alarm.sessionId }
        if (existingIdx >= 0) {
            current[existingIdx] = alarm
        } else {
            current.add(alarm)
        }
        _sessions.value = current
    }

    fun updateSession(sessionId: String, transform: (ActiveAlarm) -> ActiveAlarm) {
        val current = _sessions.value.toMutableList()
        val idx = current.indexOfFirst { it.sessionId == sessionId }
        if (idx >= 0) {
            current[idx] = transform(current[idx])
            _sessions.value = current
        }
    }

    fun stopRingingSession(sessionId: String) {
        _sessions.value = _sessions.value.filterNot { it.sessionId == sessionId }
    }

    fun stopRinging() {
        _sessions.value = emptyList()
    }
}

class AlarmService : Service() {
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)
    private lateinit var repository: AlarmRepository
    private lateinit var sessionDao: WakeUpSessionDao
    private var savedAlarmVolume: Int = -1
    private var savedRingerMode: Int = AudioManager.RINGER_MODE_NORMAL
    private var isAudioRunning: Boolean = false
    private var currentPlayingSound: String = ""

    // Concurrent independent ringing sessions keyed by sessionId
    private val activeSessions = ConcurrentHashMap<String, WakeUpSession>()

    companion object {
        private const val FOREGROUND_NOTIFICATION_ID = 1001
        private const val ALARM_CHANNEL_ID = "alarm_channel_v2"

        fun getSnoozeNotificationId(requestCode: Int): Int =
            ((requestCode and 0x0FFFFFFF) % 500_000) + 10_000

        fun dismissAlarm(
            context: Context,
            alarmId: Int,
            label: String,
            hour: Int,
            minute: Int,
            sessionId: String = "",
            challengeCompleted: Boolean = false
        ) {
            val intent = Intent(context, AlarmService::class.java).apply {
                action = "DISMISS_ALARM"
                putExtra("SESSION_ID", sessionId)
                putExtra("ALARM_ID", alarmId)
                putExtra("ALARM_LABEL", label)
                putExtra("ALARM_HOUR", hour)
                putExtra("ALARM_MINUTE", minute)
                putExtra("CHALLENGE_COMPLETED", challengeCompleted)
            }
            context.startService(intent)
        }

        fun completeChallenge(
            context: Context,
            session: RingingState.ActiveAlarm
        ) {
            dismissAlarm(
                context = context,
                alarmId = session.alarmId,
                label = session.label,
                hour = session.hour,
                minute = session.minute,
                sessionId = session.sessionId,
                challengeCompleted = true
            )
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
            customTrackUri: String = "",
            sessionId: String = ""
        ) {
            val intent = Intent(context, AlarmService::class.java).apply {
                action = "SNOOZE_ALARM"
                putExtra("SESSION_ID", sessionId)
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

        fun dismissSnoozedAlarm(
            context: Context,
            alarmId: Int,
            label: String,
            hour: Int,
            minute: Int,
            sessionId: String = "",
            requestCode: Int = 0
        ) {
            val intent = Intent(context, AlarmService::class.java).apply {
                action = "DISMISS_SNOOZED_ALARM"
                putExtra("SESSION_ID", sessionId)
                putExtra("SESSION_REQUEST_CODE", requestCode)
                putExtra("ALARM_ID", alarmId)
                putExtra("ALARM_LABEL", label)
                putExtra("ALARM_HOUR", hour)
                putExtra("ALARM_MINUTE", minute)
            }
            context.startService(intent)
        }

        fun restoreSnoozeNotification(context: Context, session: WakeUpSession) {
            ensureNotificationChannel(context)
            postSnoozeNotification(context, session)
        }

        private fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                try {
                    manager.deleteNotificationChannel("alarm_channel")
                } catch (_: Exception) {}
                val channel = NotificationChannel(
                    ALARM_CHANNEL_ID,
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

        private fun postSnoozeNotification(context: Context, session: WakeUpSession) {
            val prefs = context.getSharedPreferences("alarm_settings", Context.MODE_PRIVATE)
            val timeFormat = prefs.getString("time_format", "12H") ?: "12H"
            val tfPattern = if (timeFormat == "24H") "HH:mm" else "hh:mm a"
            val snoozedAtStr = SimpleDateFormat(tfPattern, Locale.getDefault()).format(Date(session.snoozedAt))
            val ringsAtStr = SimpleDateFormat(tfPattern, Locale.getDefault()).format(Date(session.nextRingAt))
            val displayLabel = session.label.ifEmpty { context.getString(R.string.ringing_default_label) }

            val contentIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                session.requestCode + 1_000_000,
                contentIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val title = context.getString(R.string.snooze_notif_title, displayLabel)
            val remainingSuffix = if (session.wakeUpAssuranceEnabled) {
                " • ${session.snoozesRemaining} snooze(s) left"
            } else ""
            val contentText = context.getString(
                R.string.snooze_notif_content,
                snoozedAtStr,
                session.snoozeIntervalMinutes,
                ringsAtStr
            ) + remainingSuffix
            val subText = context.getString(R.string.snooze_notif_subtext, session.snoozeIntervalMinutes)
            val bigText = context.getString(
                R.string.snooze_notif_big_text,
                snoozedAtStr,
                session.snoozeIntervalMinutes,
                ringsAtStr
            ) + remainingSuffix

            val builder = NotificationCompat.Builder(context, ALARM_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(title)
                .setContentText(contentText)
                .setSubText(subText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
                .setWhen(session.nextRingAt)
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

            // Only show plain Dismiss on snooze notification when Wake-Up Assurance is disabled
            if (!session.wakeUpAssuranceEnabled) {
                val dismissIntent = Intent(context, AlarmService::class.java).apply {
                    action = "DISMISS_SNOOZED_ALARM"
                    putExtra("SESSION_ID", session.sessionId)
                    putExtra("SESSION_REQUEST_CODE", session.requestCode)
                    putExtra("ALARM_ID", session.alarmId)
                    putExtra("ALARM_LABEL", session.label)
                    putExtra("ALARM_HOUR", session.hour)
                    putExtra("ALARM_MINUTE", session.minute)
                }
                val dismissPendingIntent = PendingIntent.getService(
                    context,
                    session.requestCode + 2_000_000,
                    dismissIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    context.getString(R.string.ringing_btn_dismiss),
                    dismissPendingIntent
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                builder.setChronometerCountDown(true)
            }

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.notify(getSnoozeNotificationId(session.requestCode), builder.build())
        }
    }

    override fun onCreate() {
        super.onCreate()
        val database = AppDatabase.getDatabase(this)
        repository = AlarmRepository(database.alarmDao(), this, database.alarmGroupDao())
        sessionDao = database.wakeUpSessionDao()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val incomingSessionId = intent?.getStringExtra("SESSION_ID").orEmpty()
        val incomingRequestCode = intent?.getIntExtra("SESSION_REQUEST_CODE", 0) ?: 0
        val alarmId = intent?.getIntExtra("ALARM_ID", -1) ?: -1
        val label = intent?.getStringExtra("ALARM_LABEL") ?: "Alarm"
        val hour = intent?.getIntExtra("ALARM_HOUR", 0) ?: 0
        val minute = intent?.getIntExtra("ALARM_MINUTE", 0) ?: 0
        val soundPreset = intent?.getStringExtra("ALARM_SOUND") ?: "Zen Bowl"
        val customTrackUri = intent?.getStringExtra("ALARM_CUSTOM_URI") ?: ""
        val vibrate = intent?.getBooleanExtra("ALARM_VIBRATE", true) ?: true
        val volume = intent?.getFloatExtra("ALARM_VOLUME", 0.8f) ?: 0.8f
        val snoozeMinutes = intent?.getIntExtra("ALARM_SNOOZE_MINUTES", 5) ?: 5
        val triggerTime = intent?.getLongExtra("ALARM_TRIGGER_TIME", 0L) ?: 0L
        val isSnoozed = intent?.getBooleanExtra("ALARM_IS_SNOOZED", false) ?: false
        val snoozedAt = intent?.getLongExtra("ALARM_SNOOZED_AT", 0L) ?: 0L
        val snoozedDurationMinutes = intent?.getIntExtra("ALARM_SNOOZED_DURATION", 0) ?: 0
        val challengeCompleted = intent?.getBooleanExtra("CHALLENGE_COMPLETED", false) ?: false

        when (action) {
            "START_ALARM" -> {
                val now = System.currentTimeMillis()
                val resolvedTrigger = if (triggerTime > 0L) triggerTime else now
                val sessionId = incomingSessionId.ifBlank {
                    "alarm_${alarmId}_${resolvedTrigger}"
                }
                val requestCode = if (incomingRequestCode > 0) {
                    incomingRequestCode
                } else {
                    AlarmScheduler.allocateSessionRequestCode(this)
                }

                val session = WakeUpSession(
                    sessionId = sessionId,
                    alarmId = alarmId,
                    requestCode = requestCode,
                    label = label,
                    hour = hour,
                    minute = minute,
                    soundPreset = soundPreset,
                    customTrackUri = customTrackUri,
                    vibrate = vibrate,
                    volume = volume,
                    snoozeIntervalMinutes = snoozeMinutes.coerceIn(1, 180),
                    originalTriggerTime = resolvedTrigger,
                    state = WakeUpSession.STATE_RINGING,
                    snoozeUsed = intent?.getIntExtra("WAKEUP_SNOOZE_USED", 0) ?: 0,
                    snoozedAt = snoozedAt,
                    nextRingAt = 0L,
                    wakeUpAssuranceEnabled = intent?.getBooleanExtra("WAKEUP_ENABLED", false) ?: false,
                    wakeUpMaxSnoozes = (intent?.getIntExtra("WAKEUP_MAX_SNOOZES", 3) ?: 3).coerceIn(0, 10),
                    wakeUpChallengeType = intent?.getStringExtra("WAKEUP_CHALLENGE_TYPE") ?: WakeUpSession.CHALLENGE_QR,
                    wakeUpMathDifficulty = intent?.getStringExtra("WAKEUP_MATH_DIFFICULTY") ?: WakeUpSession.DIFFICULTY_MEDIUM,
                    wakeUpMathCount = (intent?.getIntExtra("WAKEUP_MATH_COUNT", 3) ?: 3).coerceIn(1, 5),
                    wakeUpStepsTarget = (intent?.getIntExtra("WAKEUP_STEPS_TARGET", 25) ?: 25).coerceIn(10, 200),
                    wakeUpQrCode = intent?.getStringExtra("WAKEUP_QR_CODE") ?: "",
                    updatedAt = now
                )
                startAlarmMode(session, isSnoozed, snoozedDurationMinutes)
            }
            "DISMISS_ALARM" -> {
                dismissAlarmMode(incomingSessionId, alarmId, label, hour, minute, challengeCompleted)
            }
            "SNOOZE_ALARM" -> {
                snoozeAlarmMode(incomingSessionId, alarmId, label, hour, minute, snoozeMinutes)
            }
            "DISMISS_SNOOZED_ALARM" -> {
                dismissSnoozedAlarmMode(incomingSessionId, incomingRequestCode, alarmId, label, hour, minute)
            }
        }

        return START_NOT_STICKY
    }

    private fun startAlarmMode(
        session: WakeUpSession,
        isSnoozed: Boolean,
        snoozedDurationMinutes: Int
    ) {
        // Cancel this session's pending snooze notification if it just woke back up
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(getSnoozeNotificationId(session.requestCode))
        } catch (_: Exception) {}

        // Use existing session state if already persisted (e.g. process restart or snooze re-ring)
        val initialState = if (session.isChallengeRequired) {
            WakeUpSession.STATE_CHALLENGE_ACTIVE
        } else {
            WakeUpSession.STATE_RINGING
        }
        val effectiveSession = session.copy(state = initialState, updatedAt = System.currentTimeMillis())

        activeSessions[effectiveSession.sessionId] = effectiveSession

        // Ensure audio, vibration, and WakeLock are running (without interrupting an already-playing overlapping alarm)
        ensureAudioAndWakeLock(effectiveSession)

        // Publish to RingingState (adds/updates by sessionId without overwriting other concurrent sessions!)
        RingingState.startRinging(effectiveSession.toActiveAlarm(isSnoozed, snoozedDurationMinutes))

        // Persist session in Room & handle one-off alarm disabling on the originating alarm row
        serviceScope.launch {
            val persisted = sessionDao.getSessionById(effectiveSession.sessionId)
            val mergedSession = if (persisted != null && persisted.state != WakeUpSession.STATE_COMPLETED) {
                val mergedSnoozeUsed = maxOf(persisted.snoozeUsed, effectiveSession.snoozeUsed)
                val merged = effectiveSession.copy(
                    snoozeUsed = mergedSnoozeUsed,
                    requestCode = persisted.requestCode,
                    state = if (effectiveSession.wakeUpAssuranceEnabled && mergedSnoozeUsed >= effectiveSession.wakeUpMaxSnoozes) {
                        WakeUpSession.STATE_CHALLENGE_ACTIVE
                    } else {
                        WakeUpSession.STATE_RINGING
                    }
                )
                activeSessions[merged.sessionId] = merged
                RingingState.startRinging(merged.toActiveAlarm(isSnoozed || mergedSnoozeUsed > 0, snoozedDurationMinutes))
                merged
            } else {
                effectiveSession
            }
            sessionDao.upsert(mergedSession)

            // For ONE-OFF alarms, auto-disable the scheduled Alarm row when its first ring begins
            if (mergedSession.alarmId != -1 && mergedSession.snoozeUsed == 0) {
                val alarm = repository.getAlarmById(mergedSession.alarmId)
                if (alarm != null && alarm.isOneOff && alarm.isEnabled) {
                    repository.updateAlarm(alarm.copy(isEnabled = false))
                }
            }
        }

        // Update foreground notification immediately (required within 5s of startForegroundService)
        updateForegroundNotification()

        // Directly launch MainActivity over lock screen (fullScreenIntent is system fallback)
        try {
            val launchIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                action = "SHOW_RINGING_SCREEN"
                putExtra("ALARM_ID", effectiveSession.alarmId)
                putExtra("SESSION_ID", effectiveSession.sessionId)
            }
            startActivity(launchIntent)
        } catch (_: Exception) {}
    }

    private fun ensureAudioAndWakeLock(session: WakeUpSession) {
        if (wakeLock?.isHeld != true) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            @Suppress("DEPRECATION")
            wakeLock = pm.newWakeLock(
                PowerManager.FULL_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "com.example:AlarmServiceWakeLock"
            ).also { it.acquire(15 * 60 * 1000L /* 15 minutes max */) }
        }

        if (!isAudioRunning) {
            try {
                val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                savedRingerMode = audioManager.ringerMode
                savedAlarmVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
                val maxAlarmVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
                audioManager.setStreamVolume(
                    AudioManager.STREAM_ALARM,
                    (maxAlarmVol * session.volume.coerceIn(0.1f, 1.0f)).toInt().coerceAtLeast(1),
                    0
                )
            } catch (e: Exception) {
                Log.w("AlarmService", "Could not adjust alarm volume: ${e.message}")
            }

            val soundToPlay = session.customTrackUri.ifEmpty { session.soundPreset }
            SynthPlayer.playPreset(this, soundToPlay, loop = true, volume = session.volume)
            currentPlayingSound = soundToPlay
            isAudioRunning = true
        }

        if (session.vibrate && vibrator == null) {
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
    }

    private fun updateForegroundNotification() {
        ensureNotificationChannel(this)
        val sessions = activeSessions.values.sortedBy { it.originalTriggerTime }
        val primary = sessions.firstOrNull() ?: return

        val prefs = getSharedPreferences("alarm_settings", Context.MODE_PRIVATE)
        val timeFormat = prefs.getString("time_format", "12H") ?: "12H"
        val timeStr = if (timeFormat == "24H") {
            String.format("%02d:%02d", primary.hour, primary.minute)
        } else {
            val dh = if (primary.hour == 0) 12 else if (primary.hour > 12) primary.hour - 12 else primary.hour
            String.format("%02d:%02d %s", dh, primary.minute, if (primary.hour >= 12) "PM" else "AM")
        }
        val displayLabel = primary.label.ifEmpty { getString(R.string.ringing_default_label) }

        val notifTitle = when {
            sessions.size > 1 -> "${sessions.size} alarms ringing ($displayLabel +${sessions.size - 1})"
            primary.snoozeUsed > 0 -> getString(R.string.ringing_snoozed_notif_title, displayLabel)
            else -> "Alarm: $displayLabel"
        }
        val notifText = when {
            primary.isChallengeRequired -> "Complete wake-up challenge to finish"
            primary.wakeUpAssuranceEnabled -> "${primary.snoozesRemaining} snooze(s) left • $timeStr"
            primary.snoozeUsed > 0 && primary.snoozedAt > 0L -> {
                val tfPattern = if (timeFormat == "24H") "HH:mm" else "hh:mm a"
                val snoozedAtStr = SimpleDateFormat(tfPattern, Locale.getDefault()).format(Date(primary.snoozedAt))
                getString(R.string.ringing_snoozed_notif_text, snoozedAtStr, primary.snoozeIntervalMinutes)
            }
            else -> "Ringing since $timeStr"
        }

        val contentIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            action = "SHOW_RINGING_SCREEN"
            putExtra("ALARM_ID", primary.alarmId)
            putExtra("SESSION_ID", primary.sessionId)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            FOREGROUND_NOTIFICATION_ID + 3000,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, ALARM_CHANNEL_ID)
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

        if (primary.isChallengeRequired) {
            builder.addAction(
                android.R.drawable.ic_menu_view,
                getString(R.string.wakeup_complete_challenge_action),
                contentPendingIntent
            )
        } else {
            if (!primary.wakeUpAssuranceEnabled) {
                val dismissIntent = Intent(this, AlarmService::class.java).apply {
                    action = "DISMISS_ALARM"
                    putExtra("SESSION_ID", primary.sessionId)
                    putExtra("ALARM_ID", primary.alarmId)
                    putExtra("ALARM_LABEL", primary.label)
                    putExtra("ALARM_HOUR", primary.hour)
                    putExtra("ALARM_MINUTE", primary.minute)
                }
                val dismissPendingIntent = PendingIntent.getService(
                    this,
                    primary.requestCode + 3_000_000,
                    dismissIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    getString(R.string.ringing_btn_dismiss),
                    dismissPendingIntent
                )
            } else {
                builder.addAction(
                    android.R.drawable.ic_menu_view,
                    getString(R.string.wakeup_complete_challenge_action),
                    contentPendingIntent
                )
            }

            if (primary.canSnooze) {
                val snoozeIntent = Intent(this, AlarmService::class.java).apply {
                    action = "SNOOZE_ALARM"
                    putExtra("SESSION_ID", primary.sessionId)
                    putExtra("ALARM_ID", primary.alarmId)
                    putExtra("ALARM_LABEL", primary.label)
                    putExtra("ALARM_HOUR", primary.hour)
                    putExtra("ALARM_MINUTE", primary.minute)
                    putExtra("ALARM_SNOOZE_MINUTES", primary.snoozeIntervalMinutes)
                }
                val snoozePendingIntent = PendingIntent.getService(
                    this,
                    primary.requestCode + 4_000_000,
                    snoozeIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(
                    android.R.drawable.ic_menu_send,
                    "${getString(R.string.ringing_btn_snooze)} (${primary.snoozeIntervalMinutes}m)",
                    snoozePendingIntent
                )
            }
        }

        startForeground(FOREGROUND_NOTIFICATION_ID, builder.build())
    }

    private fun resolveActiveSession(sessionId: String, alarmId: Int): WakeUpSession? {
        if (sessionId.isNotBlank()) {
            activeSessions[sessionId]?.let { return it }
        }
        if (alarmId != -1) {
            activeSessions.values.firstOrNull { it.alarmId == alarmId }?.let { return it }
        }
        return activeSessions.values.firstOrNull()
    }

    private fun dismissAlarmMode(
        sessionId: String,
        alarmId: Int,
        label: String,
        hour: Int,
        minute: Int,
        challengeCompleted: Boolean
    ) {
        val target = resolveActiveSession(sessionId, alarmId)

        // Enforce Wake-Up Assurance: cannot dismiss a challenge-required session without completing the challenge
        if (target != null && target.wakeUpAssuranceEnabled && !challengeCompleted) {
            Log.w("AlarmService", "Blocked dismiss for Wake-Up Assurance session ${target.sessionId} — challenge required.")
            RingingState.updateSession(target.sessionId) { it.copy(isChallengeActive = true) }
            updateForegroundNotification()
            return
        }

        val resolvedSessionId = target?.sessionId ?: sessionId
        val resolvedAlarmId = target?.alarmId ?: alarmId
        val resolvedLabel = target?.label ?: label
        val resolvedHour = target?.hour ?: hour
        val resolvedMinute = target?.minute ?: minute

        if (resolvedSessionId.isNotBlank()) {
            activeSessions.remove(resolvedSessionId)
            RingingState.stopRingingSession(resolvedSessionId)
            target?.let {
                try {
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.cancel(getSnoozeNotificationId(it.requestCode))
                } catch (_: Exception) {}
                AlarmScheduler.cancelSessionSnooze(applicationContext, it.requestCode)
            }
        } else {
            activeSessions.clear()
            RingingState.stopRinging()
        }

        serviceScope.launch {
            repository.insertLog(
                AlarmLog(
                    alarmId = resolvedAlarmId,
                    label = resolvedLabel,
                    hour = resolvedHour,
                    minute = resolvedMinute,
                    triggerTime = System.currentTimeMillis(),
                    action = if (challengeCompleted) "WAKE_UP_VERIFIED" else "DISMISSED"
                )
            )
            if (resolvedSessionId.isNotBlank()) {
                sessionDao.deleteById(resolvedSessionId)
            }
            if (resolvedAlarmId != -1) {
                val alarm = repository.getAlarmById(resolvedAlarmId)
                if (alarm != null) {
                    repository.updateAlarm(
                        alarm.copy(
                            isEnabled = if (alarm.isOneOff) false else alarm.isEnabled,
                            lastTriggeredTime = System.currentTimeMillis(),
                            snoozeCount = 0
                        )
                    )
                }
            }
        }

        handleRemainingSessionsOrStop()
    }

    private fun dismissSnoozedAlarmMode(
        sessionId: String,
        requestCode: Int,
        alarmId: Int,
        label: String,
        hour: Int,
        minute: Int
    ) {
        if (requestCode > 0) {
            AlarmScheduler.cancelSessionSnooze(applicationContext, requestCode)
            try {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(getSnoozeNotificationId(requestCode))
            } catch (_: Exception) {}
        }

        serviceScope.launch {
            if (sessionId.isNotBlank()) {
                val stored = sessionDao.getSessionById(sessionId)
                if (stored != null && stored.wakeUpAssuranceEnabled) {
                    // Do not allow bypassing Wake-Up Assurance from snooze notification
                    return@launch
                }
                stored?.let {
                    AlarmScheduler.cancelSessionSnooze(applicationContext, it.requestCode)
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.cancel(getSnoozeNotificationId(it.requestCode))
                }
                sessionDao.deleteById(sessionId)
            }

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
                    repository.updateAlarm(
                        alarm.copy(
                            isEnabled = if (alarm.isOneOff) false else alarm.isEnabled,
                            lastTriggeredTime = System.currentTimeMillis(),
                            snoozeCount = 0
                        )
                    )
                }
            }
        }

        if (activeSessions.isEmpty()) {
            stopSelf()
        }
    }

    private fun snoozeAlarmMode(
        sessionId: String,
        alarmId: Int,
        label: String,
        hour: Int,
        minute: Int,
        requestedSnoozeMinutes: Int
    ) {
        val target = resolveActiveSession(sessionId, alarmId) ?: run {
            handleRemainingSessionsOrStop()
            return
        }

        // Strict Wake-Up Assurance snooze cap enforcement
        if (!target.canSnooze) {
            Log.w("AlarmService", "Snooze cap reached for session ${target.sessionId} (${target.snoozeUsed}/${target.wakeUpMaxSnoozes})")
            val locked = target.copy(state = WakeUpSession.STATE_CHALLENGE_ACTIVE)
            activeSessions[locked.sessionId] = locked
            RingingState.updateSession(locked.sessionId) { it.copy(isChallengeActive = true) }
            serviceScope.launch { sessionDao.upsert(locked) }
            updateForegroundNotification()
            return
        }

        val nowMs = System.currentTimeMillis()
        // For Wake-Up Assurance alarms, lock to the configured interval so sleepy user can't extend arbitrarily
        val effectiveSnoozeMins = if (target.wakeUpAssuranceEnabled) {
            target.snoozeIntervalMinutes.coerceIn(1, 180)
        } else {
            requestedSnoozeMinutes.coerceIn(1, 180)
        }
        val snoozeTimeMs = nowMs + effectiveSnoozeMins * 60_000L

        val updatedSession = target.copy(
            state = WakeUpSession.STATE_SNOOZED,
            snoozeUsed = target.snoozeUsed + 1,
            snoozeIntervalMinutes = effectiveSnoozeMins,
            snoozedAt = nowMs,
            nextRingAt = snoozeTimeMs,
            updatedAt = nowMs
        )

        // Remove from currently ringing map (it is now snoozed independently)
        activeSessions.remove(target.sessionId)
        RingingState.stopRingingSession(target.sessionId)

        // Schedule next ring strictly within this same session using its unique requestCode
        AlarmScheduler.scheduleSessionSnooze(applicationContext, updatedSession)
        postSnoozeNotification(applicationContext, updatedSession)

        serviceScope.launch {
            sessionDao.upsert(updatedSession)
            repository.insertLog(
                AlarmLog(
                    alarmId = updatedSession.alarmId,
                    label = updatedSession.label,
                    hour = updatedSession.hour,
                    minute = updatedSession.minute,
                    triggerTime = nowMs,
                    action = "SNOOZED"
                )
            )
            if (updatedSession.alarmId != -1) {
                val dbAlarm = repository.getAlarmById(updatedSession.alarmId)
                if (dbAlarm != null) {
                    repository.updateAlarm(dbAlarm.copy(snoozeCount = updatedSession.snoozeUsed))
                }
            }
        }

        handleRemainingSessionsOrStop()
    }

    private fun handleRemainingSessionsOrStop() {
        if (activeSessions.isEmpty()) {
            stopAlarmResources()
            stopSelf()
        } else {
            // Keep audio/vibration alive for remaining concurrent overlapping alarms!
            updateForegroundNotification()
        }
        com.example.util.WidgetTileSyncHelper.refreshTilesAndWidgets(this)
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
            nm.cancel(FOREGROUND_NOTIFICATION_ID)
        } catch (_: Exception) {}
        SynthPlayer.stop()
        isAudioRunning = false
        currentPlayingSound = ""
        try {
            vibrator?.cancel()
        } catch (e: Exception) {
            Log.e("AlarmService", "Error stopping vibrator", e)
        }
        vibrator = null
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

    private fun WakeUpSession.toActiveAlarm(isSnoozed: Boolean, snoozedDurationMinutes: Int): RingingState.ActiveAlarm {
        return RingingState.ActiveAlarm(
            sessionId = sessionId,
            requestCode = requestCode,
            alarmId = alarmId,
            label = label,
            hour = hour,
            minute = minute,
            soundPreset = soundPreset,
            customTrackUri = customTrackUri,
            vibrate = vibrate,
            volume = volume,
            snoozeMinutes = snoozeIntervalMinutes,
            isSnoozed = isSnoozed || snoozeUsed > 0,
            snoozedAt = snoozedAt,
            snoozedDurationMinutes = if (snoozedDurationMinutes > 0) snoozedDurationMinutes else snoozeIntervalMinutes,
            originalTriggerTime = originalTriggerTime,
            wakeUpAssuranceEnabled = wakeUpAssuranceEnabled,
            wakeUpMaxSnoozes = wakeUpMaxSnoozes,
            snoozeUsed = snoozeUsed,
            wakeUpChallengeType = wakeUpChallengeType,
            wakeUpMathDifficulty = wakeUpMathDifficulty,
            wakeUpMathCount = wakeUpMathCount,
            wakeUpStepsTarget = wakeUpStepsTarget,
            wakeUpQrCode = wakeUpQrCode,
            isChallengeActive = state == WakeUpSession.STATE_CHALLENGE_ACTIVE
        )
    }

    override fun onDestroy() {
        stopAlarmResources()
        activeSessions.clear()
        RingingState.stopRinging()
        serviceJob.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
