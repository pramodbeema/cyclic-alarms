package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.WorldClockCatalog
import com.example.data.WorldClockPrefs
import kotlin.math.roundToInt

/**
 * Shared responsive sizing helpers for all clock & world clock widgets.
 * Smoothly adapts typography, padding, and layout variant to each widget instance's
 * real home screen dimensions (Compact / Medium / Large).
 */
private object WorldClockWidgetHelper {
    enum class SizeTier { COMPACT, MEDIUM, LARGE }

    data class WidgetDims(
        val widthDp: Int,
        val heightDp: Int,
        val tier: SizeTier
    )

    fun readDims(
        appWidgetManager: AppWidgetManager,
        widgetId: Int,
        defaultWidthDp: Int,
        defaultHeightDp: Int,
        overrideOptions: Bundle? = null
    ): WidgetDims {
        val opts = overrideOptions ?: try {
            appWidgetManager.getAppWidgetOptions(widgetId)
        } catch (_: Exception) { null }
        val minW = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
        val minH = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0
        val w = if (minW > 0) minW else defaultWidthDp
        val h = if (minH > 0) minH else defaultHeightDp
        val tier = when {
            w >= 260 && h >= 135 -> SizeTier.LARGE
            w >= 175 && h >= 82 -> SizeTier.MEDIUM
            else -> SizeTier.COMPACT
        }
        return WidgetDims(w, h, tier)
    }

    fun dpToPx(context: Context, dp: Float): Int =
        (dp * context.resources.displayMetrics.density).roundToInt()

    fun setTextSp(views: RemoteViews, viewId: Int, sp: Float) {
        views.setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_SP, sp)
    }

    fun setPaddingDp(context: Context, views: RemoteViews, viewId: Int, hDp: Float, vDp: Float) {
        val h = dpToPx(context, hDp)
        val v = dpToPx(context, vDp)
        views.setViewPadding(viewId, h, v, h, v)
    }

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

    fun applyTextClockPattern(views: RemoteViews, viewId: Int, zoneId: String, pattern12: String, pattern24: String = pattern12) {
        views.setString(viewId, "setTimeZone", zoneId)
        views.setCharSequence(viewId, "setFormat12Hour", pattern12)
        views.setCharSequence(viewId, "setFormat24Hour", pattern24)
    }

    fun applyTextClockDate(views: RemoteViews, viewId: Int, zoneId: String, fullDay: Boolean = false) {
        val pattern = if (fullDay) "EEEE, d MMM" else "EEE, d MMM"
        views.setString(viewId, "setTimeZone", zoneId)
        views.setCharSequence(viewId, "setFormat12Hour", pattern)
        views.setCharSequence(viewId, "setFormat24Hour", pattern)
    }

    fun getTimeFormat(context: Context): String {
        val prefs = context.getSharedPreferences("alarm_settings", Context.MODE_PRIVATE)
        return prefs.getString("time_format", "12H") ?: "12H"
    }

    fun updateAllInstances(
        context: Context,
        mgr: AppWidgetManager,
        ids: IntArray,
        builder: (Context, AppWidgetManager, Int, Bundle?) -> RemoteViews
    ) {
        for (id in ids) {
            mgr.updateAppWidget(id, builder(context, mgr, id, null))
        }
    }

    fun handleBroadcast(
        context: Context,
        intent: Intent,
        providerClass: Class<*>,
        builder: (Context, AppWidgetManager, Int, Bundle?) -> RemoteViews
    ) {
        if (intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED ||
            intent.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE
        ) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, providerClass))
            if (ids != null && ids.isNotEmpty()) {
                updateAllInstances(context, mgr, ids, builder)
            }
        }
    }
}

/**
 * Renamed to "Clock: Home". Adapts smoothly across Compact, Medium, and Large sizes.
 */
