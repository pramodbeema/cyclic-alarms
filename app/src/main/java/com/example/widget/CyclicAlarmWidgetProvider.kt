package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.AlarmScheduler
import com.example.data.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CyclicAlarmWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_MANUAL_REFRESH = "com.example.widget.ACTION_MANUAL_REFRESH"

        internal suspend fun buildRemoteViews(
            context: Context,
            appWidgetManager: AppWidgetManager? = null,
            appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
            overrideOptions: Bundle? = null
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_cyclic_alarm)

            val opts = overrideOptions ?: if (appWidgetManager != null && appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                try { appWidgetManager.getAppWidgetOptions(appWidgetId) } catch (_: Exception) { null }
            } else null
            val minW = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
            val minH = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0
            val w = if (minW > 0) minW else 250
            val h = if (minH > 0) minH else 72
            val (timeSp, subSp, hdrSp) = when {
                w >= 280 && h >= 120 -> Triple(24f, 13f, 11f)
                w >= 200 && h >= 76 -> Triple(19f, 11.5f, 10f)
                else -> Triple(16f, 10f, 9f)
            }
            views.setTextViewTextSize(R.id.widget_alarm_time, TypedValue.COMPLEX_UNIT_SP, timeSp)
            views.setTextViewTextSize(R.id.widget_alarm_subtitle, TypedValue.COMPLEX_UNIT_SP, subSp)
            views.setTextViewTextSize(R.id.widget_header_label, TypedValue.COMPLEX_UNIT_SP, hdrSp)

            val prefs = context.getSharedPreferences("alarm_settings", Context.MODE_PRIVATE)
            val timeFormat = prefs.getString("time_format", "12H") ?: "12H"

            val alarms = try {
                AppDatabase.getDatabase(context).alarmDao().getAllAlarms().first()
            } catch (_: Exception) {
                emptyList()
            }

            val enabled = alarms.filter { it.isEnabled }
            val now = System.currentTimeMillis()
            val nextPair = enabled
                .map { it to AlarmScheduler.calculateNextTriggerTime(it) }
                .filter { it.second > 0L }
                .minByOrNull { it.second }

            if (nextPair != null) {
                val (alarm, triggerMs) = nextPair
                val timePattern = if (timeFormat == "24H") "E, HH:mm" else "E, hh:mm a"
                val timeText = SimpleDateFormat(timePattern, Locale.getDefault()).format(Date(triggerMs))
                val diff = (triggerMs - now).coerceAtLeast(0L)
                val hours = diff / 3_600_000L
                val mins = (diff / 60_000L) % 60L
                val countdownStr = "${hours}h ${mins}m"
                val labelStr = alarm.label.ifBlank { context.getString(R.string.ringing_default_label) }

                views.setTextViewText(R.id.widget_alarm_time, timeText)
                views.setTextViewText(R.id.widget_alarm_subtitle, "$labelStr • $countdownStr")
            } else {
                views.setTextViewText(R.id.widget_alarm_time, context.getString(R.string.no_active_alarms))
                views.setTextViewText(R.id.widget_alarm_subtitle, context.getString(R.string.widget_tap_to_manage))
            }

            // Click actions -> launch specific tabs cleanly
            views.setOnClickPendingIntent(R.id.widget_alarm_area, createTabPendingIntent(context, 0, 7100))
            views.setOnClickPendingIntent(R.id.widget_btn_timer, createTabPendingIntent(context, 1, 7101))
            views.setOnClickPendingIntent(R.id.widget_btn_stopwatch, createTabPendingIntent(context, 2, 7102))

            // Manual refresh action
            val refreshIntent = Intent(context, CyclicAlarmWidgetProvider::class.java).apply {
                action = ACTION_MANUAL_REFRESH
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                7103,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_refresh, refreshPi)

            return views
        }

        private fun createTabPendingIntent(context: Context, tabIndex: Int, reqCode: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                action = "WIDGET_NAVIGATE_TAB_$tabIndex"
                putExtra("NAVIGATE_TO_TAB", tabIndex)
            }
            return PendingIntent.getActivity(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                for (appWidgetId in appWidgetIds) {
                    val views = buildRemoteViews(context, appWidgetManager, appWidgetId)
                    appWidgetManager.updateAppWidget(appWidgetId, views)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val views = buildRemoteViews(context, appWidgetManager, appWidgetId, newOptions)
                appWidgetManager.updateAppWidget(appWidgetId, views)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_MANUAL_REFRESH || intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val mgr = AppWidgetManager.getInstance(context)
                    val ids = mgr.getAppWidgetIds(ComponentName(context, CyclicAlarmWidgetProvider::class.java))
                    if (ids != null && ids.isNotEmpty()) {
                        for (id in ids) {
                            val views = buildRemoteViews(context, mgr, id)
                            mgr.updateAppWidget(id, views)
                        }
                    }
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
