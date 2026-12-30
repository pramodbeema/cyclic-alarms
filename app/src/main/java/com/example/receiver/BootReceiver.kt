package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.data.AlarmScheduler
import com.example.data.AppDatabase
import com.example.data.WakeUpSession
import com.example.service.AlarmService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        Log.d("BootReceiver", "Device rebooted. Rescheduling all enabled alarms and restoring wake-up sessions.")

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val database = AppDatabase.getDatabase(appContext)
        val scheduler = AlarmScheduler(appContext)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                // 1. Reschedule all enabled alarms
                val alarms = database.alarmDao().getAllAlarms().first()
                for (alarm in alarms) {
                    if (alarm.isEnabled) {
                        scheduler.schedule(alarm)
                    }
                }

                // 2. Restore any incomplete wake-up sessions (snoozed, ringing, or challenge-active)
                val now = System.currentTimeMillis()
                val sessions = database.wakeUpSessionDao().getActiveSessions()
                for (session in sessions) {
                    when (session.state) {
                        WakeUpSession.STATE_SNOOZED -> {
                            if (session.nextRingAt > now + 2_000L) {
                                AlarmScheduler.scheduleSessionSnooze(appContext, session)
                                AlarmService.restoreSnoozeNotification(appContext, session)
                            } else {
                                triggerSessionNow(appContext, session)
                            }
                        }
                        WakeUpSession.STATE_RINGING,
                        WakeUpSession.STATE_CHALLENGE_ACTIVE -> {
                            triggerSessionNow(appContext, session)
                        }
                    }
                }

                com.example.util.WidgetTileSyncHelper.refreshTilesAndWidgets(appContext)
                Log.d("BootReceiver", "Rescheduled alarms and restored ${sessions.size} wake-up session(s) after boot.")
            } catch (e: Exception) {
                Log.e("BootReceiver", "Error rescheduling alarms/sessions on boot", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun triggerSessionNow(context: Context, session: WakeUpSession) {
        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            action = "START_ALARM"
            putExtra("SESSION_ID", session.sessionId)
            putExtra("SESSION_REQUEST_CODE", session.requestCode)
            putExtra("ALARM_ID", session.alarmId)
            putExtra("ALARM_LABEL", session.label)
            putExtra("ALARM_HOUR", session.hour)
            putExtra("ALARM_MINUTE", session.minute)
            putExtra("ALARM_SOUND", session.soundPreset)
            putExtra("ALARM_CUSTOM_URI", session.customTrackUri)
            putExtra("ALARM_VIBRATE", session.vibrate)
            putExtra("ALARM_VOLUME", session.volume)
            putExtra("ALARM_SNOOZE_MINUTES", session.snoozeIntervalMinutes)
            putExtra("ALARM_TRIGGER_TIME", session.originalTriggerTime)
            putExtra("ALARM_IS_SNOOZED", session.snoozeUsed > 0)
            putExtra("ALARM_SNOOZED_AT", session.snoozedAt)
            putExtra("ALARM_SNOOZED_DURATION", session.snoozeIntervalMinutes)
            putExtra("WAKEUP_ENABLED", session.wakeUpAssuranceEnabled)
            putExtra("WAKEUP_MAX_SNOOZES", session.wakeUpMaxSnoozes)
            putExtra("WAKEUP_SNOOZE_USED", session.snoozeUsed)
            putExtra("WAKEUP_CHALLENGE_TYPE", session.wakeUpChallengeType)
            putExtra("WAKEUP_MATH_DIFFICULTY", session.wakeUpMathDifficulty)
            putExtra("WAKEUP_MATH_COUNT", session.wakeUpMathCount)
            putExtra("WAKEUP_STEPS_TARGET", session.wakeUpStepsTarget)
            putExtra("WAKEUP_QR_CODE", session.wakeUpQrCode)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
        } catch (e: Exception) {
            Log.e("BootReceiver", "Failed to resume wake-up session ${session.sessionId}", e)
        }
    }
}