class WorldClockHomeWidgetProvider : AppWidgetProvider() {
    companion object {
        fun buildRemoteViews(
            context: Context,
            mgr: AppWidgetManager,
            widgetId: Int,
            overrideOptions: Bundle? = null
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_world_clock_home)
            val dims = WorldClockWidgetHelper.readDims(mgr, widgetId, 160, 72, overrideOptions)
            val home = WorldClockPrefs.getHomeZone(context)
            val timeFormat = WorldClockWidgetHelper.getTimeFormat(context)
            val nowMs = System.currentTimeMillis()

            val (clockSp, citySp, badgeSp, dateSp, hPad, vPad) = when (dims.tier) {
                WorldClockWidgetHelper.SizeTier.COMPACT ->
                    ScaleTuple(
                        if (dims.widthDp < 130) 20f else if (timeFormat == "24H") 26f else 22f,
                        11f, 8.5f, 9.5f, 10f, 8f
                    )
                WorldClockWidgetHelper.SizeTier.MEDIUM ->
                    ScaleTuple(
                        if (timeFormat == "24H") 34f else 28f,
                        13f, 9.5f, 11.5f, 14f, 12f
                    )
                WorldClockWidgetHelper.SizeTier.LARGE ->
                    ScaleTuple(
                        if (timeFormat == "24H") 48f else 38f,
                        16f, 10.5f, 13.5f, 18f, 16f
                    )
            }

            WorldClockWidgetHelper.setPaddingDp(context, views, R.id.wc_home_root, hPad, vPad)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_home_clock, clockSp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_home_city, citySp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_home_badge, badgeSp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_home_offset, badgeSp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_home_date, dateSp)

            views.setTextViewText(R.id.wc_home_city, home.displayTitle)
            views.setTextViewText(R.id.wc_home_offset, WorldClockCatalog.formatOffsetLabel(home.zoneId, nowMs))
            WorldClockWidgetHelper.applyTextClockDate(
                views,
                R.id.wc_home_date,
                home.zoneId,
                fullDay = dims.tier == WorldClockWidgetHelper.SizeTier.LARGE
            )
            WorldClockWidgetHelper.applyTextClockFormat(views, R.id.wc_home_clock, home.zoneId, timeFormat)

            views.setOnClickPendingIntent(
                R.id.wc_home_root,
                WorldClockWidgetHelper.openWorldClockPendingIntent(context, 7301)
            )
            return views
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WorldClockWidgetHelper.updateAllInstances(context, appWidgetManager, appWidgetIds, ::buildRemoteViews)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        appWidgetManager.updateAppWidget(appWidgetId, buildRemoteViews(context, appWidgetManager, appWidgetId, newOptions))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        WorldClockWidgetHelper.handleBroadcast(context, intent, WorldClockHomeWidgetProvider::class.java, ::buildRemoteViews)
    }
}

class WorldClockSelectedWidgetProvider : AppWidgetProvider() {
    companion object {
        fun buildRemoteViews(
            context: Context,
            mgr: AppWidgetManager,
            widgetId: Int,
            overrideOptions: Bundle? = null
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_world_clock_selected)
            val dims = WorldClockWidgetHelper.readDims(mgr, widgetId, 160, 72, overrideOptions)
            val home = WorldClockPrefs.getHomeZone(context)
            val selected = WorldClockPrefs.getSelectedZones(context).firstOrNull()
            val timeFormat = WorldClockWidgetHelper.getTimeFormat(context)
            val nowMs = System.currentTimeMillis()

            val (clockSp, citySp, badgeSp, dateSp, hPad, vPad) = when (dims.tier) {
                WorldClockWidgetHelper.SizeTier.COMPACT ->
                    ScaleTuple(
                        if (dims.widthDp < 130) 20f else if (timeFormat == "24H") 26f else 22f,
                        11f, 8.5f, 9.5f, 10f, 8f
                    )
                WorldClockWidgetHelper.SizeTier.MEDIUM ->
                    ScaleTuple(
                        if (timeFormat == "24H") 34f else 28f,
                        13f, 9.5f, 11.5f, 14f, 12f
                    )
                WorldClockWidgetHelper.SizeTier.LARGE ->
                    ScaleTuple(
                        if (timeFormat == "24H") 48f else 38f,
                        16f, 10.5f, 13.5f, 18f, 16f
                    )
            }

            WorldClockWidgetHelper.setPaddingDp(context, views, R.id.wc_sel_root, hPad, vPad)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_sel_clock, clockSp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_sel_city, citySp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_sel_badge, badgeSp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_sel_diff, badgeSp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_sel_date, dateSp)

