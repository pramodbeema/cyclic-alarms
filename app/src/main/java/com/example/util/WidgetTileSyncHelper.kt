package com.example.util

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import com.example.tile.NextAlarmTileService
import com.example.tile.QuickTimerTileService
import com.example.tile.StopwatchTileService
import com.example.widget.ClockMinimalWidgetProvider
import com.example.widget.ClockStackedWidgetProvider
import com.example.widget.CyclicAlarmWidgetProvider
import com.example.widget.WorldClockDualWidgetProvider
import com.example.widget.WorldClockHomeWidgetProvider
import com.example.widget.WorldClockMultiWidgetProvider
import com.example.widget.WorldClockSelectedWidgetProvider

/**
 * Coordinates updates across home screen AppWidgets and Quick Settings notification tiles
 * whenever alarms, time format, world clock zones, or active timer/stopwatch state change.
 */
object WidgetTileSyncHelper {
    fun refreshTilesAndWidgets(context: Context) {
        val appContext = context.applicationContext

        // 1. Trigger AppWidget updates for Alarm & World Clock widgets
        val mgr = try {
            AppWidgetManager.getInstance(appContext)
        } catch (_: Exception) { null }

        if (mgr != null) {
            listOf(
                CyclicAlarmWidgetProvider::class.java,
                WorldClockHomeWidgetProvider::class.java,
                WorldClockSelectedWidgetProvider::class.java,
                WorldClockDualWidgetProvider::class.java,
                ClockMinimalWidgetProvider::class.java,
                ClockStackedWidgetProvider::class.java,
                WorldClockMultiWidgetProvider::class.java
            ).forEach { widgetCls ->
                try {
                    val widgetComp = ComponentName(appContext, widgetCls)
                    val ids = mgr.getAppWidgetIds(widgetComp)
                    if (ids != null && ids.isNotEmpty()) {
                        val updateIntent = Intent(appContext, widgetCls).apply {
                            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                        }
                        appContext.sendBroadcast(updateIntent)
                    }
                } catch (_: Exception) {}
            }
        }

        // 2. Request Quick Settings Tile state refresh (API 24+ is guaranteed since minSdk = 24)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            listOf(
                NextAlarmTileService::class.java,
                QuickTimerTileService::class.java,
                StopwatchTileService::class.java
            ).forEach { tileCls ->
                try {
                    TileService.requestListeningState(appContext, ComponentName(appContext, tileCls))
                } catch (_: Exception) {}
            }
        }
    }
}
