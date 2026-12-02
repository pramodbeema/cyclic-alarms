package com.example.tile

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.example.MainActivity
import com.example.R
import com.example.data.AlarmScheduler
import com.example.data.AppDatabase
import com.example.service.TimerStopwatchService
import com.example.service.TimerStopwatchState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@RequiresApi(Build.VERSION_CODES.N)
internal fun TileService.launchTabSafe(tabIndex: Int, requestCode: Int) {
    val intent = Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        action = "QS_TILE_NAV_$tabIndex"
        putExtra("NAVIGATE_TO_TAB", tabIndex)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val pendingIntent = PendingIntent.getActivity(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        startActivityAndCollapse(pendingIntent)
    } else {
        @Suppress("DEPRECATION")
        startActivityAndCollapse(intent)
    }
}

/**
 * Quick Settings Tile showing the upcoming scheduled alarm and opening the Alarms dashboard.
 */
@RequiresApi(Build.VERSION_CODES.N)
class NextAlarmTileService : TileService() {
    private var loadJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        loadJob?.cancel()
        loadJob = CoroutineScope(Dispatchers.IO).launch {
            val tile = qsTile ?: return@launch
            val alarms = try {
                AppDatabase.getDatabase(applicationContext).alarmDao().getAllAlarms().first()
            } catch (_: Exception) {
                emptyList()
            }

            val prefs = getSharedPreferences("alarm_settings", Context.MODE_PRIVATE)
            val timeFormat = prefs.getString("time_format", "12H") ?: "12H"
            val nextPair = alarms
                .filter { it.isEnabled }
                .map { it to AlarmScheduler.calculateNextTriggerTime(it) }
                .filter { it.second > 0L }
                .minByOrNull { it.second }

            if (nextPair != null) {
                val (alarm, triggerMs) = nextPair
                val tfPattern = if (timeFormat == "24H") "E HH:mm" else "E hh:mm a"
                val timeStr = SimpleDateFormat(tfPattern, Locale.getDefault()).format(Date(triggerMs))

                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.label = alarm.label.ifBlank { getString(R.string.tile_next_alarm) }
                    tile.subtitle = timeStr
                } else {
                    tile.label = timeStr
                }
            } else {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.label = getString(R.string.tile_next_alarm)
                    tile.subtitle = getString(R.string.no_active_alarms)
                } else {
                    tile.label = getString(R.string.tile_no_alarm)
                }
            }
            tile.updateTile()
        }
    }

    override fun onStopListening() {
        loadJob?.cancel()
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        launchTabSafe(tabIndex = 0, requestCode = 7200)
    }
}

/**
 * Quick Settings Tile showing live Timer status / countdown and opening the Timer tab.
 */
@RequiresApi(Build.VERSION_CODES.N)
class QuickTimerTileService : TileService() {
    private var liveUpdateJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        liveUpdateJob?.cancel()
        updateTimerTile()

        if (TimerStopwatchState.timers.value.any { it.isRunning || it.isFinished }) {
            liveUpdateJob = CoroutineScope(Dispatchers.Main).launch {
                while (true) {
                    delay(1000L)
                    updateTimerTile()
                    if (TimerStopwatchState.timers.value.none { it.isRunning || it.isFinished }) break
                }
            }
        }
    }

    private fun updateTimerTile() {
        val tile = qsTile ?: return
        val timers = TimerStopwatchState.timers.value
        val running = timers.firstOrNull { it.isRunning }
        val finished = timers.firstOrNull { it.isFinished }

        when {
            finished != null -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.label = finished.label
                    tile.subtitle = getString(R.string.times_up)
                } else {
                    tile.label = getString(R.string.times_up)
                }
            }
            running != null -> {
                val h = running.remainingMs / 3_600_000L
                val m = (running.remainingMs / 60_000L) % 60
                val s = (running.remainingMs / 1_000L) % 60
                val remText = if (h > 0) "%02d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.label = running.label
                    tile.subtitle = remText
                } else {
                    tile.label = "${running.label} $remText"
                }
            }
            else -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = getString(R.string.nav_timer)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.tile_tap_to_open)
                }
            }
        }
        tile.updateTile()
    }

    override fun onStopListening() {
        liveUpdateJob?.cancel()
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        launchTabSafe(tabIndex = 1, requestCode = 7201)
    }
}

/**
 * Quick Settings Tile showing live Stopwatch status (and allowing one-tap pause when active).
 */
@RequiresApi(Build.VERSION_CODES.N)
class StopwatchTileService : TileService() {
    private var liveUpdateJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        liveUpdateJob?.cancel()
        updateStopwatchTile()

        if (TimerStopwatchState.swRunning.value) {
            liveUpdateJob = CoroutineScope(Dispatchers.Main).launch {
                while (true) {
                    delay(1000L)
                    updateStopwatchTile()
                    if (!TimerStopwatchState.swRunning.value) break
                }
            }
        }
    }

    private fun updateStopwatchTile() {
        val tile = qsTile ?: return
        val isRunning = TimerStopwatchState.swRunning.value
        val elapsedMs = TimerStopwatchState.swElapsedMs.value
        val h = elapsedMs / 3_600_000L
        val m = (elapsedMs / 60_000L) % 60
        val s = (elapsedMs / 1_000L) % 60
        val fmt = if (h > 0) "%02d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)

        if (isRunning) {
            tile.state = Tile.STATE_ACTIVE
            tile.label = getString(R.string.nav_stopwatch)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = "${getString(R.string.tile_running)} • $fmt"
            }
        } else if (elapsedMs > 0L) {
            tile.state = Tile.STATE_INACTIVE
            tile.label = getString(R.string.nav_stopwatch)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = "${getString(R.string.tile_paused)} • $fmt"
            }
        } else {
            tile.state = Tile.STATE_INACTIVE
            tile.label = getString(R.string.nav_stopwatch)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = getString(R.string.tile_tap_to_open)
            }
        }
        tile.updateTile()
    }

    override fun onStopListening() {
        liveUpdateJob?.cancel()
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        if (TimerStopwatchState.swRunning.value) {
            TimerStopwatchState.pauseStopwatch()
            TimerStopwatchService.syncOrStop(this)
            updateStopwatchTile()
        } else {
            launchTabSafe(tabIndex = 2, requestCode = 7202)
        }
    }
}