            if (selected != null) {
                val diff = WorldClockCatalog.formatDiffFromHome(selected.zoneId, home.zoneId, nowMs)
                val relDay = WorldClockCatalog.relativeDayLabel(selected.zoneId, home.zoneId, nowMs)
                views.setTextViewText(R.id.wc_sel_city, selected.displayTitle)
                views.setTextViewText(R.id.wc_sel_diff, "$diff • $relDay")
                views.setViewVisibility(R.id.wc_sel_clock, View.VISIBLE)
                views.setViewVisibility(R.id.wc_sel_date, View.VISIBLE)
                views.setViewVisibility(R.id.wc_sel_placeholder, View.GONE)
                WorldClockWidgetHelper.applyTextClockDate(
                    views,
                    R.id.wc_sel_date,
                    selected.zoneId,
                    fullDay = dims.tier == WorldClockWidgetHelper.SizeTier.LARGE
                )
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
        WorldClockWidgetHelper.updateAllInstances(context, appWidgetManager, appWidgetIds, ::buildRemoteViews)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        appWidgetManager.updateAppWidget(appWidgetId, buildRemoteViews(context, appWidgetManager, appWidgetId, newOptions))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        WorldClockWidgetHelper.handleBroadcast(context, intent, WorldClockSelectedWidgetProvider::class.java, ::buildRemoteViews)
    }
}

/**
 * Automatically switches between side-by-side horizontal and stacked vertical layouts
 * depending on widget aspect ratio, with responsive typography scaling.
 */
class WorldClockDualWidgetProvider : AppWidgetProvider() {
    companion object {
        fun buildRemoteViews(
            context: Context,
            mgr: AppWidgetManager,
            widgetId: Int,
            overrideOptions: Bundle? = null
        ): RemoteViews {
            val dims = WorldClockWidgetHelper.readDims(mgr, widgetId, 260, 72, overrideOptions)
            val useStacked = dims.widthDp < 200 && dims.heightDp >= 110
            val layoutRes = if (useStacked) R.layout.widget_world_clock_dual_stacked else R.layout.widget_world_clock_dual
            val views = RemoteViews(context.packageName, layoutRes)

            val home = WorldClockPrefs.getHomeZone(context)
            val selected = WorldClockPrefs.getSelectedZones(context).firstOrNull()
            val timeFormat = WorldClockWidgetHelper.getTimeFormat(context)
            val nowMs = System.currentTimeMillis()

            val (clockSp, citySp, badgeSp, dateSp, hPad, vPad) = when (dims.tier) {
                WorldClockWidgetHelper.SizeTier.COMPACT ->
                    ScaleTuple(
                        if (useStacked) (if (timeFormat == "24H") 22f else 18f)
                        else (if (dims.widthDp < 220) 16f else if (timeFormat == "24H") 21f else 18f),
                        10.5f, 8.5f, 9f, 10f, 8f
                    )
                WorldClockWidgetHelper.SizeTier.MEDIUM ->
                    ScaleTuple(
                        if (timeFormat == "24H") 26f else 22f,
                        12f, 9f, 10.5f, 14f, 10f
                    )
                WorldClockWidgetHelper.SizeTier.LARGE ->
                    ScaleTuple(
                        if (timeFormat == "24H") 34f else 28f,
                        14.5f, 10f, 12.5f, 18f, 14f
                    )
            }

            WorldClockWidgetHelper.setPaddingDp(context, views, R.id.wc_dual_root, hPad, vPad)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_dual_home_clock, clockSp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_dual_home_city, citySp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_dual_home_label, badgeSp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_dual_home_date, dateSp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_dual_sel_clock, clockSp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_dual_sel_city, citySp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_dual_sel_label, badgeSp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_dual_sel_date, dateSp)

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
        WorldClockWidgetHelper.updateAllInstances(context, appWidgetManager, appWidgetIds, ::buildRemoteViews)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        appWidgetManager.updateAppWidget(appWidgetId, buildRemoteViews(context, appWidgetManager, appWidgetId, newOptions))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        WorldClockWidgetHelper.handleBroadcast(context, intent, WorldClockDualWidgetProvider::class.java, ::buildRemoteViews)
    }
}

