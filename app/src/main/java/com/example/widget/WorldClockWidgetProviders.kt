package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.WorldClockCatalog
import com.example.data.WorldClockPrefs

private object WorldClockWidgetHelper {
    fun openWorldClockPendingIntent(context: Context, reqCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            action = "WIDGET_NAVIGATE_WORLD_CLOCK_$reqCode"
            putExtra("NAVIGATE_TO_TAB", 3)
        }
        return PendingIntent.getActivity(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun applyTextClockFormat(views: RemoteViews, viewId: Int, zoneId: String, timeFormat: String) {
        val pattern = if (timeFormat == "24H") "HH:mm" else "hh:mm a"
        views.setString(viewId, "setTimeZone", zoneId)
        views.setCharSequence(viewId, "setFormat12Hour", pattern)
        views.setCharSequence(viewId, "setFormat24Hour", pattern)
    }

    fun applyTextClockDate(views: RemoteViews, viewId: Int, zoneId: String) {
        val pattern = "EEE, d MMM"
        views.setString(viewId, "setTimeZone", zoneId)
        views.setCharSequence(viewId, "setFormat12Hour", pattern)
        views.setCharSequence(viewId, "setFormat24Hour", pattern)
    }

    fun getTimeFormat(context: Context): String {
        val prefs = context.getSharedPreferences("alarm_settings", Context.MODE_PRIVATE)
        return prefs.getString("time_format", "12H") ?: "12H"
    }

    fun handleBroadcast(context: Context, intent: Intent, providerClass: Class<*>, builder: (Context) -> RemoteViews) {
        if (intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED ||
            intent.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE
        ) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, providerClass))
            if (ids != null && ids.isNotEmpty()) {
                val views = builder(context)
                for (id in ids) {
                    mgr.updateAppWidget(id, views)
                }
            }
        }
    }
}

class WorldClockHomeWidgetProvider : AppWidgetProvider() {
    companion object {
        fun buildRemoteViews(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_world_clock_home)
            val home = WorldClockPrefs.getHomeZone(context)
            val timeFormat = WorldClockWidgetHelper.getTimeFormat(context)
            val nowMs = System.currentTimeMillis()

            views.setTextViewText(R.id.wc_home_city, home.displayTitle)
            views.setTextViewText(R.id.wc_home_offset, WorldClockCatalog.formatOffsetLabel(home.zoneId, nowMs))
            WorldClockWidgetHelper.applyTextClockDate(views, R.id.wc_home_date, home.zoneId)
            WorldClockWidgetHelper.applyTextClockFormat(views, R.id.wc_home_clock, home.zoneId, timeFormat)

            views.setOnClickPendingIntent(
                R.id.wc_home_root,
                WorldClockWidgetHelper.openWorldClockPendingIntent(context, 7301)
            )
            return views
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val views = buildRemoteViews(context)
        for (id in appWidgetIds) appWidgetManager.updateAppWidget(id, views)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        WorldClockWidgetHelper.handleBroadcast(context, intent, WorldClockHomeWidgetProvider::class.java, ::buildRemoteViews)
    }
}

