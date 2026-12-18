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
import com.example.service.AlarmService
import java.util.Locale

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getIntExtra("ALARM_ID", -1)
        if (intent.action == "ACTION_REMINDER") {
            showReminderNotification(context, intent, alarmId)
            return
        }
        Log.d("AlarmReceiver", "Alarm received: ID = $alarmId")

        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            action = "START_ALARM"
            putExtra("ALARM_ID", alarmId)
            putExtra("ALARM_LABEL", intent.getStringExtra("ALARM_LABEL") ?: "Alarm")
            putExtra("ALARM_HOUR", intent.getIntExtra("ALARM_HOUR", 0))
            putExtra("ALARM_MINUTE", intent.getIntExtra("ALARM_MINUTE", 0))
            putExtra("ALARM_SOUND", intent.getStringExtra("ALARM_SOUND") ?: "Zen Bowl")
            putExtra("ALARM_CUSTOM_URI", intent.getStringExtra("ALARM_CUSTOM_URI") ?: "")
            putExtra("ALARM_VIBRATE", intent.getBooleanExtra("ALARM_VIBRATE", true))
            putExtra("ALARM_VOLUME", intent.getFloatExtra("ALARM_VOLUME", 0.8f))
            putExtra("ALARM_SNOOZE_MINUTES", intent.getIntExtra("ALARM_SNOOZE_MINUTES", 5))
            putExtra("ALARM_IS_SNOOZED", intent.getBooleanExtra("ALARM_IS_SNOOZED", false))
            putExtra("ALARM_SNOOZED_AT", intent.getLongExtra("ALARM_SNOOZED_AT", 0L))
            putExtra("ALARM_SNOOZED_DURATION", intent.getIntExtra("ALARM_SNOOZED_DURATION", 0))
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

    private fun showReminderNotification(context: Context, intent: Intent, alarmId: Int) {
        val label = intent.getStringExtra("ALARM_LABEL")?.takeIf { it.isNotBlank() } ?: "Alarm"
        val hour = intent.getIntExtra("ALARM_HOUR", 0)
        val minute = intent.getIntExtra("ALARM_MINUTE", 0)
        val reminderMinutes = intent.getIntExtra("REMINDER_MINUTES", 30)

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
            alarmId + 100_000,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val timeText = String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Upcoming Alarm in $reminderMinutes min")
            .setContentText("$label at $timeText")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingOpen)
            .build()

        nm.notify(alarmId + 100_000, notification)
    }
}