/**
 * NEW: Clock: Minimal — Clean centered digital clock with date pill, adapts smoothly from 2x1 to 5x3.
 */
class ClockMinimalWidgetProvider : AppWidgetProvider() {
    companion object {
        fun buildRemoteViews(
            context: Context,
            mgr: AppWidgetManager,
            widgetId: Int,
            overrideOptions: Bundle? = null
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_clock_minimal)
            val dims = WorldClockWidgetHelper.readDims(mgr, widgetId, 160, 72, overrideOptions)
            val home = WorldClockPrefs.getHomeZone(context)
            val timeFormat = WorldClockWidgetHelper.getTimeFormat(context)

            val clockSp = when {
                dims.widthDp >= 300 && dims.heightDp >= 140 -> 64f
                dims.widthDp >= 240 && dims.heightDp >= 110 -> 50f
                dims.widthDp >= 180 && dims.heightDp >= 82 -> 38f
                dims.widthDp < 130 -> 26f
                else -> 32f
            }
            val dateSp = when (dims.tier) {
                WorldClockWidgetHelper.SizeTier.LARGE -> 14f
                WorldClockWidgetHelper.SizeTier.MEDIUM -> 12f
                WorldClockWidgetHelper.SizeTier.COMPACT -> 10f
            }
            val hPad = if (dims.tier == WorldClockWidgetHelper.SizeTier.LARGE) 18f else 12f
            val vPad = if (dims.tier == WorldClockWidgetHelper.SizeTier.LARGE) 14f else 8f

            WorldClockWidgetHelper.setPaddingDp(context, views, R.id.wc_min_root, hPad, vPad)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_min_clock, clockSp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_min_date, dateSp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_min_ampm, (dateSp - 1f).coerceAtLeast(9f))

            WorldClockWidgetHelper.applyTextClockPattern(
                views,
                R.id.wc_min_clock,
                home.zoneId,
                pattern12 = if (timeFormat == "24H") "HH:mm" else "hh:mm",
                pattern24 = if (timeFormat == "24H") "HH:mm" else "hh:mm"
            )
            WorldClockWidgetHelper.applyTextClockDate(
                views,
                R.id.wc_min_date,
                home.zoneId,
                fullDay = dims.tier == WorldClockWidgetHelper.SizeTier.LARGE
            )
            if (timeFormat == "24H") {
                views.setViewVisibility(R.id.wc_min_ampm, View.GONE)
            } else {
                views.setViewVisibility(R.id.wc_min_ampm, View.VISIBLE)
                WorldClockWidgetHelper.applyTextClockPattern(views, R.id.wc_min_ampm, home.zoneId, "a", "a")
            }

            views.setOnClickPendingIntent(
                R.id.wc_min_root,
                WorldClockWidgetHelper.openWorldClockPendingIntent(context, 7304)
            )
            return views
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WorldClockWidgetHelper.updateAllInstances(context, appWidgetManager, appWidgetIds, ::buildRemoteViews)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        appWidgetManager.updateAppWidget(appWidgetId, buildRemoteViews(context, appWidgetManager, appWidgetId, newOptions))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        WorldClockWidgetHelper.handleBroadcast(context, intent, ClockMinimalWidgetProvider::class.java, ::buildRemoteViews)
    }
}

/**
 * NEW: Clock: Stacked — Modern editorial two-line HH / MM clock with accent bar, day, date & city.
 */