class WorldClockSelectedWidgetProvider : AppWidgetProvider() {
    companion object {
        fun buildRemoteViews(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_world_clock_selected)
            val home = WorldClockPrefs.getHomeZone(context)
            val selected = WorldClockPrefs.getSelectedZones(context).firstOrNull()
            val timeFormat = WorldClockWidgetHelper.getTimeFormat(context)
            val nowMs = System.currentTimeMillis()

            if (selected != null) {
                val diff = WorldClockCatalog.formatDiffFromHome(selected.zoneId, home.zoneId, nowMs)
                val relDay = WorldClockCatalog.relativeDayLabel(selected.zoneId, home.zoneId, nowMs)
                views.setTextViewText(R.id.wc_sel_city, selected.displayTitle)
                views.setTextViewText(R.id.wc_sel_diff, "$diff • $relDay")
                views.setViewVisibility(R.id.wc_sel_clock, View.VISIBLE)
                views.setViewVisibility(R.id.wc_sel_date, View.VISIBLE)
                views.setViewVisibility(R.id.wc_sel_placeholder, View.GONE)
                WorldClockWidgetHelper.applyTextClockDate(views, R.id.wc_sel_date, selected.zoneId)
                WorldClockWidgetHelper.applyTextClockFormat(views, R.id.wc_sel_clock, selected.zoneId, timeFormat)
            } else {
                views.setTextViewText(R.id.wc_sel_city, context.getString(R.string.world_clock_widget_no_selected))
                views.setTextViewText(R.id.wc_sel_diff, "")
                views.setViewVisibility(R.id.wc_sel_clock, View.GONE)
                views.setViewVisibility(R.id.wc_sel_date, View.GONE)
                views.setViewVisibility(R.id.wc_sel_placeholder, View.VISIBLE)
            }

            views.setOnClickPendingIntent(
                R.id.wc_sel_root,
                WorldClockWidgetHelper.openWorldClockPendingIntent(context, 7302)
            )
            return views
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val views = buildRemoteViews(context)
        for (id in appWidgetIds) appWidgetManager.updateAppWidget(id, views)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        WorldClockWidgetHelper.handleBroadcast(context, intent, WorldClockSelectedWidgetProvider::class.java, ::buildRemoteViews)
    }
}

class WorldClockDualWidgetProvider : AppWidgetProvider() {
    companion object {
        fun buildRemoteViews(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_world_clock_dual)
            val home = WorldClockPrefs.getHomeZone(context)
            val selected = WorldClockPrefs.getSelectedZones(context).firstOrNull()
            val timeFormat = WorldClockWidgetHelper.getTimeFormat(context)
            val nowMs = System.currentTimeMillis()

            // Home side
            views.setTextViewText(R.id.wc_dual_home_city, home.displayTitle)
            WorldClockWidgetHelper.applyTextClockDate(views, R.id.wc_dual_home_date, home.zoneId)
            WorldClockWidgetHelper.applyTextClockFormat(views, R.id.wc_dual_home_clock, home.zoneId, timeFormat)

            // Selected side
            if (selected != null) {
                val diff = WorldClockCatalog.formatDiffFromHome(selected.zoneId, home.zoneId, nowMs)
                views.setTextViewText(R.id.wc_dual_sel_label, "${context.getString(R.string.world_clock_selected_badge)} • $diff")
                views.setTextViewText(R.id.wc_dual_sel_city, selected.displayTitle)
                views.setViewVisibility(R.id.wc_dual_sel_clock, View.VISIBLE)
                views.setViewVisibility(R.id.wc_dual_sel_date, View.VISIBLE)
                views.setViewVisibility(R.id.wc_dual_sel_placeholder, View.GONE)
                WorldClockWidgetHelper.applyTextClockDate(views, R.id.wc_dual_sel_date, selected.zoneId)
                WorldClockWidgetHelper.applyTextClockFormat(views, R.id.wc_dual_sel_clock, selected.zoneId, timeFormat)
            } else {
                views.setTextViewText(R.id.wc_dual_sel_label, context.getString(R.string.world_clock_selected_badge))
                views.setTextViewText(R.id.wc_dual_sel_city, context.getString(R.string.world_clock_widget_no_selected))
                views.setViewVisibility(R.id.wc_dual_sel_clock, View.GONE)
                views.setViewVisibility(R.id.wc_dual_sel_date, View.GONE)
                views.setViewVisibility(R.id.wc_dual_sel_placeholder, View.VISIBLE)
            }

            views.setOnClickPendingIntent(
                R.id.wc_dual_root,
                WorldClockWidgetHelper.openWorldClockPendingIntent(context, 7303)
            )
            return views
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val views = buildRemoteViews(context)
        for (id in appWidgetIds) appWidgetManager.updateAppWidget(id, views)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        WorldClockWidgetHelper.handleBroadcast(context, intent, WorldClockDualWidgetProvider::class.java, ::buildRemoteViews)
    }
}
