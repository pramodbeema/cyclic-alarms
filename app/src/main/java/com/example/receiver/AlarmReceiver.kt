package com.example.receiver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AlarmRepository
import com.example.data.AlarmScheduler
import com.example.data.AppDatabase
import com.example.service.AlarmService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getIntExtra("ALARM_ID", -1)
        when (intent.action) {
            "ACTION_REMINDER" -> {
                showReminderNotification(context, intent, alarmId)
                return
            }
            "ACTION_SKIP_OCCURRENCE" -> {
                handleSkipOccurrence(context, intent, alarmId)
                return
            }
        }
        Log.d("AlarmReceiver", "Alarm received: action=${intent.action}, ID=$alarmId, session=${intent.getStringExtra("SESSION_ID")}")

        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            action = "START_ALARM"
            putExtra("SESSION_ID", intent.getStringExtra("SESSION_ID") ?: "")
            putExtra("SESSION_REQUEST_CODE", intent.getIntExtra("SESSION_REQUEST_CODE", 0))
            putExtra("ALARM_ID", alarmId)
            putExtra("ALARM_LABEL", intent.getStringExtra("ALARM_LABEL") ?: "Alarm")
            putExtra("ALARM_HOUR", intent.getIntExtra("ALARM_HOUR", 0))
            putExtra("ALARM_MINUTE", intent.getIntExtra("ALARM_MINUTE", 0))
            putExtra("ALARM_SOUND", intent.getStringExtra("ALARM_SOUND") ?: "Zen Bowl")
            putExtra("ALARM_CUSTOM_URI", intent.getStringExtra("ALARM_CUSTOM_URI") ?: "")
            putExtra("ALARM_VIBRATE", intent.getBooleanExtra("ALARM_VIBRATE", true))
            putExtra("ALARM_VOLUME", intent.getFloatExtra("ALARM_VOLUME", 0.8f))
            putExtra("ALARM_SNOOZE_MINUTES", intent.getIntExtra("ALARM_SNOOZE_MINUTES", 5))
            putExtra("ALARM_TRIGGER_TIME", intent.getLongExtra("ALARM_TRIGGER_TIME", 0L))
            putExtra("ALARM_IS_SNOOZED", intent.getBooleanExtra("ALARM_IS_SNOOZED", false))
            putExtra("ALARM_SNOOZED_AT", intent.getLongExtra("ALARM_SNOOZED_AT", 0L))
            putExtra("ALARM_SNOOZED_DURATION", intent.getIntExtra("ALARM_SNOOZED_DURATION", 0))
            putExtra("WAKEUP_ENABLED", intent.getBooleanExtra("WAKEUP_ENABLED", false))
            putExtra("WAKEUP_MAX_SNOOZES", intent.getIntExtra("WAKEUP_MAX_SNOOZES", 3))
            putExtra("WAKEUP_SNOOZE_USED", intent.getIntExtra("WAKEUP_SNOOZE_USED", 0))
            putExtra("WAKEUP_CHALLENGE_TYPE", intent.getStringExtra("WAKEUP_CHALLENGE_TYPE") ?: "QR")
            putExtra("WAKEUP_MATH_DIFFICULTY", intent.getStringExtra("WAKEUP_MATH_DIFFICULTY") ?: "MEDIUM")
            putExtra("WAKEUP_MATH_COUNT", intent.getIntExtra("WAKEUP_MATH_COUNT", 3))
            putExtra("WAKEUP_STEPS_TARGET", intent.getIntExtra("WAKEUP_STEPS_TARGET", 25))
            putExtra("WAKEUP_QR_CODE", intent.getStringExtra("WAKEUP_QR_CODE") ?: "")
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
        } catch (e: Exception) {
            Log.e("AlarmReceiver", "Failed to start AlarmService for ID $alarmId", e)
        }
    }

    private fun handleSkipOccurrence(context: Context, intent: Intent, alarmId: Int) {
        if (alarmId <= 0) return
        val notificationId = intent.getIntExtra("NOTIFICATION_ID", alarmId + 100_000)
        val occurrenceDateKey = intent.getStringExtra("OCCURRENCE_DATE_KEY")
            ?.takeIf { it.isNotBlank() }
            ?: AlarmScheduler.dateKey(System.currentTimeMillis())

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(notificationId)

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getDatabase(context.applicationContext)
                val repo = AlarmRepository(db.alarmDao(), context.applicationContext, db.alarmGroupDao())
                val alarm = repo.getAlarmById(alarmId)
                if (alarm != null) {
                    if (alarm.isOneOff) {
                        repo.updateAlarm(alarm.copy(isEnabled = false))
                    } else {
                        val todayKey = AlarmScheduler.dateKey(System.currentTimeMillis())
                        val updatedSkipped = (alarm.getSkippedDatesSet() + occurrenceDateKey)
                            .filter { it >= todayKey }
                            .sorted()
                            .joinToString(",")
                        repo.updateAlarm(alarm.copy(skippedDates = updatedSkipped))
                    }
                    Log.d("AlarmReceiver", "Skipped occurrence $occurrenceDateKey for alarm ID $alarmId")
                }
            } catch (e: Exception) {
                Log.e("AlarmReceiver", "Failed to skip occurrence for alarm ID $alarmId", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showReminderNotification(context: Context, intent: Intent, alarmId: Int) {
        val label = intent.getStringExtra("ALARM_LABEL")?.takeIf { it.isNotBlank() } ?: "Alarm"
        val hour = intent.getIntExtra("ALARM_HOUR", 0)
        val minute = intent.getIntExtra("ALARM_MINUTE", 0)
        val reminderMinutes = intent.getIntExtra("REMINDER_MINUTES", 30)
        val triggerTime = intent.getLongExtra("TRIGGER_TIME", 0L)
        val occurrenceDateKey = intent.getStringExtra("OCCURRENCE_DATE_KEY")
            ?.takeIf { it.isNotBlank() }
            ?: AlarmScheduler.dateKey(if (triggerTime > 0L) triggerTime else System.currentTimeMillis())
        val notificationId = alarmId + 100_000

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "alarm_reminder_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Alarm Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Upcoming alarm reminder notifications"
            }
            nm.createNotificationChannel(channel)
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingOpen = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val skipIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = "ACTION_SKIP_OCCURRENCE"
            putExtra("ALARM_ID", alarmId)
            putExtra("OCCURRENCE_DATE_KEY", occurrenceDateKey)
            putExtra("NOTIFICATION_ID", notificationId)
        }
        val pendingSkip = PendingIntent.getBroadcast(
            context,
            alarmId + 200_000,
            skipIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prefs = context.getSharedPreferences("alarm_settings", Context.MODE_PRIVATE)
        val timeFormat = prefs.getString("time_format", "12H") ?: "12H"
        val cal = Calendar.getInstance().apply {
            if (triggerTime > 0L) timeInMillis = triggerTime
            else {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
            }
        }
        val timePattern = if (timeFormat == "24H") "HH:mm" else "h:mm a"
        val timeText = SimpleDateFormat(timePattern, Locale.getDefault()).format(Date(cal.timeInMillis))

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Upcoming Alarm in $reminderMinutes min")
            .setContentText("$label at $timeText")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingOpen)
            .addAction(0, "Skip This Occurrence", pendingSkip)
            .build()

        nm.notify(notificationId, notification)
    }
}