class ClockStackedWidgetProvider : AppWidgetProvider() {
    companion object {
        fun buildRemoteViews(
            context: Context,
            mgr: AppWidgetManager,
            widgetId: Int,
            overrideOptions: Bundle? = null
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_clock_stacked)
            val dims = WorldClockWidgetHelper.readDims(mgr, widgetId, 220, 110, overrideOptions)
            val home = WorldClockPrefs.getHomeZone(context)
            val timeFormat = WorldClockWidgetHelper.getTimeFormat(context)

            val (digitSp, daySp, dateSp, citySp, hPad, vPad) = when (dims.tier) {
                WorldClockWidgetHelper.SizeTier.COMPACT -> ScaleTuple(26f, 9.5f, 12f, 9.5f, 10f, 8f)
                WorldClockWidgetHelper.SizeTier.MEDIUM -> ScaleTuple(36f, 11f, 15f, 11.5f, 14f, 12f)
                WorldClockWidgetHelper.SizeTier.LARGE -> ScaleTuple(48f, 13f, 18f, 13.5f, 18f, 16f)
            }

            WorldClockWidgetHelper.setPaddingDp(context, views, R.id.wc_stack_root, hPad, vPad)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_stack_hour, digitSp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_stack_min, digitSp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_stack_day, daySp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_stack_date, dateSp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_stack_city, citySp)

            val hourFmt = if (timeFormat == "24H") "HH" else "hh"
            WorldClockWidgetHelper.applyTextClockPattern(views, R.id.wc_stack_hour, home.zoneId, hourFmt, hourFmt)
            WorldClockWidgetHelper.applyTextClockPattern(views, R.id.wc_stack_min, home.zoneId, "mm", "mm")
            WorldClockWidgetHelper.applyTextClockPattern(views, R.id.wc_stack_day, home.zoneId, "EEEE", "EEEE")
            WorldClockWidgetHelper.applyTextClockPattern(views, R.id.wc_stack_date, home.zoneId, "d MMM yyyy", "d MMM yyyy")
            views.setTextViewText(R.id.wc_stack_city, home.displayTitle)

            views.setOnClickPendingIntent(
                R.id.wc_stack_root,
                WorldClockWidgetHelper.openWorldClockPendingIntent(context, 7305)
            )
            return views
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WorldClockWidgetHelper.updateAllInstances(context, appWidgetManager, appWidgetIds, ::buildRemoteViews)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        appWidgetManager.updateAppWidget(appWidgetId, buildRemoteViews(context, appWidgetManager, appWidgetId, newOptions))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        WorldClockWidgetHelper.handleBroadcast(context, intent, ClockStackedWidgetProvider::class.java, ::buildRemoteViews)
    }
}

/**
 * NEW: World Clock: Trio — Home + top 2 selected cities with live TextClocks and adaptive sizing.
 */
class WorldClockMultiWidgetProvider : AppWidgetProvider() {
    companion object {
        fun buildRemoteViews(
            context: Context,
            mgr: AppWidgetManager,
            widgetId: Int,
            overrideOptions: Bundle? = null
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_world_clock_multi)
            val dims = WorldClockWidgetHelper.readDims(mgr, widgetId, 240, 140, overrideOptions)
            val home = WorldClockPrefs.getHomeZone(context)
            val selected = WorldClockPrefs.getSelectedZones(context)
            val timeFormat = WorldClockWidgetHelper.getTimeFormat(context)
            val nowMs = System.currentTimeMillis()

            val (clockSp, citySp, metaSp, _, hPad, vPad) = when (dims.tier) {
                WorldClockWidgetHelper.SizeTier.COMPACT -> ScaleTuple(15f, 10.5f, 8.5f, 9f, 10f, 8f)
                WorldClockWidgetHelper.SizeTier.MEDIUM -> ScaleTuple(19f, 12f, 9.5f, 10f, 14f, 10f)
                WorldClockWidgetHelper.SizeTier.LARGE -> ScaleTuple(24f, 14.5f, 11f, 11f, 18f, 14f)
            }

            WorldClockWidgetHelper.setPaddingDp(context, views, R.id.wc_multi_root, hPad, vPad)

            // Row 1: Home
            views.setTextViewText(R.id.wc_multi_city1, home.displayTitle)
            views.setTextViewText(
                R.id.wc_multi_meta1,
                "${context.getString(R.string.world_clock_home_badge)} • ${WorldClockCatalog.formatOffsetLabel(home.zoneId, nowMs)}"
            )
            WorldClockWidgetHelper.applyTextClockFormat(views, R.id.wc_multi_clock1, home.zoneId, timeFormat)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_multi_city1, citySp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_multi_meta1, metaSp)
            WorldClockWidgetHelper.setTextSp(views, R.id.wc_multi_clock1, clockSp)

