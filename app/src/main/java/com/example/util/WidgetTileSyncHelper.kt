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
import com.example.widget.CyclicAlarmWidgetProvider

/**
 * Coordinates updates across home screen AppWidgets and Quick Settings notification tiles
 * whenever alarms, time format, or active timer/stopwatch state change.
 */
object WidgetTileSyncHelper {
    fun refreshTilesAndWidgets(context: Context) {
        val appContext = context.applicationContext

        // 1. Trigger AppWidget update
        try {
            val mgr = AppWidgetManager.getInstance(appContext)
            val widgetComp = ComponentName(appContext, CyclicAlarmWidgetProvider::class.java)
            val ids = mgr.getAppWidgetIds(widgetComp)
            if (ids != null && ids.isNotEmpty()) {
                val updateIntent = Intent(appContext, CyclicAlarmWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                appContext.sendBroadcast(updateIntent)
            }
        } catch (_: Exception) {}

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
