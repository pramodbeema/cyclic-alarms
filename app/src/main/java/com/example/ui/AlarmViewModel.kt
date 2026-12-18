package com.example.ui

import android.app.Application
import android.content.Context
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.SynthPlayer
import com.example.data.*
import com.example.util.AppUpdateManager
import com.example.util.FDroidUpdateInfo
import com.example.util.UpdateCheckResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AlarmViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: AlarmRepository
    private val prefs = application.getSharedPreferences("alarm_settings", Context.MODE_PRIVATE)

    val alarms: StateFlow<List<Alarm>>
    val logs: StateFlow<List<AlarmLog>>
    val groups: StateFlow<List<com.example.data.AlarmGroup>>

    // Theme mode: "Pure Dark", "Dark", "Light", or "System"
    private val _themeMode = MutableStateFlow(prefs.getString("theme_mode", "Dark") ?: "Dark")
    val themeMode = _themeMode.asStateFlow()

    // Time format: "12H" or "24H"
    private val _timeFormat = MutableStateFlow(prefs.getString("time_format", "12H") ?: "12H")
    val timeFormat = _timeFormat.asStateFlow()

    // First launch theme setup status
    private val _isThemeSetupDone = MutableStateFlow(prefs.getBoolean("theme_setup_done", false))
    val isThemeSetupDone = _isThemeSetupDone.asStateFlow()

    // What's New dialog/screen on first install or app update (shown before permissions)
    private val currentAppVersionCode: Long = try {
        val pkgInfo = application.packageManager.getPackageInfo(application.packageName, 0)
        PackageInfoCompat.getLongVersionCode(pkgInfo)
    } catch (_: Exception) { 0L }

    private val _showWhatsNew = MutableStateFlow(
        currentAppVersionCode > 0L && prefs.getLong("last_seen_version_code", 0L) < currentAppVersionCode
    )
    val showWhatsNew = _showWhatsNew.asStateFlow()

    fun dismissWhatsNew() {
        _showWhatsNew.value = false
        if (currentAppVersionCode > 0L) {
            prefs.edit().putLong("last_seen_version_code", currentAppVersionCode).apply()
        }
    }

    // App update preferences & live state (F-Droid)
    private val _autoCheckUpdates = MutableStateFlow(prefs.getBoolean("auto_check_updates", false))
    val autoCheckUpdates = _autoCheckUpdates.asStateFlow()

    private val _autoDownloadUpdates = MutableStateFlow(prefs.getBoolean("auto_download_updates", false))
    val autoDownloadUpdates = _autoDownloadUpdates.asStateFlow()

    private val _updateCheckResult = MutableStateFlow<UpdateCheckResult>(UpdateCheckResult.Idle)
    val updateCheckResult = _updateCheckResult.asStateFlow()

    private val _showUpdatePrompt = MutableStateFlow(false)
    val showUpdatePrompt = _showUpdatePrompt.asStateFlow()

    private val _isDownloadingUpdate = MutableStateFlow(false)
    val isDownloadingUpdate = _isDownloadingUpdate.asStateFlow()

    private val _downloadedApkUri = MutableStateFlow<android.net.Uri?>(null)
    val downloadedApkUri = _downloadedApkUri.asStateFlow()

    fun setAutoCheckUpdates(enabled: Boolean) {
        _autoCheckUpdates.value = enabled
        prefs.edit().putBoolean("auto_check_updates", enabled).apply()
    }

    fun setAutoDownloadUpdates(enabled: Boolean) {
        _autoDownloadUpdates.value = enabled
        prefs.edit().putBoolean("auto_download_updates", enabled).apply()
    }

    fun dismissUpdatePrompt() {
        _showUpdatePrompt.value = false
    }

    fun clearDownloadedApk() {
        _downloadedApkUri.value = null
    }

    fun checkForUpdates(isManual: Boolean = true) {
        if (_updateCheckResult.value is UpdateCheckResult.Checking) return
        viewModelScope.launch {
            _updateCheckResult.value = UpdateCheckResult.Checking
            val result = AppUpdateManager.checkFDroidUpdate(currentAppVersionCode)
            _updateCheckResult.value = result
            if (result is UpdateCheckResult.UpdateAvailable) {
                _showUpdatePrompt.value = true
                if (_autoDownloadUpdates.value) {
                    downloadUpdate(result.info)
                }
            }
        }
    }

    fun downloadUpdate(info: FDroidUpdateInfo) {
        if (_isDownloadingUpdate.value) return
        _isDownloadingUpdate.value = true
        AppUpdateManager.downloadApk(getApplication(), info) { uri ->
            _isDownloadingUpdate.value = false
            if (uri != null) {
                _downloadedApkUri.value = uri
                _showUpdatePrompt.value = true
            }
        }
    }

    // App language code (e.g. "", "en", "tr", "es", etc.)
    private val _appLanguage = MutableStateFlow(prefs.getString("app_language", "") ?: "")
    val appLanguage = _appLanguage.asStateFlow()

    // Keep for legacy compatibility — always false now
    val isDynamicColor = MutableStateFlow(false).asStateFlow()

    private val _snoozeMinutes = MutableStateFlow(prefs.getInt("snooze_minutes", 5))
    val snoozeMinutes = _snoozeMinutes.asStateFlow()

    // Show clock & date on home screen
    private val _showHomeClock = MutableStateFlow(prefs.getBoolean("show_home_clock", false))
    val showHomeClock = _showHomeClock.asStateFlow()

    // Auto-open app when a timer finishes while user is in another app
    private val _timerAutoOpenOnFinish = MutableStateFlow(prefs.getBoolean("timer_auto_open_on_finish", false))
    val timerAutoOpenOnFinish = _timerAutoOpenOnFinish.asStateFlow()

    fun setTimerAutoOpenOnFinish(autoOpen: Boolean) {
        _timerAutoOpenOnFinish.value = autoOpen
        prefs.edit().putBoolean("timer_auto_open_on_finish", autoOpen).apply()
    }

    // Alarm view mode: "CARDS", "LIST", or "GRID"
    private val _alarmViewMode = MutableStateFlow(prefs.getString("alarm_view_mode", "CARDS") ?: "CARDS")
    val alarmViewMode = _alarmViewMode.asStateFlow()

    // Timer view mode: compact list vs full cards
    private val _timerCompactView = MutableStateFlow(prefs.getBoolean("timer_compact_view", false))
    val timerCompactView = _timerCompactView.asStateFlow()

    fun toggleTimerCompactView() {
        val next = !_timerCompactView.value
        _timerCompactView.value = next
        prefs.edit().putBoolean("timer_compact_view", next).apply()
    }

    fun setAlarmViewMode(mode: String) {
        _alarmViewMode.value = mode
        prefs.edit().putString("alarm_view_mode", mode).apply()
    }

    fun toggleAlarmViewMode() {
        val next = when (_alarmViewMode.value) {
            "CARDS" -> "LIST"
            "LIST" -> "GRID"
            else -> "CARDS"
        }
        setAlarmViewMode(next)
    }

    // Light mode whiteness (0.0 = default tinted bg, 1.0 = pure white)
    private val _lightWhiteness = MutableStateFlow(
        prefs.getFloat("light_whiteness", 0f)
    )
    val lightWhiteness = _lightWhiteness.asStateFlow()

    // Last custom track URI — persisted so new alarms inherit it
    private val _lastCustomTrackUri = MutableStateFlow(
        prefs.getString("last_custom_track_uri", "") ?: ""
    )
    val lastCustomTrackUri = _lastCustomTrackUri.asStateFlow()

    // Silent mode info banner — shown once, dismissed permanently
    private val _silentBannerDismissed = MutableStateFlow(
        prefs.getBoolean("silent_banner_dismissed", false)
    )
    val silentBannerDismissed = _silentBannerDismissed.asStateFlow()

    init {
        val database = AppDatabase.getDatabase(application)
        repository = AlarmRepository(database.alarmDao(), application, database.alarmGroupDao())

        alarms = repository.alarms.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        logs = repository.logs.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        groups = repository.groups.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        if (_autoCheckUpdates.value) {
            checkForUpdates(isManual = false)
        }
    }

    fun setThemeMode(mode: String) {
        _themeMode.value = mode
        prefs.edit().putString("theme_mode", mode).apply()
    }

    fun completeThemeSetup(mode: String) {
        setThemeMode(mode)
        _isThemeSetupDone.value = true
        prefs.edit().putBoolean("theme_setup_done", true).apply()
    }

    fun setAppLanguage(languageCode: String) {
        _appLanguage.value = languageCode
        prefs.edit().putString("app_language", languageCode).apply()
    }

    fun completeFirstRunSetup(mode: String, languageCode: String) {
        setThemeMode(mode)
        setAppLanguage(languageCode)
        _isThemeSetupDone.value = true
        prefs.edit().putBoolean("theme_setup_done", true).apply()
    }

    fun setTimeFormat(format: String) {
        _timeFormat.value = format
        prefs.edit().putString("time_format", format).apply()
        com.example.util.WidgetTileSyncHelper.refreshTilesAndWidgets(getApplication())
    }

    fun setShowHomeClock(show: Boolean) {
        _showHomeClock.value = show
        prefs.edit().putBoolean("show_home_clock", show).apply()
    }

    fun setSnoozeMinutes(minutes: Int) {
        _snoozeMinutes.value = minutes
        prefs.edit().putInt("snooze_minutes", minutes).apply()
    }

    fun setLightWhiteness(value: Float) {
        _lightWhiteness.value = value
        prefs.edit().putFloat("light_whiteness", value).apply()
    }

    fun setLastCustomTrackUri(uri: String) {
        _lastCustomTrackUri.value = uri
        prefs.edit().putString("last_custom_track_uri", uri).apply()
    }

    fun dismissSilentBanner() {
        _silentBannerDismissed.value = true
        prefs.edit().putBoolean("silent_banner_dismissed", true).apply()
    }

    // Tab navigation request — set by MainActivity when notification tap carries NAVIGATE_TO_TAB extra
    private val _requestedTab = MutableStateFlow<Int?>(null)
    val requestedTab = _requestedTab.asStateFlow()

    fun consumeRequestedTab(): Int? {
        val tab = _requestedTab.value
        _requestedTab.value = null
        return tab
    }

    fun requestTab(index: Int) {
        _requestedTab.value = index
    }

    fun addAlarm(alarm: Alarm) {
        viewModelScope.launch {
            repository.insertAlarm(alarm)
        }
    }

    fun updateAlarm(alarm: Alarm) {
        viewModelScope.launch {
            repository.updateAlarm(alarm)
        }
    }

    fun deleteAlarm(alarm: Alarm) {
        viewModelScope.launch {
            repository.deleteAlarm(alarm)
        }
    }

    fun toggleAlarm(alarm: Alarm) {
        viewModelScope.launch {
            val updated = alarm.copy(isEnabled = !alarm.isEnabled)
            repository.updateAlarm(updated)
        }
    }

    fun clearLogs() {
        viewModelScope.launch {
            repository.clearLogs()
        }
    }

    fun createGroup(name: String, onCreated: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val id = repository.insertGroup(com.example.data.AlarmGroup(name = name.trim()))
            if (id > 0) onCreated(id.toInt())
        }
    }

    fun updateGroup(group: com.example.data.AlarmGroup) {
        viewModelScope.launch {
            repository.updateGroup(group)
        }
    }

    fun deleteGroup(group: com.example.data.AlarmGroup) {
        viewModelScope.launch {
            repository.deleteGroup(group)
        }
    }

    fun toggleGroupAlarms(groupId: Int, enable: Boolean) {
        viewModelScope.launch {
            alarms.value.filter { it.groupId == groupId }.forEach { alarm ->
                if (alarm.isEnabled != enable) {
                    repository.updateAlarm(alarm.copy(isEnabled = enable))
                }
            }
        }
    }

    fun moveAlarmsToGroup(alarmIds: Set<Int>, groupId: Int?) {
        viewModelScope.launch {
            alarms.value.filter { it.id in alarmIds }.forEach { alarm ->
                repository.updateAlarm(alarm.copy(groupId = groupId))
            }
        }
    }

    fun applyGroupSettingsToAlarms(group: com.example.data.AlarmGroup) {
        viewModelScope.launch {
            alarms.value.filter { it.groupId == group.id }.forEach { alarm ->
                repository.updateAlarm(
                    alarm.copy(
                        soundPreset = group.soundPreset,
                        customTrackUri = group.customTrackUri,
                        vibrate = group.vibrate,
                        reminderEnabled = group.reminderEnabled,
                        reminderMinutes = group.reminderMinutes
                    )
                )
            }
        }
    }

    fun bulkUpdateAlarms(alarmIds: Set<Int>, transform: (Alarm) -> Alarm) {
        viewModelScope.launch {
            alarms.value.filter { it.id in alarmIds }.forEach { alarm ->
                repository.updateAlarm(transform(alarm))
            }
        }
    }

    fun bulkDeleteAlarms(alarmIds: Set<Int>) {
        viewModelScope.launch {
            alarms.value.filter { it.id in alarmIds }.forEach { alarm ->
                repository.deleteAlarm(alarm)
            }
        }
    }

    fun previewSound(presetName: String, volume: Float) {
        SynthPlayer.playPreset(getApplication(), presetName, loop = false, volume = volume)
    }

    fun stopPreview() {
        SynthPlayer.stop()
    }

    override fun onCleared() {
        super.onCleared()
        SynthPlayer.stop()
    }
}