            // Row 2: Selected #1
            val z2 = selected.getOrNull(0)
            if (z2 != null) {
                val diff = WorldClockCatalog.formatDiffFromHome(z2.zoneId, home.zoneId, nowMs)
                val rel = WorldClockCatalog.relativeDayLabel(z2.zoneId, home.zoneId, nowMs)
                views.setViewVisibility(R.id.wc_multi_row2, View.VISIBLE)
                views.setViewVisibility(R.id.wc_multi_div1, View.VISIBLE)
                views.setTextViewText(R.id.wc_multi_city2, z2.displayTitle)
                views.setTextViewText(R.id.wc_multi_meta2, "$diff • $rel")
                views.setViewVisibility(R.id.wc_multi_clock2, View.VISIBLE)
                WorldClockWidgetHelper.applyTextClockFormat(views, R.id.wc_multi_clock2, z2.zoneId, timeFormat)
                WorldClockWidgetHelper.setTextSp(views, R.id.wc_multi_city2, citySp)
                WorldClockWidgetHelper.setTextSp(views, R.id.wc_multi_meta2, metaSp)
                WorldClockWidgetHelper.setTextSp(views, R.id.wc_multi_clock2, clockSp)
            } else {
                views.setViewVisibility(R.id.wc_multi_row2, View.VISIBLE)
                views.setViewVisibility(R.id.wc_multi_div1, View.VISIBLE)
                views.setTextViewText(R.id.wc_multi_city2, context.getString(R.string.world_clock_widget_no_selected))
                views.setTextViewText(R.id.wc_multi_meta2, context.getString(R.string.world_clock_widget_tap_select))
                views.setViewVisibility(R.id.wc_multi_clock2, View.GONE)
                WorldClockWidgetHelper.setTextSp(views, R.id.wc_multi_city2, citySp)
                WorldClockWidgetHelper.setTextSp(views, R.id.wc_multi_meta2, metaSp)
            }

            // Row 3: Selected #2
            val z3 = selected.getOrNull(1)
            if (z3 != null) {
                val diff = WorldClockCatalog.formatDiffFromHome(z3.zoneId, home.zoneId, nowMs)
                val rel = WorldClockCatalog.relativeDayLabel(z3.zoneId, home.zoneId, nowMs)
                views.setViewVisibility(R.id.wc_multi_row3, View.VISIBLE)
                views.setViewVisibility(R.id.wc_multi_div2, View.VISIBLE)
                views.setTextViewText(R.id.wc_multi_city3, z3.displayTitle)
                views.setTextViewText(R.id.wc_multi_meta3, "$diff • $rel")
                views.setViewVisibility(R.id.wc_multi_clock3, View.VISIBLE)
                WorldClockWidgetHelper.applyTextClockFormat(views, R.id.wc_multi_clock3, z3.zoneId, timeFormat)
                WorldClockWidgetHelper.setTextSp(views, R.id.wc_multi_city3, citySp)
                WorldClockWidgetHelper.setTextSp(views, R.id.wc_multi_meta3, metaSp)
                WorldClockWidgetHelper.setTextSp(views, R.id.wc_multi_clock3, clockSp)
            } else {
                views.setViewVisibility(R.id.wc_multi_row3, View.GONE)
                views.setViewVisibility(R.id.wc_multi_div2, View.GONE)
            }

            views.setOnClickPendingIntent(
                R.id.wc_multi_root,
                WorldClockWidgetHelper.openWorldClockPendingIntent(context, 7306)
            )
            return views
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WorldClockWidgetHelper.updateAllInstances(context, appWidgetManager, appWidgetIds, ::buildRemoteViews)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        appWidgetManager.updateAppWidget(appWidgetId, buildRemoteViews(context, appWidgetManager, appWidgetId, newOptions))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        WorldClockWidgetHelper.handleBroadcast(context, intent, WorldClockMultiWidgetProvider::class.java, ::buildRemoteViews)
    }
}

private data class ScaleTuple(
    val clockSp: Float,
    val citySp: Float,
    val badgeSp: Float,
    val dateSp: Float,
    val hPadDp: Float,
    val vPadDp: Float
)
