package com.example.ui

import android.Manifest
import android.app.AlarmManager
import android.app.DownloadManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import com.example.data.AlarmConflictDetector
import com.example.data.ConflictResult
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.util.AppUpdateManager
import com.example.util.LocaleManager
import com.example.util.ReleaseNotes
import com.example.util.UpdateCheckResult
import com.example.util.UpdateInstallState
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.Alarm
import com.example.data.AlarmLog
import com.example.data.AlarmScheduler
import com.example.service.TimerStopwatchState
import com.example.service.TimerStopwatchService
import com.example.service.TimerInstance
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

// ════════════════════════════════════════════════════════
//  MAIN DASHBOARD
// ════════════════════════════════════════════════════════
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmDashboard(viewModel: AlarmViewModel) {
    val context = LocalContext.current
    val c = LocalAppColors.current
    val alarms by viewModel.alarms.collectAsStateWithLifecycle()
    val logs   by viewModel.logs.collectAsStateWithLifecycle()
    val activeAlarm by com.example.service.RingingState.activeAlarm.collectAsState()
    val activeSessions by com.example.service.RingingState.sessions.collectAsState()

    var showAddEdit   by remember { mutableStateOf(false) }
    var editTarget    by remember { mutableStateOf<Alarm?>(null) }
    var isDuplicating by remember { mutableStateOf(false) }
    var currentTab    by remember { mutableStateOf(0) }
    var showSettings  by remember { mutableStateOf(false) }
    var settingsSubpage by remember { mutableStateOf<String?>(null) }
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    var selectedGroupId by remember { mutableStateOf<Int?>(null) }

    // Handle navigation requests from notification/widget taps
    val requestedTab by viewModel.requestedTab.collectAsStateWithLifecycle()
    LaunchedEffect(requestedTab) {
        requestedTab?.let {
            if (it == 4) {
                showSettings = true
            } else {
                showSettings = false
                currentTab = it.coerceIn(0, 3)
            }
            viewModel.consumeRequestedTab()
        }
    }
    var selectedIds   by remember { mutableStateOf(setOf<Int>()) }
    var showHistory   by remember { mutableStateOf(false) }
    var skipTarget    by remember { mutableStateOf<Alarm?>(null) }
    var turnOffTarget by remember { mutableStateOf<Alarm?>(null) }
    val selectionMode = selectedIds.isNotEmpty()

    val requestToggleAlarm: (Alarm) -> Unit = { alarm ->
        if (alarm.isEnabled && !alarm.isOneOff) {
            turnOffTarget = alarm
        } else {
            viewModel.toggleAlarm(alarm)
        }
    }

    BackHandler(
        enabled = turnOffTarget != null || skipTarget != null || showAddEdit || showHistory || selectionMode || selectedGroupId != null ||
            showSettings || currentTab != 0
    ) {
        when {
            turnOffTarget != null -> turnOffTarget = null
            skipTarget != null -> skipTarget = null
            showAddEdit -> { showAddEdit = false; editTarget = null; isDuplicating = false }
            showHistory -> showHistory = false
            selectionMode -> selectedIds = emptySet()
            selectedGroupId != null -> selectedGroupId = null
            showSettings && settingsSubpage != null -> settingsSubpage = null
            showSettings -> showSettings = false
            currentTab != 0 -> currentTab = 0
        }
    }

    val themeMode        by viewModel.themeMode.collectAsStateWithLifecycle()
    val timeFormat       by viewModel.timeFormat.collectAsStateWithLifecycle()
    val isThemeSetupDone by viewModel.isThemeSetupDone.collectAsStateWithLifecycle()
    val showWhatsNew     by viewModel.showWhatsNew.collectAsStateWithLifecycle()
    val lightWhiteness   by viewModel.lightWhiteness.collectAsStateWithLifecycle()
    val lastCustomTrackUri by viewModel.lastCustomTrackUri.collectAsStateWithLifecycle()
    val silentBannerDismissed by viewModel.silentBannerDismissed.collectAsStateWithLifecycle()
    val appLanguage      by viewModel.appLanguage.collectAsStateWithLifecycle()
    val showHomeClock    by viewModel.showHomeClock.collectAsStateWithLifecycle()
    val alarmViewMode    by viewModel.alarmViewMode.collectAsStateWithLifecycle()
    val timerCompactView by viewModel.timerCompactView.collectAsStateWithLifecycle()
    val timerAutoOpenOnFinish by viewModel.timerAutoOpenOnFinish.collectAsStateWithLifecycle()
    val autoCheckUpdates by viewModel.autoCheckUpdates.collectAsStateWithLifecycle()
    val autoDownloadUpdates by viewModel.autoDownloadUpdates.collectAsStateWithLifecycle()
    val homeWorldZone by viewModel.homeWorldZone.collectAsStateWithLifecycle()
    val selectedWorldZones by viewModel.selectedWorldZones.collectAsStateWithLifecycle()
    val hasCustomHomeZone by viewModel.hasCustomHomeZone.collectAsStateWithLifecycle()
    val updateCheckResult by viewModel.updateCheckResult.collectAsStateWithLifecycle()
    val showUpdatePrompt by viewModel.showUpdatePrompt.collectAsStateWithLifecycle()
    val isDownloadingUpdate by viewModel.isDownloadingUpdate.collectAsStateWithLifecycle()
    val downloadedApkUri by viewModel.downloadedApkUri.collectAsStateWithLifecycle()
    val updateInstallState by viewModel.updateInstallState.collectAsStateWithLifecycle()
    val installedVersion = remember(context) { ReleaseNotes.getInstalledVersion(context) }
    var selectedThemeForSetup by remember { mutableStateOf(themeMode) }
    var selectedLanguageForSetup by remember { mutableStateOf(appLanguage) }

    var clock by remember { mutableStateOf("--:--:--") }
    var date  by remember { mutableStateOf("") }
    LaunchedEffect(timeFormat, showHomeClock) {
        if (!showHomeClock) return@LaunchedEffect
        val tfPattern = if (timeFormat == "24H") "HH:mm:ss" else "hh:mm:ss a"
        val tf = SimpleDateFormat(tfPattern, Locale.US)
        val df = SimpleDateFormat("EEE, MMM d, yyyy", Locale.US)
        while (true) {
            val now = Calendar.getInstance().time
            clock = tf.format(now).uppercase(Locale.US)
            date  = df.format(now)
            delay(1000)
        }
    }


    var hasNotifPerm by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            else true
        )
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasNotifPerm = it }

    // Critical permission state — re-checked on every resume so UI reflects immediately after settings change
    var hasExactAlarm by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                (context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.canScheduleExactAlarms() ?: true
            else true
        )
    }
    val permPrefs = remember { context.getSharedPreferences("alarm_settings", Context.MODE_PRIVATE) }
    var hasFullScreen by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
                (context.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager)?.canUseFullScreenIntent() ?: true
            else true
        )
    }
    var hasOverlay by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(context) else true
        )
    }
    var fullScreenEverGranted by remember {
        mutableStateOf(
            permPrefs.getBoolean("perm_fullscreen_granted_once", false) ||
                hasFullScreen ||
                (isThemeSetupDone && hasExactAlarm && hasOverlay)
        )
    }
    LaunchedEffect(hasFullScreen) {
        if (hasFullScreen && !permPrefs.getBoolean("perm_fullscreen_granted_once", false)) {
            permPrefs.edit().putBoolean("perm_fullscreen_granted_once", true).apply()
            fullScreenEverGranted = true
        }
    }

    // Re-read all permissions on every Activity resume (no force-quit needed)
    val dashLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(dashLifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                hasNotifPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                else true
                hasExactAlarm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                    (context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.canScheduleExactAlarms() ?: true
                else true
                val fsNow = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
                    (context.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager)?.canUseFullScreenIntent() ?: true
                else true
                hasFullScreen = fsNow
                if (fsNow) {
                    permPrefs.edit().putBoolean("perm_fullscreen_granted_once", true).apply()
                    fullScreenEverGranted = true
                }
                hasOverlay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(context) else true
                // Automatically resume pending APK install if user just returned from Unknown App Sources settings
                viewModel.onResumeCheckPendingInstall(context)
            }
        }
        dashLifecycle.addObserver(observer)
        onDispose { dashLifecycle.removeObserver(observer) }
    }

    val nextAlarmText = remember(alarms, timeFormat) {
        val enabled = alarms.filter { it.isEnabled }
        if (enabled.isEmpty()) return@remember "No active alarms"
        val next = enabled.map { it to AlarmScheduler.calculateNextTriggerTime(it) }.minByOrNull { it.second }
        next?.let {
            val diff = it.second - System.currentTimeMillis()
            if (diff > 0) {
                val h = diff / 3_600_000; val m = (diff / 60_000) % 60
                val pattern = if (timeFormat == "24H") "E HH:mm" else "E hh:mm a"
                "Next: ${SimpleDateFormat(pattern, Locale.getDefault()).format(Date(it.second))}  (${h}h ${m}m)"
            } else "Calculating…"
        } ?: "No active alarms"
    }

    if (activeSessions.isNotEmpty()) { RingingScreen(activeSessions = activeSessions, timeFormat = timeFormat); return }

    // ── FIRST LAUNCH SETUP DIALOG (Language & Theme Selection) ──
    // Displayed immediately on fresh install before any permission blocks
    if (!isThemeSetupDone) {
        Dialog(
            onDismissRequest = { /* Force explicit user choice */ },
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = c.surfaceColor,
                border = BorderStroke(1.dp, c.outlineColor),
                modifier = Modifier.fillMaxWidth(0.95f).padding(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(BrandBlue.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Language, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.welcome_title),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = c.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.first_run_subtitle),
                        fontSize = 12.sp,
                        color = c.textSecondary,
                        textAlign = TextAlign.Center,
                        lineHeight = 17.sp
                    )
                    Spacer(Modifier.height(16.dp))

                    // Language Selection Section
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Language, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.select_language),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.textPrimary
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 140.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surfaceVariant)
                            .border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(10.dp))
                            .padding(4.dp)
                    ) {
                        LazyColumn(modifier = Modifier.fillMaxWidth()) {
                            items(LocaleManager.SUPPORTED_LANGUAGES) { lang ->
                                val isLangSel = selectedLanguageForSetup == lang.code
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isLangSel) BrandBlue.copy(alpha = 0.2f) else Color.Transparent)
                                        .clickable {
                                            selectedLanguageForSetup = lang.code
                                            LocaleManager.setLanguage(context, lang.code, restartActivity = false)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(lang.flagEmoji, fontSize = 16.sp)
                                        Spacer(Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                lang.nativeName,
                                                fontSize = 13.sp,
                                                fontWeight = if (isLangSel) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isLangSel) BrandBlue else c.textPrimary
                                            )
                                            if (lang.code.isNotEmpty()) {
                                                Text(
                                                    lang.englishName,
                                                    fontSize = 10.sp,
                                                    color = c.textSecondary
                                                )
                                            }
                                        }
                                    }
                                    if (isLangSel) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    // Theme Selection Section
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Build, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.select_theme),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.textPrimary
                        )
                    }
                    Spacer(Modifier.height(8.dp))

                    // Dark options row
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surfaceVariant).padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            ("Pure Dark" to "🌑") to stringResource(R.string.theme_pure_dark),
                            ("Dark" to "🌙") to stringResource(R.string.theme_dark)
                        ).forEach { (pair, label) ->
                            val (mode, emoji) = pair
                            val isSel = selectedThemeForSetup == mode
                            Box(
                                modifier = Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(8.dp))
                                    .background(if (isSel) Color(0xFF1A1A2E) else Color.Transparent)
                                    .border(BorderStroke(if (isSel) 1.5.dp else 0.dp, if (isSel) BrandBlue else Color.Transparent), RoundedCornerShape(8.dp))
                                    .clickable { selectedThemeForSetup = mode; viewModel.setThemeMode(mode) },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(emoji, fontSize = 12.sp)
                                    Text(label, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = if (isSel) BrandBlue else c.textSecondary)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    // Light options row
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surfaceVariant).padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            ("System" to "⚙️") to stringResource(R.string.theme_system),
                            ("Light" to "☀️") to stringResource(R.string.theme_light)
                        ).forEach { (pair, label) ->
                            val (mode, emoji) = pair
                            val isSel = selectedThemeForSetup == mode
                            Box(
                                modifier = Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(8.dp))
                                    .background(if (isSel) BrandBlue else Color.Transparent)
                                    .clickable { selectedThemeForSetup = mode; viewModel.setThemeMode(mode) },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(emoji, fontSize = 12.sp)
                                    Text(label, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = if (isSel) Color(0xFF003166) else c.textSecondary)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    // Optional F-Droid update preferences at first install
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.surfaceVariant).padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.setting_auto_check_updates_title), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                            Text(stringResource(R.string.setting_auto_check_updates_sub), fontSize = 10.sp, color = c.textSecondary)
                        }
                        Switch(
                            checked = autoCheckUpdates,
                            onCheckedChange = { viewModel.setAutoCheckUpdates(it) },
                            modifier = Modifier.scale(0.85f),
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = BrandBlue)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.surfaceVariant).padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.setting_auto_download_updates_title), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                            Text(stringResource(R.string.setting_auto_download_updates_sub), fontSize = 10.sp, color = c.textSecondary)
                        }
                        Switch(
                            checked = autoDownloadUpdates,
                            onCheckedChange = { viewModel.setAutoDownloadUpdates(it) },
                            modifier = Modifier.scale(0.85f),
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = BrandBlue)
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            viewModel.completeFirstRunSetup(selectedThemeForSetup, selectedLanguageForSetup)
                            LocaleManager.setLanguage(context, selectedLanguageForSetup, restartActivity = true)
                        },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color(0xFF003166)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(stringResource(R.string.save_and_continue), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }

    // ── PERMISSION GATE — block app only on initial setup or when exact alarm / overlay is missing.
    // On Android 14+, USE_FULL_SCREEN_INTENT can be reset/reported false after an app update;
    // once the user has granted it before, do not lock them out of the app after every update.
    val needsFullScreenGate = !hasFullScreen && !fullScreenEverGranted
    val criticalMissing = !hasExactAlarm || needsFullScreenGate || !hasOverlay
    if (criticalMissing) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(c.appBackground)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.Default.Lock,
                contentDescription = null,
                tint = WarningAmber,
                modifier = Modifier.size(64.dp)
            )
            Spacer(Modifier.height(20.dp))
            Text(
                stringResource(R.string.perm_gate_title),
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                color = c.textPrimary
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.perm_gate_desc),
                fontSize = 14.sp,
                color = c.textSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(28.dp))

            if (!hasExactAlarm) {
                PermissionGateItem(
                    icon = Icons.Default.Alarm,
                    title = stringResource(R.string.perm_exact_alarm),
                    description = stringResource(R.string.perm_exact_alarm_sub),
                    onOpenSettings = {
                        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                        else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                        context.startActivity(intent)
                    }
                )
                Spacer(Modifier.height(12.dp))
            }
            if (needsFullScreenGate) {
                PermissionGateItem(
                    icon = Icons.Default.Fullscreen,
                    title = stringResource(R.string.perm_fullscreen),
                    description = stringResource(R.string.perm_fullscreen_sub),
                    onOpenSettings = {
                        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
                            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}"))
                        else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                        context.startActivity(intent)
                    }
                )
                Spacer(Modifier.height(12.dp))
            }
            if (!hasOverlay) {
                PermissionGateItem(
                    icon = Icons.Default.Layers,
                    title = stringResource(R.string.perm_overlay),
                    description = stringResource(R.string.perm_overlay_sub),
                    onOpenSettings = {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                        )
                    }
                )
            }
        }
        return
    }

    // ── WHAT'S NEW SCREEN — shown after every mandatory permission is set, just before home screen ──
    if (isThemeSetupDone && !criticalMissing && showWhatsNew) {
        val wnScrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(c.appBackground)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(BrandBlue.copy(alpha = 0.16f))
                    .border(BorderStroke(1.dp, BrandBlue.copy(alpha = 0.4f)), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Star, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.height(14.dp))
            val latestNotes = remember(installedVersion.versionName) {
                ReleaseNotes.forVersion(installedVersion.versionName)
            }
            Text(
                "What's New in v${installedVersion.versionName}",
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                color = c.textPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Version ${installedVersion.versionName} (${installedVersion.versionCode})",
                fontSize = 13.sp,
                color = c.textSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(18.dp))

            ScrollableFadeBox(
                canScrollForward = wnScrollState.canScrollForward,
                fadeColor = c.appBackground,
                fadeHeight = 72.dp,
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(wnScrollState),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    latestNotes.items.forEach { (emoji, text) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.surfaceColor)
                                .border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(14.dp))
                                .padding(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(emoji, fontSize = 18.sp)
                            Spacer(Modifier.width(12.dp))
                            Text(text, fontSize = 13.sp, color = c.textPrimary, lineHeight = 19.sp)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surfaceColor).border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.setting_auto_check_updates_title), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                    Text(stringResource(R.string.setting_auto_check_updates_sub), fontSize = 10.sp, color = c.textSecondary)
                }
                Switch(
                    checked = autoCheckUpdates,
                    onCheckedChange = { viewModel.setAutoCheckUpdates(it) },
                    modifier = Modifier.scale(0.85f),
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = BrandBlue)
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surfaceColor).border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.setting_auto_download_updates_title), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                    Text(stringResource(R.string.setting_auto_download_updates_sub), fontSize = 10.sp, color = c.textSecondary)
                }
                Switch(
                    checked = autoDownloadUpdates,
                    onCheckedChange = { viewModel.setAutoDownloadUpdates(it) },
                    modifier = Modifier.scale(0.85f),
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = BrandBlue)
                )
            }

            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    viewModel.dismissWhatsNew()
                    if (autoCheckUpdates) viewModel.checkForUpdates(isManual = false)
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color(0xFF003166))
            ) {
                Text(stringResource(R.string.btn_continue), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        return
    }

    var isScrollingContent by remember { mutableStateOf(false) }
    var isBottomBarVisible by remember { mutableStateOf(true) }
    LaunchedEffect(currentTab, showSettings) {
        isBottomBarVisible = true
    }
    // Use onPostScroll so overscroll rebound at the bottom of a list never flips bar visibility or causes jitter.
    val bottomBarNestedScroll = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource
            ): androidx.compose.ui.geometry.Offset {
                if (source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) {
                    if (consumed.y < -12f) {
                        isBottomBarVisible = false
                    } else if (consumed.y > 12f) {
                        isBottomBarVisible = true
                    }
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }

    val navBarInsetBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Constant bottom content padding so hiding/showing the overlay floating island NEVER resizes the scroll viewport.
    val stableContentBottomPadding = navBarInsetBottom + 88.dp

    Box(modifier = Modifier.fillMaxSize().background(c.appBackground)) {
    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(bottomBarNestedScroll),
        containerColor = c.appBackground
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().background(c.appBackground).padding(top = padding.calculateTopPadding()).padding(horizontal = 16.dp)) {
            if (showSettings) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                if (settingsSubpage != null) settingsSubpage = null else showSettings = false
                            }
                            .padding(vertical = 6.dp, horizontal = 4.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.close),
                            tint = BrandBlue,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (settingsSubpage != null) stringResource(R.string.back_to_settings) else stringResource(R.string.settings_title),
                            color = BrandBlue,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                    }
                }
                SettingsPageView(
                    bottomPadding = navBarInsetBottom + 24.dp,
                    themeMode = themeMode,
                    onThemeModeChange = { viewModel.setThemeMode(it) },
                    timeFormat = timeFormat,
                    onTimeFormatChange = { viewModel.setTimeFormat(it) },
                    lightWhiteness = lightWhiteness,
                    onLightWhitenessChange = { viewModel.setLightWhiteness(it) },
                    appLanguage = appLanguage,
                    onLanguageChange = { code ->
                        viewModel.setAppLanguage(code)
                        LocaleManager.setLanguage(context, code, restartActivity = true)
                    },
                    showHomeClock = showHomeClock,
                    onShowHomeClockChange = { viewModel.setShowHomeClock(it) },
                    timerAutoOpenOnFinish = timerAutoOpenOnFinish,
                    onTimerAutoOpenOnFinishChange = { viewModel.setTimerAutoOpenOnFinish(it) },
                    autoCheckUpdates = autoCheckUpdates,
                    onAutoCheckUpdatesChange = { viewModel.setAutoCheckUpdates(it) },
                    autoDownloadUpdates = autoDownloadUpdates,
                    onAutoDownloadUpdatesChange = { viewModel.setAutoDownloadUpdates(it) },
                    updateCheckResult = updateCheckResult,
                    isDownloadingUpdate = isDownloadingUpdate,
                    downloadedApkUri = downloadedApkUri,
                    updateInstallState = updateInstallState,
                    onCheckUpdates = { viewModel.checkForUpdates(isManual = true) },
                    onDownloadUpdate = { info -> viewModel.downloadUpdate(info) },
                    onInstallUpdate = { _ -> viewModel.installDownloadedUpdate(context) },
                    currentSubpage = settingsSubpage,
                    onSubpageChange = { settingsSubpage = it },
                    onScrollingChange = { isScrollingContent = it }
                )
            } else {
            if (showHomeClock) {
                Spacer(modifier = Modifier.height(6.dp))
                Column {
                    Text(clock, fontSize = 24.sp, fontWeight = FontWeight.Black, color = c.textPrimary, fontFamily = FontFamily.Monospace)
                    Text(date,  fontSize = 13.sp, color = c.textSecondary, fontWeight = FontWeight.Medium)
                }
                Spacer(modifier = Modifier.height(4.dp))
            } else {
                Spacer(modifier = Modifier.height(4.dp))
            }

            // Compact Top Bar on Alarms tab (Next alarm badge on left, View Toggle + History + Settings on right)
            if (currentTab == 0) {
                val nextPrefix = stringResource(R.string.next_alarm_prefix)
                val noActiveStr = stringResource(R.string.no_active_alarms)
                val calcStr = stringResource(R.string.calculating)
                val nextAlarmDisplay = remember(alarms, nextPrefix, noActiveStr, calcStr, timeFormat) {
                    val enabled = alarms.filter { it.isEnabled }
                    if (enabled.isEmpty()) return@remember noActiveStr
                    val next = enabled.map { it to AlarmScheduler.calculateNextTriggerTime(it) }.minByOrNull { it.second }
                    next?.let {
                        val diff = it.second - System.currentTimeMillis()
                        if (diff > 0) {
                            val h = diff / 3_600_000; val m = (diff / 60_000) % 60
                            val tf = if (timeFormat == "24H") "E HH:mm" else "E hh:mm a"
                            "${SimpleDateFormat(tf, Locale.getDefault()).format(Date(it.second))} (${h}h ${m}m)"
                        } else calcStr
                    } ?: noActiveStr
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Ultra-compact Next alarm indication (small chip)
                    Row(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (c.isDark) Color(0xFF16233B) else Color(0xFFE8F0FE))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Notifications, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(12.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = nextAlarmDisplay,
                            fontSize = 11.sp,
                            color = if (c.isDark) BrandCyan else BrandBlue,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // View Mode toggle, Alarm History & Settings icon buttons
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = { viewModel.toggleAlarmViewMode() },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = when (alarmViewMode) {
                                    "LIST" -> Icons.AutoMirrored.Filled.List
                                    "GRID" -> Icons.Default.GridView
                                    else -> Icons.Default.ViewAgenda
                                },
                                contentDescription = "Toggle View Mode",
                                tint = c.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { showHistory = true },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.History,
                                contentDescription = "Alarm History",
                                tint = c.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { showSettings = true; settingsSubpage = null },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = stringResource(R.string.nav_settings),
                                tint = c.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                // Fixed Add Alarm button pinned at the top of the Alarms tab while scrolling
                if (!selectionMode) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = { editTarget = null; isDuplicating = false; showAddEdit = true },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color(0xFF003166)),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.fillMaxWidth().height(42.dp).testTag("add_alarm_fab")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.add_alarm_btn), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }

            // Notification banner
            if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF2D1810)).border(BorderStroke(1.dp, WarningAmber.copy(alpha = 0.4f)), RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.notif_off_warning), color = WarningAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text(stringResource(R.string.btn_fix), color = WarningAmber, fontWeight = FontWeight.ExtraBold) }
                }
            }

            // Silent mode info banner (one-time, only on Alarms tab)
            if (!silentBannerDismissed && currentTab == 0) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(SuccessGreen.copy(alpha = 0.1f))
                        .border(BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.35f)), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.Top, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.VolumeOff, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(14.dp).padding(top = 1.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.silent_banner_text),
                            color = SuccessGreen, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp
                        )
                    }
                    IconButton(onClick = { viewModel.dismissSilentBanner() }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close), tint = SuccessGreen, modifier = Modifier.size(14.dp))
                    }
                }
            }

            // Selection bar
            AnimatedVisibility(visible = selectionMode && currentTab == 0, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(10.dp)).background(c.surfaceVariant).padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { selectedIds = emptySet() }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cancel), tint = c.textSecondary, modifier = Modifier.size(16.dp))
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.selected_count, selectedIds.size), color = c.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    val allSel = alarms.isNotEmpty() && selectedIds.containsAll(alarms.map { it.id })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { selectedIds = if (allSel) emptySet() else alarms.map { it.id }.toSet() }) {
                            Text(if (allSel) stringResource(R.string.select_none) else stringResource(R.string.select_all), color = BrandBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Button(onClick = { selectedIds.forEach { id -> alarms.find { it.id == id }?.let { viewModel.deleteAlarm(it) } }; selectedIds = emptySet() },
                            colors = ButtonDefaults.buttonColors(containerColor = DeleteRed),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), shape = RoundedCornerShape(8.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.delete), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (currentTab == 0) {
                AlarmGroupsRow(
                    groups = groups,
                    alarms = alarms,
                    onGroupClick = { group -> selectedGroupId = group.id },
                    onCreateGroup = { name -> viewModel.createGroup(name) },
                    onToggleGroup = { group, enable -> viewModel.toggleGroupAlarms(group.id, enable) },
                    onImportAlarms = { imported -> imported.forEach { viewModel.addAlarm(it) } }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Tab content
            AnimatedContent(
                targetState = currentTab,
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally(animationSpec = tween(260)) { width -> if (forward) width else -width } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(animationSpec = tween(260)) { width -> if (forward) -width else width } + fadeOut(tween(180)))
                },
                label = "tabs"
            ) { tab ->
                when (tab) {
                    0 -> {
                        val ungroupedAlarms = remember(alarms) { alarms.filter { it.groupId == null } }
                        if (ungroupedAlarms.isEmpty()) {
                            if (groups.isNotEmpty() && alarms.isNotEmpty()) {
                                EmptyStateView(Icons.Default.Folder, "All Alarms Are in Groups", "Tap a group above to view or manage its alarms.")
                            } else {
                                EmptyStateView(Icons.Default.Notifications, stringResource(R.string.no_alarms_yet), stringResource(R.string.no_alarms_hint))
                            }
                        } else {
                            val alarmsListState = rememberLazyListState()
                            val alarmsGridState = rememberLazyGridState()
                            LaunchedEffect(alarmsListState.isScrollInProgress, alarmsGridState.isScrollInProgress, alarmViewMode) {
                                isScrollingContent = if (alarmViewMode == "GRID") {
                                    alarmsGridState.isScrollInProgress
                                } else {
                                    alarmsListState.isScrollInProgress
                                }
                            }
                            ScrollableFadeBox(
                                canScrollForward = if (alarmViewMode == "GRID") alarmsGridState.canScrollForward else alarmsListState.canScrollForward,
                                fadeColor = c.appBackground,
                                fadeHeight = 96.dp,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                if (alarmViewMode == "GRID") {
                                    LazyVerticalGrid(
                                        columns = GridCells.Fixed(2),
                                        state = alarmsGridState,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(bottom = stableContentBottomPadding)
                                    ) {
                                        items(ungroupedAlarms, key = { it.id }) { alarm ->
                                            val isSel = selectedIds.contains(alarm.id)
                                            AlarmGridItem(
                                                alarm = alarm, isSelected = isSel, isSelectionMode = selectionMode,
                                                timeFormat = timeFormat,
                                                onToggle = { if (!selectionMode) requestToggleAlarm(alarm) },
                                                onEdit = { editTarget = alarm; isDuplicating = false; showAddEdit = true },
                                                onDuplicate = { editTarget = alarm; isDuplicating = true; showAddEdit = true },
                                                onDelete = { viewModel.deleteAlarm(alarm) },
                                                onLongPress = { selectedIds = selectedIds + alarm.id },
                                                onSelectToggle = { selectedIds = if (isSel) selectedIds - alarm.id else selectedIds + alarm.id }
                                            )
                                        }
                                    }
                                } else {
                                    LazyColumn(
                                        state = alarmsListState,
                                        verticalArrangement = Arrangement.spacedBy(if (alarmViewMode == "LIST") 6.dp else 10.dp),
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(bottom = stableContentBottomPadding)
                                    ) {
                                        items(ungroupedAlarms, key = { it.id }) { alarm ->
                                            val isSel = selectedIds.contains(alarm.id)
                                            if (alarmViewMode == "LIST") {
                                                AlarmListItem(
                                                    alarm = alarm, isSelected = isSel, isSelectionMode = selectionMode,
                                                    timeFormat = timeFormat,
                                                    onToggle = { if (!selectionMode) requestToggleAlarm(alarm) },
                                                    onEdit = { editTarget = alarm; isDuplicating = false; showAddEdit = true },
                                                    onDuplicate = { editTarget = alarm; isDuplicating = true; showAddEdit = true },
                                                    onDelete = { viewModel.deleteAlarm(alarm) },
                                                    onPlayPreview = { viewModel.previewSound(alarm.soundPreset, alarm.volume) },
                                                    onLongPress = { selectedIds = selectedIds + alarm.id },
                                                    onSelectToggle = { selectedIds = if (isSel) selectedIds - alarm.id else selectedIds + alarm.id }
                                                )
                                            } else {
                                                AlarmCard(
                                                    alarm = alarm, isSelected = isSel, isSelectionMode = selectionMode,
                                                    timeFormat = timeFormat,
                                                    onToggle = { if (!selectionMode) requestToggleAlarm(alarm) },
                                                    onEdit = { editTarget = alarm; isDuplicating = false; showAddEdit = true },
                                                    onDuplicate = { editTarget = alarm; isDuplicating = true; showAddEdit = true },
                                                    onDelete = { viewModel.deleteAlarm(alarm) },
                                                    onSkip = { skipTarget = alarm },
                                                    onPlayPreview = { viewModel.previewSound(alarm.soundPreset, alarm.volume) },
                                                    onLongPress = { selectedIds = selectedIds + alarm.id },
                                                    onSelectToggle = { selectedIds = if (isSel) selectedIds - alarm.id else selectedIds + alarm.id }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    1 -> {
                        TimerScreen(
                            bottomPadding = stableContentBottomPadding,
                            isCompactView = timerCompactView,
                            onToggleCompactView = { viewModel.toggleTimerCompactView() },
                            onOpenSettings = { showSettings = true; settingsSubpage = null },
                            onScrollingChange = { isScrollingContent = it }
                        )
                    }
                    2 -> {
                        StopwatchScreen(
                            bottomPadding = stableContentBottomPadding,
                            onOpenSettings = { showSettings = true; settingsSubpage = null },
                            onScrollingChange = { isScrollingContent = it }
                        )
                    }
                    3 -> {
                        WorldClockScreen(
                            homeZone = homeWorldZone,
                            hasCustomHomeZone = hasCustomHomeZone,
                            selectedZones = selectedWorldZones,
                            timeFormat = timeFormat,
                            bottomPadding = stableContentBottomPadding,
                            onSetHomeZone = { viewModel.setHomeWorldZone(it) },
                            onResetHomeZone = { viewModel.resetHomeWorldZoneToDevice() },
                            onAddSelectedZone = { viewModel.addSelectedWorldZone(it) },
                            onRemoveSelectedZone = { viewModel.removeSelectedWorldZone(it) },
                            onPromoteSelectedZone = { viewModel.promoteSelectedWorldZone(it) },
                            onOpenSettings = { showSettings = true; settingsSubpage = null },
                            onScrollingChange = { isScrollingContent = it }
                        )
                    }
                }
            }
            }
        }
    }

    // Overlay floating island bar (does NOT change Scaffold content padding -> zero scroll jerk!)
    if (!showSettings) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            AnimatedVisibility(
                visible = isBottomBarVisible,
                enter = slideInVertically(initialOffsetY = { it * 2 }) + fadeIn(tween(220)),
                exit = slideOutVertically(targetOffsetY = { it * 2 }) + fadeOut(tween(180))
            ) {
                Surface(
                    shape = CircleShape,
                    color = c.surfaceColor.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, c.outlineColor.copy(alpha = 0.85f)),
                    shadowElevation = 10.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BottomTab(stringResource(R.string.nav_alarms),      Icons.Default.Notifications, currentTab == 0) { currentTab = 0 }
                        BottomTab(stringResource(R.string.nav_timer),       Icons.Default.Timer,         currentTab == 1) { currentTab = 1 }
                        BottomTab(stringResource(R.string.nav_stopwatch),   Icons.Default.AccessTime,    currentTab == 2) { currentTab = 2 }
                        BottomTab(stringResource(R.string.nav_world_clock), Icons.Default.Public,        currentTab == 3) { currentTab = 3 }
                    }
                }
            }
        }
    }
    } // end root overlay Box

    if (showAddEdit) {
        AlarmAddEditDialog(
            alarm = editTarget,
            isDuplicate = isDuplicating,
            timeFormat = timeFormat,
            existingAlarms = alarms,
            lastCustomTrackUri = if (editTarget == null && !isDuplicating) lastCustomTrackUri else "",
            onDismiss = { viewModel.stopPreview(); showAddEdit = false; isDuplicating = false },
            onSave = { a -> viewModel.stopPreview(); if (editTarget == null || isDuplicating) viewModel.addAlarm(a) else viewModel.updateAlarm(a); showAddEdit = false; isDuplicating = false },
            onPlayPreview = { s, v -> viewModel.previewSound(s, v) },
            onStopPreview = { viewModel.stopPreview() },
            onTrackPicked = { uri -> viewModel.setLastCustomTrackUri(uri) }
        )
    }

    // Global F-Droid Update Prompt Dialog
    if (showUpdatePrompt && (
            updateInstallState !is UpdateInstallState.Idle ||
                downloadedApkUri != null ||
                updateCheckResult is UpdateCheckResult.UpdateAvailable
            )
    ) {
        val availInfo = (updateCheckResult as? UpdateCheckResult.UpdateAvailable)?.info
            ?: when (val st = updateInstallState) {
                is UpdateInstallState.ReadyToInstall -> st.info
                is UpdateInstallState.WaitingForPermission -> st.info
                is UpdateInstallState.Installing -> st.info
                else -> null
            }
        val dialogTitle = when (updateInstallState) {
            is UpdateInstallState.ReadyToInstall -> "Update Ready to Install"
            is UpdateInstallState.WaitingForPermission -> "Permission Required to Install"
            is UpdateInstallState.Downloading -> "Downloading Update…"
            is UpdateInstallState.Error -> "Update Error"
            else -> if (downloadedApkUri != null) stringResource(R.string.update_ready_title)
                    else stringResource(R.string.update_available_title)
        }
        AlertDialog(
            onDismissRequest = { viewModel.dismissUpdatePrompt() },
            containerColor = c.surfaceColor,
            title = {
                Text(
                    text = dialogTitle,
                    fontWeight = FontWeight.ExtraBold,
                    color = c.textPrimary,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Version & Source Metadata Card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surfaceVariant.copy(alpha = 0.6f))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "Installed: v${installedVersion.versionName} (${installedVersion.versionCode})",
                            fontSize = 12.sp,
                            color = c.textSecondary
                        )
                        if (availInfo != null) {
                            Text(
                                "Latest: v${availInfo.latestVersionName} (${availInfo.latestVersionCode})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = SuccessGreen
                            )
                            Text(
                                "Source: ${availInfo.source}",
                                fontSize = 11.sp,
                                color = c.textSecondary
                            )
                        }
                    }

                    when (val st = updateInstallState) {
                        is UpdateInstallState.Downloading -> {
                            if (st.progressPercent in 0..100) {
                                LinearProgressIndicator(
                                    progress = { st.progressPercent / 100f },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = BrandBlue
                                )
                                Text(
                                    "${st.statusText} (${st.progressPercent}%)",
                                    fontSize = 12.sp,
                                    color = BrandBlue,
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = BrandBlue)
                                Text(st.statusText, fontSize = 12.sp, color = BrandBlue, fontWeight = FontWeight.Bold)
                            }
                        }
                        is UpdateInstallState.ReadyToInstall -> {
                            Text(
                                "APK verified and ready to install. No app restart needed.",
                                fontSize = 12.sp,
                                color = SuccessGreen,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        is UpdateInstallState.WaitingForPermission -> {
                            Text(
                                "Android requires 'Install unknown apps' permission to install updates downloaded outside F-Droid. " +
                                    "After enabling it in Settings, return here and installation will resume automatically.",
                                fontSize = 12.sp,
                                color = c.textPrimary
                            )
                        }
                        is UpdateInstallState.Error -> {
                            Text(st.message, fontSize = 12.sp, color = DeleteRed, fontWeight = FontWeight.Medium)
                        }
                        else -> {
                            if (availInfo != null) {
                                Text(
                                    stringResource(R.string.update_available_msg, availInfo.latestVersionName),
                                    fontSize = 13.sp,
                                    color = c.textSecondary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                when (updateInstallState) {
                    is UpdateInstallState.ReadyToInstall -> {
                        Button(
                            onClick = { viewModel.installDownloadedUpdate(context) },
                            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = Color.White)
                        ) {
                            Text(stringResource(R.string.btn_install_now), fontWeight = FontWeight.Bold)
                        }
                    }
                    is UpdateInstallState.WaitingForPermission -> {
                        Button(
                            onClick = {
                                if (AppUpdateManager.canInstallPackages(context)) {
                                    viewModel.installDownloadedUpdate(context)
                                } else {
                                    AppUpdateManager.openInstallPermissionSettings(context)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color(0xFF003166))
                        ) {
                            Text(
                                if (AppUpdateManager.canInstallPackages(context)) "Install Now" else "Allow & Install",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    is UpdateInstallState.Downloading -> {}
                    is UpdateInstallState.Error -> {
                        if (availInfo != null) {
                            Button(
                                onClick = { viewModel.downloadUpdate(availInfo) },
                                colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color(0xFF003166))
                            ) {
                                Text("Retry Download", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    else -> {
                        if (availInfo != null) {
                            Button(
                                onClick = { viewModel.downloadUpdate(availInfo) },
                                colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color(0xFF003166))
                            ) {
                                Text(stringResource(R.string.btn_download), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (availInfo != null) {
                        TextButton(onClick = { AppUpdateManager.openFDroidPage(context, availInfo.fdroidPageUrl) }) {
                            Text("Open in F-Droid", color = BrandBlue, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                    TextButton(onClick = { viewModel.dismissUpdatePrompt() }) {
                        Text(stringResource(R.string.btn_later), color = c.textSecondary, fontSize = 12.sp)
                    }
                }
            }
        )
    }

    skipTarget?.let { target ->
        val latestTarget = alarms.find { it.id == target.id } ?: target
        SkipOccurrencesDialog(
            alarm = latestTarget,
            timeFormat = timeFormat,
            onDismiss = { skipTarget = null },
            onConfirmSkip = { dateKeys -> viewModel.skipAlarmOccurrences(latestTarget, dateKeys) },
            onUnskipDate = { key -> viewModel.unskipAlarmDate(latestTarget, key) },
            onClearAllSkips = { viewModel.clearSkippedDates(latestTarget) }
        )
    }

    // History bottom sheet
    val activeGroup = selectedGroupId?.let { gid -> groups.find { it.id == gid } }
    if (activeGroup != null) {
        GroupDetailsPage(
            group = activeGroup,
            allAlarms = alarms,
            allGroups = groups,
            timeFormat = timeFormat,
            onBack = { selectedGroupId = null },
            onRenameGroup = { g, newName -> viewModel.updateGroup(g.copy(name = newName)) },
            onDeleteGroup = { g -> viewModel.deleteGroup(g) },
            onToggleGroupAlarms = { gid, enable -> viewModel.toggleGroupAlarms(gid, enable) },
            onSaveGroupSettings = { updatedGroup, applyToExisting ->
                viewModel.updateGroup(updatedGroup)
                if (applyToExisting) {
                    viewModel.applyGroupSettingsToAlarms(updatedGroup)
                }
            },
            onToggleAlarm = { alarm -> requestToggleAlarm(alarm) },
            onEditAlarm = { alarm ->
                editTarget = alarm
                isDuplicating = false
                showAddEdit = true
            },
            onMoveAlarmsToGroup = { ids, targetGroupId -> viewModel.moveAlarmsToGroup(ids, targetGroupId) },
            onBulkUpdateAlarms = { ids, transform -> viewModel.bulkUpdateAlarms(ids, transform) },
            onBulkDeleteAlarms = { ids -> viewModel.bulkDeleteAlarms(ids) }
        )
    }

    turnOffTarget?.let { alarm ->
        val c2 = LocalAppColors.current
        val upcoming = remember(alarm) {
            AlarmScheduler.calculateUpcomingOccurrences(alarm, count = 2, includeSkipped = false)
        }
        val nextMillis = upcoming.getOrNull(0)
        val afterNextMillis = upcoming.getOrNull(1)
        val dateFmt = remember { SimpleDateFormat("EEE, MMM d", Locale.getDefault()) }
        val timeFmt = remember(timeFormat) {
            SimpleDateFormat(if (timeFormat == "24H") "HH:mm" else "h:mm a", Locale.getDefault())
        }
        AlertDialog(
            onDismissRequest = { turnOffTarget = null },
            containerColor = c2.surfaceColor,
            shape = RoundedCornerShape(18.dp),
            title = {
                Text(
                    "Turn off alarm?",
                    color = c2.textPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${alarm.label.ifBlank { "Alarm" }} (${timeFmt.format(Date(nextMillis ?: System.currentTimeMillis()))})",
                        color = c2.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    val skipDesc = if (nextMillis != null && afterNextMillis != null) {
                        "Skip ${dateFmt.format(Date(nextMillis))} only. It will automatically turn back on for ${dateFmt.format(Date(afterNextMillis))}."
                    } else {
                        "Skip just the next occurrence and keep the alarm enabled for future occurrences."
                    }
                    Text(skipDesc, color = c2.textSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = {
                            if (nextMillis != null) {
                                viewModel.skipAlarmOccurrences(alarm, setOf(AlarmScheduler.dateKey(nextMillis)))
                            }
                            turnOffTarget = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color(0xFF003166))
                    ) {
                        Text("Turn Back On Next Time", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.toggleAlarm(alarm)
                            turnOffTarget = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, DeleteRed.copy(alpha = 0.5f))
                    ) {
                        Text("Turn Off Completely", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = DeleteRed)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { turnOffTarget = null }) {
                    Text(stringResource(R.string.cancel), color = c2.textSecondary, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showHistory) {
        val c2 = LocalAppColors.current
        Dialog(onDismissRequest = { showHistory = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                modifier = Modifier.fillMaxWidth(0.96f).fillMaxHeight(0.82f),
                shape = RoundedCornerShape(20.dp), color = c2.surfaceColor, border = BorderStroke(1.dp, c2.outlineColor)
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.alarm_history_title), color = c2.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (logs.isNotEmpty()) {
                                TextButton(onClick = { viewModel.clearLogs() }) {
                                    Icon(Icons.Default.Delete, contentDescription = null, tint = DeleteRed, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.clear), color = DeleteRed, fontWeight = FontWeight.Bold)
                                }
                            }
                            IconButton(onClick = { showHistory = false }) { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close), tint = c2.textSecondary) }
                        }
                    }
                    HorizontalDivider(color = c2.outlineColor, modifier = Modifier.padding(vertical = 8.dp))
                    if (logs.isEmpty()) {
                        EmptyStateView(Icons.AutoMirrored.Filled.List, stringResource(R.string.no_history_title), stringResource(R.string.no_history_desc))
                    } else {
                        val existingAlarmIds = remember(alarms) { alarms.map { it.id }.toSet() }
                        val historyListState = rememberLazyListState()
                        ScrollableFadeBox(
                            canScrollForward = historyListState.canScrollForward,
                            fadeColor = c2.surfaceColor,
                            fadeHeight = 44.dp,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            LazyColumn(state = historyListState, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                                items(logs, key = { it.id }) { log ->
                                    LogItem(log, timeFormat, isDeleted = log.alarmId !in existingAlarmIds)
                                }
                            }
                        }
                    }
                }
            }
        }
    }


}

// ════════════════════════════════════════════════════════
//  BOTTOM TAB (Icon-Only Island Pillar) & SCROLL FADE
// ════════════════════════════════════════════════════════
@Composable
private fun BottomTab(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Box(
        modifier = Modifier
            .width(52.dp)
            .height(40.dp)
            .clip(CircleShape)
            .background(if (selected) BrandBlue.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) BrandBlue else c.textDisabled,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun ScrollableFadeBox(
    canScrollForward: Boolean,
    fadeColor: Color,
    fadeHeight: androidx.compose.ui.unit.Dp = 84.dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val fadeAlpha by animateFloatAsState(
        targetValue = if (canScrollForward) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "scroll_fade_alpha"
    )
    Box(modifier = modifier) {
        content()
        if (fadeAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(fadeHeight)
                    .graphicsLayer { alpha = fadeAlpha }
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                fadeColor.copy(alpha = 0.38f),
                                fadeColor.copy(alpha = 0.80f),
                                fadeColor.copy(alpha = 0.98f)
                            )
                        )
                    )
            )
        }
    }
}

// ════════════════════════════════════════════════════════
//  RECURRENCE HELPERS
// ════════════════════════════════════════════════════════
private fun getOrdinalSuffix(n: Int): String {
    return when {
        n % 100 in 11..13 -> "${n}th"
        n % 10 == 1 -> "${n}st"
        n % 10 == 2 -> "${n}nd"
        n % 10 == 3 -> "${n}rd"
        else -> "${n}th"
    }
}

private fun getOrdinalWord(ord: Int): String {
    return when (ord) {
        1 -> "1st"
        2 -> "2nd"
        3 -> "3rd"
        4 -> "4th"
        5 -> "5th"
        -1 -> "Last"
        else -> "${ord}th"
    }
}

private fun getWeekdayName(dayOfWeek: Int): String {
    return when (dayOfWeek) {
        Calendar.MONDAY -> "Monday"
        Calendar.TUESDAY -> "Tuesday"
        Calendar.WEDNESDAY -> "Wednesday"
        Calendar.THURSDAY -> "Thursday"
        Calendar.FRIDAY -> "Friday"
        Calendar.SATURDAY -> "Saturday"
        Calendar.SUNDAY -> "Sunday"
        else -> "Day"
    }
}

private fun getWeekdayShortName(dayOfWeek: Int): String {
    return when (dayOfWeek) {
        Calendar.MONDAY -> "Mon"
        Calendar.TUESDAY -> "Tue"
        Calendar.WEDNESDAY -> "Wed"
        Calendar.THURSDAY -> "Thu"
        Calendar.FRIDAY -> "Fri"
        Calendar.SATURDAY -> "Sat"
        Calendar.SUNDAY -> "Sun"
        else -> "Day"
    }
}

private val monthNames = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December"
)

private val monthShortNames = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
)

@Composable
private fun RecurrenceOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val c = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accentColor.copy(alpha = 0.12f) else c.surfaceVariant)
            .border(BorderStroke(1.dp, if (selected) accentColor else c.outlineColor), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = accentColor, unselectedColor = c.textDisabled)
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (selected) c.textPrimary else c.textSecondary)
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, fontSize = 11.sp, color = c.textDisabled)
            }
        }
    }
}

// ════════════════════════════════════════════════════════
//  ALARM SCHEDULE DESCRIPTION HELPER
// ════════════════════════════════════════════════════════
@Composable
fun getAlarmScheduleDescription(alarm: Alarm): String {
    return when (alarm.alarmType) {
        "ONCE" -> stringResource(R.string.sched_one_off)
        "DAILY" -> {
            if (alarm.cyclicIntervalDays <= 1) stringResource(R.string.sched_daily)
            else stringResource(R.string.sched_cyclic_prefix, alarm.cyclicIntervalDays)
        }
        "CYCLIC" -> stringResource(R.string.sched_cyclic_prefix, alarm.cyclicIntervalDays)
        "WEEKLY" -> {
            val d = alarm.getWeeklyDaysSet()
            val mo = stringResource(R.string.day_mo)
            val tu = stringResource(R.string.day_tu)
            val we = stringResource(R.string.day_we)
            val th = stringResource(R.string.day_th)
            val fr = stringResource(R.string.day_fr)
            val sa = stringResource(R.string.day_sa)
            val su = stringResource(R.string.day_su)
            val baseStr = when {
                d.isEmpty() -> stringResource(R.string.sched_one_off)
                d.size == 7 -> stringResource(R.string.sched_daily)
                d.size == 5 && !d.contains(6) && !d.contains(7) -> stringResource(R.string.sched_mon_fri)
                d.size == 2 && d.contains(6) && d.contains(7)   -> stringResource(R.string.sched_weekends)
                else -> listOf(mo, tu, we, th, fr, sa, su).let { n -> d.sorted().joinToString(" · ") { n[it - 1] } }
            }
            if (alarm.recurrenceInterval > 1 && d.isNotEmpty()) {
                "${stringResource(R.string.every_n_weeks_badge, alarm.recurrenceInterval)} · $baseStr"
            } else baseStr
        }
        "MONTHLY" -> {
            val baseCal = Calendar.getInstance().apply { timeInMillis = alarm.cyclicStartDate }
            val prefix = if (alarm.recurrenceInterval > 1) stringResource(R.string.every_n_months_badge, alarm.recurrenceInterval) else "MONTHLY"
            when (alarm.recurrenceSubtype) {
                "DAY_OF_WEEK" -> {
                    val ord = if (alarm.monthlyDayOrdinal != 0) alarm.monthlyDayOrdinal else ((baseCal.get(Calendar.DAY_OF_MONTH) - 1) / 7 + 1)
                    val dow = if (alarm.monthlyDayOfWeek != 0) alarm.monthlyDayOfWeek else baseCal.get(Calendar.DAY_OF_WEEK)
                    "$prefix · ${getOrdinalWord(ord)} ${getWeekdayShortName(dow)}"
                }
                "SELECTED_DATES" -> {
                    val dates = alarm.getMonthlyDatesSet().sorted()
                    if (dates.isEmpty()) "$prefix · ${getOrdinalSuffix(baseCal.get(Calendar.DAY_OF_MONTH))}"
                    else "$prefix · ${dates.joinToString(",")}"
                }
                else -> {
                    val day = alarm.monthlyDates.toIntOrNull() ?: baseCal.get(Calendar.DAY_OF_MONTH)
                    "$prefix · ${getOrdinalSuffix(day)}"
                }
            }
        }
        "YEARLY" -> {
            val baseCal = Calendar.getInstance().apply { timeInMillis = alarm.cyclicStartDate }
            val mName = monthShortNames[baseCal.get(Calendar.MONTH)]
            val prefix = if (alarm.recurrenceInterval > 1) stringResource(R.string.every_n_years_badge, alarm.recurrenceInterval) else "YEARLY"
            when (alarm.recurrenceSubtype) {
                "DAY_OF_WEEK" -> {
                    val ord = if (alarm.monthlyDayOrdinal != 0) alarm.monthlyDayOrdinal else ((baseCal.get(Calendar.DAY_OF_MONTH) - 1) / 7 + 1)
                    val dow = if (alarm.monthlyDayOfWeek != 0) alarm.monthlyDayOfWeek else baseCal.get(Calendar.DAY_OF_WEEK)
                    "$prefix · ${getOrdinalWord(ord)} ${getWeekdayShortName(dow)} of $mName"
                }
                "SELECTED_MONTHS" -> {
                    val months = alarm.getYearlyMonthsSet().sorted()
                    val mStr = if (months.isEmpty()) mName else months.joinToString(",") { monthShortNames[it - 1] }
                    "$prefix · ${getOrdinalSuffix(baseCal.get(Calendar.DAY_OF_MONTH))} ($mStr)"
                }
                else -> {
                    val day = alarm.monthlyDates.toIntOrNull() ?: baseCal.get(Calendar.DAY_OF_MONTH)
                    "$prefix · $day $mName"
                }
            }
        }
        else -> stringResource(R.string.sched_daily)
    }
}

// ════════════════════════════════════════════════════════
//  COMPACT ALARM CARD
// ════════════════════════════════════════════════════════
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun AlarmCard(
    alarm: Alarm, isSelected: Boolean, isSelectionMode: Boolean,
    timeFormat: String = "12H",
    onToggle: () -> Unit, onEdit: () -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit,
    onPlayPreview: () -> Unit, onLongPress: () -> Unit, onSelectToggle: () -> Unit,
    onSkip: () -> Unit = {}
) {
    val isCyclic   = alarm.alarmType == "CYCLIC" || alarm.alarmType == "DAILY"
    val isMonthly  = alarm.alarmType == "MONTHLY"
    val isYearly   = alarm.alarmType == "YEARLY"
    val isOnce     = alarm.alarmType == "ONCE" || alarm.isOneOff
    val c          = LocalAppColors.current
    val tintAmt    = if (c.isDark) 0.14f else 0.10f
    val cardBg     = when {
        isYearly  -> lerp(c.surfaceColor, Color(0xFF10B981), tintAmt)
        isMonthly -> lerp(c.surfaceColor, Color(0xFFFF9800), tintAmt)
        isOnce    -> lerp(c.surfaceColor, Color(0xFF00B4D8), tintAmt)
        isCyclic  -> c.cyclicCardBg
        else      -> c.weeklyCardBg
    }
    val cardBorder = when {
        isYearly  -> Color(0xFF10B981).copy(alpha = 0.35f)
        isMonthly -> Color(0xFFFF9800).copy(alpha = 0.35f)
        isOnce    -> Color(0xFF00B4D8).copy(alpha = 0.35f)
        isCyclic  -> c.cyclicCardBorder
        else      -> c.weeklyCardBorder
    }
    val accent     = when { isYearly -> Color(0xFF10B981); isMonthly -> Color(0xFFFF9800); isOnce -> Color(0xFF00B4D8); isCyclic -> CyclicAccent; else -> WeeklyAccent }
    val timeCol    = when { isYearly -> Color(0xFF10B981); isMonthly -> Color(0xFFFF9800); isOnce -> Color(0xFF00B4D8); isCyclic -> c.cyclicTimeColor; else -> c.weeklyTimeColor }
    val soundChipBg = lerp(cardBg, accent, if (c.isDark) 0.32f else 0.22f)
    val alpha      = if (alarm.isEnabled) 1f else 0.4f

    val is24H       = timeFormat == "24H"
    val displayHour = if (is24H) alarm.hour else when { alarm.hour == 0 -> 12; alarm.hour > 12 -> alarm.hour - 12; else -> alarm.hour }
    val ampm        = if (is24H) "" else if (alarm.hour >= 12) "PM" else "AM"
    val timeStr     = String.format("%02d:%02d", displayHour, alarm.minute)
    val headerText  = getAlarmScheduleDescription(alarm)

    Card(
        modifier = Modifier.fillMaxWidth()
            .shadow(if (alarm.isEnabled) 3.dp else 0.dp, RoundedCornerShape(14.dp))
            .combinedClickable(onClick = { if (isSelectionMode) onSelectToggle() else onEdit() }, onLongClick = onLongPress),
        colors = CardDefaults.cardColors(containerColor = if (isSelected) accent.copy(alpha = 0.18f) else cardBg),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (isSelected) accent else cardBorder)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {

            // Badge + switch row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(accent.copy(alpha = 0.18f)).padding(horizontal = 7.dp, vertical = 2.dp)) {
                        Text(headerText, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = accent.copy(alpha = alpha), letterSpacing = 0.6.sp)
                    }
                    Box(modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(c.surfaceVariant).padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Text("💤 ${alarm.snoozeMinutes}m", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.textSecondary.copy(alpha = alpha))
                    }
                    if (alarm.wakeUpAssuranceEnabled) {
                        val badgeEmoji = when (alarm.wakeUpChallengeType) {
                            com.example.data.WakeUpSession.CHALLENGE_QR -> "📷 QR"
                            com.example.data.WakeUpSession.CHALLENGE_STEPS -> "🚶 ${alarm.wakeUpStepsTarget}"
                            else -> "🧮 ${alarm.wakeUpMathCount}"
                        }
                        Box(modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(BrandGreen.copy(alpha = 0.16f)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                            Text("🛡 $badgeEmoji", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = BrandGreen.copy(alpha = alpha))
                        }
                    }
                }
                if (isSelectionMode) {
                    Checkbox(checked = isSelected, onCheckedChange = { onSelectToggle() },
                        colors = CheckboxDefaults.colors(checkedColor = accent, uncheckedColor = c.textDisabled))
                } else {
                    Switch(checked = alarm.isEnabled, onCheckedChange = { onToggle() },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent, uncheckedThumbColor = c.textDisabled, uncheckedTrackColor = c.surfaceVariant),
                        modifier = Modifier.scale(0.9f).testTag("alarm_switch_${alarm.id}"))
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Time + sound pill row
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text(timeStr, fontSize = 36.sp, fontWeight = FontWeight.Black, color = timeCol.copy(alpha = alpha), fontFamily = FontFamily.Monospace, lineHeight = 36.sp)
                if (!is24H) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(ampm, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = accent.copy(alpha = alpha), modifier = Modifier.padding(bottom = 4.dp))
                }
                Spacer(modifier = Modifier.weight(1f))
                if (!isSelectionMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Bottom)
                            .clip(RoundedCornerShape(6.dp))
                            .background(soundChipBg)
                            .border(BorderStroke(1.dp, accent.copy(alpha = 0.55f)), RoundedCornerShape(6.dp))
                            .clickable { onPlayPreview() }
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Preview", tint = accent.copy(alpha = alpha), modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(alarm.soundPreset.take(12), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.textPrimary.copy(alpha = alpha))
                        }
                    }
                }
            }

            // Label + skipped badge
            if (alarm.label.isNotEmpty() || alarm.hasSkippedDates) {
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (alarm.label.isNotEmpty()) {
                        Text(
                            alarm.label,
                            fontSize = 12.sp,
                            color = c.textSecondary.copy(alpha = alpha),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    if (alarm.hasSkippedDates) {
                        val skippedCount = alarm.getSkippedDatesSet().size
                        Text(
                            "$skippedCount skipped",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFFF9800),
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFFFF9800).copy(alpha = 0.16f))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            if (!isSelectionMode) {
                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(color = cardBorder)
                Spacer(modifier = Modifier.height(6.dp))

                // Compact Skip (for recurring) + Duplicate + Edit + Delete buttons
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (alarm.isRecurring) {
                        Button(onClick = onSkip, modifier = Modifier.weight(1f).height(32.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF9800).copy(alpha = 0.16f), contentColor = Color(0xFFFF9800)),
                            shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            elevation = ButtonDefaults.buttonElevation(0.dp)) {
                            Icon(Icons.Default.EventBusy, contentDescription = "Skip", modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Skip", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Button(onClick = onDuplicate, modifier = Modifier.weight(1f).height(32.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent.copy(alpha = 0.15f), contentColor = accent),
                        shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp)) {
                        Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.duplicate), modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.duplicate), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Button(onClick = onEdit, modifier = Modifier.weight(1f).height(32.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent.copy(alpha = 0.2f), contentColor = accent),
                        shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.edit), modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.edit), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(onClick = onDelete, modifier = Modifier.weight(1f).height(32.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DeleteRed.copy(alpha = 0.18f), contentColor = DeleteRed),
                        shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete), modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.delete), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// ════════════════════════════════════════════════════════
//  COMPACT ALARM LIST ITEM (LIST VIEW)
// ════════════════════════════════════════════════════════
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun AlarmListItem(
    alarm: Alarm, isSelected: Boolean, isSelectionMode: Boolean,
    timeFormat: String = "12H",
    onToggle: () -> Unit, onEdit: () -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit,
    onPlayPreview: () -> Unit = {}, onLongPress: () -> Unit, onSelectToggle: () -> Unit
) {
    val isCyclic   = alarm.alarmType == "CYCLIC" || alarm.alarmType == "DAILY"
    val isMonthly  = alarm.alarmType == "MONTHLY"
    val isYearly   = alarm.alarmType == "YEARLY"
    val isOnce     = alarm.alarmType == "ONCE" || alarm.isOneOff
    val c          = LocalAppColors.current
    val tintAmt    = if (c.isDark) 0.14f else 0.10f
    val cardBg     = when {
        isYearly  -> lerp(c.surfaceColor, Color(0xFF10B981), tintAmt)
        isMonthly -> lerp(c.surfaceColor, Color(0xFFFF9800), tintAmt)
        isOnce    -> lerp(c.surfaceColor, Color(0xFF00B4D8), tintAmt)
        isCyclic  -> c.cyclicCardBg
        else      -> c.weeklyCardBg
    }
    val cardBorder = when {
        isYearly  -> Color(0xFF10B981).copy(alpha = 0.35f)
        isMonthly -> Color(0xFFFF9800).copy(alpha = 0.35f)
        isOnce    -> Color(0xFF00B4D8).copy(alpha = 0.35f)
        isCyclic  -> c.cyclicCardBorder
        else      -> c.weeklyCardBorder
    }
    val accent     = when { isYearly -> Color(0xFF10B981); isMonthly -> Color(0xFFFF9800); isOnce -> Color(0xFF00B4D8); isCyclic -> CyclicAccent; else -> WeeklyAccent }
    val timeCol    = when { isYearly -> Color(0xFF10B981); isMonthly -> Color(0xFFFF9800); isOnce -> Color(0xFF00B4D8); isCyclic -> c.cyclicTimeColor; else -> c.weeklyTimeColor }
    val soundChipBg = lerp(cardBg, accent, if (c.isDark) 0.32f else 0.22f)
    val alpha      = if (alarm.isEnabled) 1f else 0.4f

    val is24H       = timeFormat == "24H"
    val displayHour = if (is24H) alarm.hour else when { alarm.hour == 0 -> 12; alarm.hour > 12 -> alarm.hour - 12; else -> alarm.hour }
    val ampm        = if (is24H) "" else if (alarm.hour >= 12) "PM" else "AM"
    val timeStr     = String.format("%02d:%02d", displayHour, alarm.minute)
    val headerText  = getAlarmScheduleDescription(alarm)

    Card(
        modifier = Modifier.fillMaxWidth()
            .shadow(if (alarm.isEnabled) 2.dp else 0.dp, RoundedCornerShape(10.dp))
            .combinedClickable(
                onClick = { if (isSelectionMode) onSelectToggle() else onEdit() },
                onLongClick = onLongPress
            ),
        colors = CardDefaults.cardColors(containerColor = if (isSelected) accent.copy(alpha = 0.18f) else cardBg),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (isSelected) accent else cardBorder)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        timeStr,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Black,
                        color = timeCol.copy(alpha = alpha),
                        fontFamily = FontFamily.Monospace
                    )
                    if (!is24H) {
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            ampm,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = accent.copy(alpha = alpha),
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(accent.copy(alpha = 0.15f)).padding(horizontal = 5.dp, vertical = 2.dp)) {
                        Text(headerText, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = accent.copy(alpha = alpha), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (alarm.label.isNotEmpty()) {
                    Text(alarm.label, fontSize = 11.sp, color = c.textSecondary.copy(alpha = alpha), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            // Quick actions on right
            if (isSelectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onSelectToggle() },
                    colors = CheckboxDefaults.colors(checkedColor = accent, uncheckedColor = c.textDisabled)
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = onDuplicate, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.duplicate), tint = accent.copy(alpha = alpha), modifier = Modifier.size(15.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete), tint = DeleteRed.copy(alpha = alpha), modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                    Switch(
                        checked = alarm.isEnabled,
                        onCheckedChange = { onToggle() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = accent,
                            uncheckedThumbColor = c.textDisabled,
                            uncheckedTrackColor = c.surfaceVariant
                        ),
                        modifier = Modifier.scale(0.85f).testTag("alarm_switch_${alarm.id}")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlarmGridItem(
    alarm: Alarm, isSelected: Boolean, isSelectionMode: Boolean,
    timeFormat: String = "12H",
    onToggle: () -> Unit, onEdit: () -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit,
    onLongPress: () -> Unit, onSelectToggle: () -> Unit
) {
    val isCyclic   = alarm.alarmType == "CYCLIC" || alarm.alarmType == "DAILY"
    val isMonthly  = alarm.alarmType == "MONTHLY"
    val isYearly   = alarm.alarmType == "YEARLY"
    val isOnce     = alarm.alarmType == "ONCE" || alarm.isOneOff
    val c          = LocalAppColors.current
    val tintAmt    = if (c.isDark) 0.14f else 0.10f
    val cardBg     = when {
        isYearly  -> lerp(c.surfaceColor, Color(0xFF10B981), tintAmt)
        isMonthly -> lerp(c.surfaceColor, Color(0xFFFF9800), tintAmt)
        isOnce    -> lerp(c.surfaceColor, Color(0xFF00B4D8), tintAmt)
        isCyclic  -> c.cyclicCardBg
        else      -> c.weeklyCardBg
    }
    val cardBorder = when {
        isYearly  -> Color(0xFF10B981).copy(alpha = 0.35f)
        isMonthly -> Color(0xFFFF9800).copy(alpha = 0.35f)
        isOnce    -> Color(0xFF00B4D8).copy(alpha = 0.35f)
        isCyclic  -> c.cyclicCardBorder
        else      -> c.weeklyCardBorder
    }
    val accent     = when { isYearly -> Color(0xFF10B981); isMonthly -> Color(0xFFFF9800); isOnce -> Color(0xFF00B4D8); isCyclic -> CyclicAccent; else -> WeeklyAccent }
    val timeCol    = when { isYearly -> Color(0xFF10B981); isMonthly -> Color(0xFFFF9800); isOnce -> Color(0xFF00B4D8); isCyclic -> c.cyclicTimeColor; else -> c.weeklyTimeColor }
    val alpha      = if (alarm.isEnabled) 1f else 0.4f

    val is24H       = timeFormat == "24H"
    val displayHour = if (is24H) alarm.hour else when { alarm.hour == 0 -> 12; alarm.hour > 12 -> alarm.hour - 12; else -> alarm.hour }
    val ampm        = if (is24H) "" else if (alarm.hour >= 12) "PM" else "AM"
    val timeStr     = String.format("%02d:%02d", displayHour, alarm.minute)
    val headerText  = getAlarmScheduleDescription(alarm)

    Card(
        modifier = Modifier.fillMaxWidth()
            .shadow(if (alarm.isEnabled) 2.dp else 0.dp, RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = { if (isSelectionMode) onSelectToggle() else onEdit() },
                onLongClick = onLongPress
            ),
        colors = CardDefaults.cardColors(containerColor = if (isSelected) accent.copy(alpha = 0.18f) else cardBg),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (isSelected) accent else cardBorder)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(4.dp))
                        .background(accent.copy(alpha = 0.15f))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        headerText,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent.copy(alpha = alpha),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isSelectionMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onSelectToggle() },
                        colors = CheckboxDefaults.colors(checkedColor = accent, uncheckedColor = c.textDisabled),
                        modifier = Modifier.size(24.dp)
                    )
                } else {
                    Switch(
                        checked = alarm.isEnabled,
                        onCheckedChange = { onToggle() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = accent,
                            uncheckedThumbColor = c.textDisabled,
                            uncheckedTrackColor = c.surfaceVariant
                        ),
                        modifier = Modifier.scale(0.75f).height(24.dp).testTag("alarm_switch_${alarm.id}")
                    )
                }
            }

            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    timeStr,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    color = timeCol.copy(alpha = alpha),
                    fontFamily = FontFamily.Monospace
                )
                if (!is24H) {
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        ampm,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent.copy(alpha = alpha),
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
            }

            if (alarm.label.isNotEmpty()) {
                Text(
                    alarm.label,
                    fontSize = 11.sp,
                    color = c.textSecondary.copy(alpha = alpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!isSelectionMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDuplicate, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.duplicate), tint = accent.copy(alpha = alpha), modifier = Modifier.size(14.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete), tint = DeleteRed.copy(alpha = alpha), modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
    }
}

// ════════════════════════════════════════════════════════
//  LOG ITEM
// ════════════════════════════════════════════════════════
@Composable
fun LogItem(log: AlarmLog, timeFormat: String = "12H", isDeleted: Boolean = false) {
    val c = LocalAppColors.current
    val tfPattern = if (timeFormat == "24H") "MMM d, yyyy · HH:mm" else "MMM d, yyyy · hh:mm a"
    val dateStr = remember(log.triggerTime, timeFormat) { SimpleDateFormat(tfPattern, Locale.getDefault()).format(Date(log.triggerTime)) }
    val color = when {
        isDeleted -> DeleteRed
        log.action == "DISMISSED" -> BrandBlue
        log.action == "SNOOZED" -> BrandPurple
        else -> c.textSecondary
    }
    val icon  = when {
        isDeleted -> Icons.Default.DeleteOutline
        log.action == "DISMISSED" -> Icons.Default.Close
        log.action == "SNOOZED" -> Icons.Default.Refresh
        else -> Icons.Default.Notifications
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = if (isDeleted) c.surfaceColor.copy(alpha = 0.72f) else c.surfaceColor),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (isDeleted) DeleteRed.copy(alpha = 0.35f) else c.outlineColor)
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(36.dp).background(color.copy(alpha = 0.15f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        log.label.ifEmpty { "Alarm" },
                        color = if (isDeleted) c.textSecondary else c.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isDeleted) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(DeleteRed.copy(alpha = 0.15f))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text("DELETED", color = DeleteRed, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
                Text(dateStr, color = c.textSecondary, fontSize = 11.sp)
                if (isDeleted) {
                    Text("Alarm no longer exists", color = DeleteRed.copy(alpha = 0.85f), fontSize = 10.sp, fontWeight = FontWeight.Medium)
                }
            }
            Box(modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.15f)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                Text(log.action, color = color, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

// ════════════════════════════════════════════════════════
//  EMPTY STATE
// ════════════════════════════════════════════════════════
@Composable
fun EmptyStateView(icon: ImageVector, title: String, description: String) {
    val c = LocalAppColors.current
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.size(72.dp).background(c.surfaceVariant, CircleShape).border(BorderStroke(1.dp, c.outlineColor), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = c.textDisabled, modifier = Modifier.size(36.dp))
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(title, color = c.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
        Spacer(modifier = Modifier.height(8.dp))
        Text(description, color = c.textSecondary, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 20.sp)
    }
}

// ════════════════════════════════════════════════════════
//  SECTION CARD HELPER
// ════════════════════════════════════════════════════════
@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalAppColors.current
    Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.appBackground).border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(14.dp)).padding(14.dp)) {
        Text(title, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = c.textSecondary, letterSpacing = 0.8.sp)
        Spacer(modifier = Modifier.height(10.dp))
        content()
    }
}

// ════════════════════════════════════════════════════════
//  TIME SPINNER HELPER
// ════════════════════════════════════════════════════════
@Composable
private fun TimeSpinner(
    value: String, onUp: () -> Unit, onDown: () -> Unit,
    onValueChange: (String) -> Unit, onDone: (() -> Unit)? = null, tag: String
) {
    val c = LocalAppColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onUp, modifier = Modifier.size(30.dp)) {
            Icon(Icons.Default.KeyboardArrowUp, contentDescription = null, tint = BrandBlue)
        }
        OutlinedTextField(
            value = value, onValueChange = onValueChange,
            textStyle = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center, color = c.textPrimary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = if (onDone != null) ImeAction.Done else ImeAction.Next),
            keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
            modifier = Modifier.width(68.dp).testTag(tag),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = BrandBlue,
                unfocusedBorderColor = c.outlineColor,
                focusedContainerColor = c.surfaceVariant,
                unfocusedContainerColor = c.surfaceVariant,
                cursorColor = BrandBlue,
                focusedTextColor = c.textPrimary,
                unfocusedTextColor = c.textPrimary,
                disabledTextColor = c.textPrimary,
                disabledContainerColor = c.surfaceVariant,
            ),
            singleLine = true, shape = RoundedCornerShape(10.dp)
        )
        IconButton(onClick = onDown, modifier = Modifier.size(30.dp)) {
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = BrandBlue)
        }
    }
}

// ════════════════════════════════════════════════════════
//  ADD / EDIT DIALOG
// ════════════════════════════════════════════════════════
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmAddEditDialog(
    alarm: Alarm?,
    isDuplicate: Boolean = false,
    timeFormat: String = "12H",
    existingAlarms: List<Alarm> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (Alarm) -> Unit,
    onPlayPreview: (String, Float) -> Unit,
    onStopPreview: () -> Unit,
    lastCustomTrackUri: String = "",
    onTrackPicked: (String) -> Unit = {}
) {
    // Default to current time for new alarms
    val nowCal  = remember { java.util.Calendar.getInstance() }
    val nowHour = remember { nowCal.get(java.util.Calendar.HOUR_OF_DAY) }
    val nowMin  = remember { nowCal.get(java.util.Calendar.MINUTE) }

    var label     by remember { mutableStateOf(alarm?.label ?: "") }
    var hour      by remember { mutableIntStateOf(alarm?.hour ?: nowHour) }
    var minute    by remember { mutableIntStateOf(alarm?.minute ?: nowMin) }

    val initialType = when {
        alarm == null -> "DAILY"
        alarm.alarmType == "ONCE" -> "ONCE"
        alarm.isOneOff -> "ONCE"
        alarm.alarmType == "CYCLIC" -> "DAILY"
        alarm.alarmType in listOf("DAILY", "WEEKLY", "MONTHLY", "YEARLY") -> alarm.alarmType
        else -> "DAILY"
    }
    var alarmType by remember { mutableStateOf(initialType) }
    var dailyMode by remember {
        mutableStateOf(
            if (alarm?.alarmType == "CYCLIC" || (alarm?.alarmType == "DAILY" && (alarm?.cyclicIntervalDays ?: 1) > 1))
                "INTERVAL"
            else "EVERYDAY"
        )
    }
    var recurrenceSubtype by remember { mutableStateOf(alarm?.recurrenceSubtype?.ifEmpty { "DATE" } ?: "DATE") }

    val is24H = timeFormat == "24H"
    var isPm  by remember { mutableStateOf((alarm?.hour ?: nowHour) >= 12) }
    var hour12Str by remember { mutableStateOf(run { val h = alarm?.hour ?: nowHour; (if (h == 0) 12 else if (h > 12) h - 12 else h).toString() }) }
    var hour24Str by remember { mutableStateOf(String.format("%02d", alarm?.hour ?: nowHour)) }
    var minuteStr by remember { mutableStateOf(String.format("%02d", alarm?.minute ?: nowMin)) }

    fun syncTime() {
        if (is24H) {
            hour = (hour24Str.toIntOrNull() ?: nowHour).coerceIn(0, 23)
        } else {
            val h12 = (hour12Str.toIntOrNull() ?: 12).coerceIn(1, 12)
            hour = if (h12 == 12) (if (isPm) 12 else 0) else (if (isPm) h12 + 12 else h12)
        }
        minute = (minuteStr.toIntOrNull() ?: 0).coerceIn(0, 59)
    }

    val weeklyDays = remember { mutableStateMapOf<Int, Boolean>() }
    val origDays   = alarm?.getWeeklyDaysSet() ?: emptySet()
    LaunchedEffect(Unit) { for (i in 1..7) weeklyDays[i] = origDays.contains(i) }

    var cyclicInterval by remember { mutableStateOf((if ((alarm?.cyclicIntervalDays ?: 1) > 1) alarm?.cyclicIntervalDays else 3).toString()) }
    var recurrenceInterval by remember { mutableStateOf((alarm?.recurrenceInterval ?: 1).coerceAtLeast(1).toString()) }
    var baseDateMillis by remember { mutableLongStateOf(alarm?.cyclicStartDate ?: System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = baseDateMillis)

    val baseCal = remember(baseDateMillis) { Calendar.getInstance().apply { timeInMillis = baseDateMillis } }
    val baseDay = remember(baseDateMillis) { baseCal.get(Calendar.DAY_OF_MONTH) }
    val baseDaySuffix = remember(baseDay) { getOrdinalSuffix(baseDay) }
    val baseDow = remember(baseDateMillis) { baseCal.get(Calendar.DAY_OF_WEEK) }
    val baseDowName = remember(baseDow) { getWeekdayName(baseDow) }
    val baseOrdinal = remember(baseDay) { (baseDay - 1) / 7 + 1 }
    val baseOrdinalWord = remember(baseOrdinal) { getOrdinalWord(baseOrdinal) }
    val baseMonth = remember(baseDateMillis) { baseCal.get(Calendar.MONTH) }
    val baseMonthName = remember(baseMonth) { monthNames[baseMonth] }

    val origMonthlyDates = alarm?.getMonthlyDatesSet() ?: emptySet()
    val selectedDates = remember { mutableStateListOf<Int>().apply { addAll(if (origMonthlyDates.isNotEmpty()) origMonthlyDates else listOf(baseDay)) } }

    val origYearlyMonths = alarm?.getYearlyMonthsSet() ?: emptySet()
    val selectedMonths = remember { mutableStateListOf<Int>().apply { addAll(if (origYearlyMonths.isNotEmpty()) origYearlyMonths else listOf(baseMonth + 1)) } }

    var soundPreset    by remember { mutableStateOf(alarm?.soundPreset ?: "High Pitch") }
    // For new alarms, pre-fill from lastCustomTrackUri (persistent custom track feature)
    var customTrackUri by remember {
        mutableStateOf(
            alarm?.customTrackUri
                ?: if (lastCustomTrackUri.isNotEmpty()) lastCustomTrackUri else ""
        )
    }
    // Auto-select Custom Track preset if pre-filled
    LaunchedEffect(Unit) {
        if (alarm == null && customTrackUri.isNotEmpty()) soundPreset = "Custom Track"
    }
    var vibrate        by remember { mutableStateOf(alarm?.vibrate ?: true) }
    var volume         by remember { mutableFloatStateOf(alarm?.volume ?: 1.0f) }
    var isPreviewing   by remember { mutableStateOf<String?>(null) }

    // Per-Alarm Snooze Duration
    var snoozeMinutes  by remember { mutableIntStateOf(alarm?.snoozeMinutes ?: 5) }
    var customSnooze   by remember { mutableStateOf((alarm?.snoozeMinutes ?: 5).toString()) }

    // Pre-Alarm Reminder Notification (v2.8)
    var reminderEnabled by remember { mutableStateOf(alarm?.reminderEnabled ?: false) }
    var reminderMinutes by remember { mutableIntStateOf((alarm?.reminderMinutes ?: 30).coerceAtLeast(1)) }
    var customReminder  by remember { mutableStateOf((alarm?.reminderMinutes ?: 30).coerceAtLeast(1).toString()) }

    // Wake-Up Assurance Mode (v2.9.2) — optional per-alarm, disabled by default
    var wakeUpAssuranceEnabled by remember { mutableStateOf(alarm?.wakeUpAssuranceEnabled ?: false) }
    var wakeUpMaxSnoozes by remember { mutableIntStateOf((alarm?.wakeUpMaxSnoozes ?: 3).coerceIn(0, 10)) }
    var wakeUpChallengeType by remember { mutableStateOf(alarm?.wakeUpChallengeType ?: com.example.data.WakeUpSession.CHALLENGE_QR) }
    var wakeUpMathDifficulty by remember { mutableStateOf(alarm?.wakeUpMathDifficulty ?: com.example.data.WakeUpSession.DIFFICULTY_MEDIUM) }
    var wakeUpMathCount by remember { mutableIntStateOf((alarm?.wakeUpMathCount ?: 3).coerceIn(1, 5)) }
    var wakeUpStepsTarget by remember { mutableIntStateOf((alarm?.wakeUpStepsTarget ?: 25).coerceIn(10, 200)) }
    var wakeUpQrCode by remember { mutableStateOf(alarm?.wakeUpQrCode ?: "") }
    var showQrRegisterDialog by remember { mutableStateOf(false) }
    var showQrTestMode by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val presets = listOf("High Pitch","Zen Bowl","Sunrise Chime","Digital Beeps","Morning Forest","Synth Wave Beat","Cyber Alert","Lofi Chord")

    val trackPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            val uriStr = uri.toString()
            customTrackUri = uriStr
            soundPreset = "Custom Track"
            onTrackPicked(uriStr)
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val c = LocalAppColors.current
        Surface(modifier = Modifier.fillMaxWidth(0.96f).fillMaxHeight(0.92f), shape = RoundedCornerShape(20.dp), color = c.surfaceColor, border = BorderStroke(1.dp, c.outlineColor)) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (alarm == null) stringResource(R.string.dialog_new_alarm) else stringResource(R.string.dialog_edit_alarm), color = c.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close), tint = c.textSecondary) }
                }
                HorizontalDivider(color = c.outlineColor, modifier = Modifier.padding(vertical = 8.dp))

                val dialogListState = rememberLazyListState()
                ScrollableFadeBox(
                    canScrollForward = dialogListState.canScrollForward,
                    fadeColor = c.surfaceColor,
                    fadeHeight = 44.dp,
                    modifier = Modifier.weight(1f)
                ) {
                LazyColumn(state = dialogListState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {

                    // TIME PICKER (12H / 24H Adaptive)
                    item {
                        SectionCard(stringResource(R.string.alarm_time_section)) {
                            val focusMgr = LocalFocusManager.current
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                if (is24H) {
                                    TimeSpinner(
                                        value = hour24Str,
                                        tag = "hour_input",
                                        onUp = {
                                            val v = hour24Str.toIntOrNull() ?: nowHour
                                            hour24Str = String.format("%02d", (v + 1) % 24)
                                            syncTime()
                                        },
                                        onDown = {
                                            val v = hour24Str.toIntOrNull() ?: nowHour
                                            hour24Str = String.format("%02d", (v - 1 + 24) % 24)
                                            syncTime()
                                        },
                                        onValueChange = {
                                            if (it.length <= 2 && it.all(Char::isDigit)) {
                                                hour24Str = it
                                                syncTime()
                                            }
                                        }
                                    )
                                } else {
                                    TimeSpinner(
                                        value = hour12Str,
                                        tag = "hour_input",
                                        onUp = {
                                            val v = hour12Str.toIntOrNull() ?: 12
                                            hour12Str = (if (v == 12) 1 else v + 1).toString()
                                            syncTime()
                                        },
                                        onDown = {
                                            val v = hour12Str.toIntOrNull() ?: 12
                                            hour12Str = (if (v == 1) 12 else v - 1).toString()
                                            syncTime()
                                        },
                                        onValueChange = {
                                            if (it.length <= 2 && it.all(Char::isDigit)) {
                                                hour12Str = it
                                                syncTime()
                                            }
                                        }
                                    )
                                }
                                Text(":", fontSize = 36.sp, fontWeight = FontWeight.Black, color = BrandBlue, modifier = Modifier.padding(horizontal = 8.dp))
                                TimeSpinner(
                                    value = minuteStr,
                                    tag = "minute_input",
                                    onUp = {
                                        minuteStr = String.format("%02d", ((minuteStr.toIntOrNull() ?: 0) + 1) % 60)
                                        syncTime()
                                    },
                                    onDown = {
                                        minuteStr = String.format("%02d", ((minuteStr.toIntOrNull() ?: 0) - 1 + 60) % 60)
                                        syncTime()
                                    },
                                    onValueChange = {
                                        if (it.length <= 2 && it.all(Char::isDigit)) {
                                            minuteStr = it
                                            syncTime()
                                        }
                                    },
                                    onDone = {
                                        focusMgr.clearFocus()
                                        minuteStr = String.format("%02d", minuteStr.toIntOrNull() ?: 0)
                                        syncTime()
                                    }
                                )

                                if (!is24H) {
                                    Spacer(modifier = Modifier.width(16.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("AM" to false, "PM" to true).forEach { (lbl, pm) ->
                                            Box(
                                                modifier = Modifier
                                                    .width(52.dp)
                                                    .height(34.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(if (isPm == pm) BrandBlue else c.surfaceVariant)
                                                    .clickable { isPm = pm; syncTime() }
                                                    .testTag("${lbl.lowercase()}_button"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(lbl, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = if (isPm == pm) Color.White else c.textSecondary)
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            if (is24H) {
                                Text("→  ${String.format("%02d:%02d", hour, minute)}", color = BrandBlue, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
                            } else {
                                val rh = if (hour == 0) 12 else if (hour > 12) hour - 12 else hour
                                Text("→  ${String.format("%d:%02d %s", rh, minute, if (hour >= 12) "PM" else "AM")}", color = BrandBlue, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
                            }
                        }
                    }

                    // LABEL
                    item {
                        OutlinedTextField(
                            value = label, onValueChange = { label = it },
                            label = { Text(stringResource(R.string.alarm_label_optional), color = c.textSecondary) },
                            placeholder = { Text(stringResource(R.string.alarm_label_placeholder), color = c.textDisabled) },
                            modifier = Modifier.fillMaxWidth().testTag("alarm_label_input"),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BrandBlue, unfocusedBorderColor = c.outlineColor, focusedLabelColor = BrandBlue, focusedTextColor = c.textPrimary, unfocusedTextColor = c.textPrimary, cursorColor = BrandBlue),
                            shape = RoundedCornerShape(12.dp), singleLine = true
                        )
                    }

                    // RECURRENCE MODE TOGGLE (ONCE vs REPEAT)
                    item {
                        SectionCard(stringResource(R.string.recurrence_section_title)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.surfaceVariant)
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val isOnce = alarmType == "ONCE"
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isOnce) Color(0xFF00B4D8) else Color.Transparent)
                                        .clickable { alarmType = "ONCE" }
                                        .padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        stringResource(R.string.tab_once),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.sp,
                                        color = if (isOnce) Color.White else c.textSecondary
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (!isOnce) BrandBlue else Color.Transparent)
                                        .clickable { if (alarmType == "ONCE") alarmType = "DAILY" }
                                        .padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        stringResource(R.string.recurrence_repeat),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.sp,
                                        color = if (!isOnce) Color.White else c.textSecondary
                                    )
                                }
                            }

                            AnimatedVisibility(visible = alarmType != "ONCE") {
                                Column {
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(c.surfaceVariant)
                                            .padding(4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        listOf(
                                            "DAILY" to (stringResource(R.string.unit_days_cap) to BrandBlue),
                                            "WEEKLY" to (stringResource(R.string.unit_weeks_cap) to BrandPurple),
                                            "MONTHLY" to (stringResource(R.string.unit_months_cap) to Color(0xFFFF9800)),
                                            "YEARLY" to (stringResource(R.string.unit_years_cap) to Color(0xFF10B981))
                                        ).forEach { (type, pair) ->
                                            val (lbl, color) = pair
                                            val active = alarmType == type
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(if (active) color else Color.Transparent)
                                                    .clickable { alarmType = type }
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    lbl,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis,
                                                    color = if (active) Color.White else c.textSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // RECURRENCE DETAILS SECTION
                    item {
                        val sdf = remember { SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()) }
                        when (alarmType) {
                            "ONCE" -> {
                                SectionCard(stringResource(R.string.tab_once)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = Color(0xFF00B4D8), modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            stringResource(R.string.alarm_once_desc),
                                            fontSize = 13.sp,
                                            color = c.textPrimary,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                            "DAILY" -> {
                                SectionCard(stringResource(R.string.tab_daily)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.surfaceVariant).padding(4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        listOf(
                                            "EVERYDAY" to stringResource(R.string.repeat_daily_everyday),
                                            "INTERVAL" to stringResource(R.string.repeat_daily_interval)
                                        ).forEach { (m, lbl) ->
                                            val isSel = dailyMode == m
                                            Box(
                                                modifier = Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(8.dp))
                                                    .background(if (isSel) BrandBlue else Color.Transparent)
                                                    .clickable { dailyMode = m },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(lbl, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isSel) Color.White else c.textSecondary)
                                            }
                                        }
                                    }
                                    if (dailyMode == "INTERVAL") {
                                        Spacer(Modifier.height(12.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(stringResource(R.string.every_word), color = c.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                            Spacer(Modifier.width(10.dp))
                                            OutlinedTextField(
                                                value = cyclicInterval,
                                                onValueChange = { if (it.all(Char::isDigit)) cyclicInterval = it },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                modifier = Modifier.width(72.dp).testTag("cyclic_interval_input"), singleLine = true,
                                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BrandBlue, unfocusedBorderColor = c.outlineColor, focusedTextColor = c.textPrimary, unfocusedTextColor = c.textPrimary, cursorColor = BrandBlue),
                                                shape = RoundedCornerShape(8.dp),
                                                textStyle = TextStyle(textAlign = TextAlign.Center, color = c.textPrimary, fontSize = 14.sp)
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text(stringResource(R.string.days_word), color = c.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.surfaceVariant).border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(10.dp)).clickable { showDatePicker = true }.padding(12.dp).testTag("cyclic_start_date_selector_card"),
                                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.DateRange, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(20.dp))
                                                Spacer(Modifier.width(10.dp))
                                                Column {
                                                    Text(stringResource(R.string.start_date), fontSize = 11.sp, color = c.textSecondary, fontWeight = FontWeight.Bold)
                                                    Text(sdf.format(Date(baseDateMillis)), fontSize = 14.sp, color = c.textPrimary, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                            Icon(Icons.Default.Edit, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                            "WEEKLY" -> {
                                SectionCard(stringResource(R.string.repeat_on_days_section)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        val dn = listOf(
                                            stringResource(R.string.day_mo),
                                            stringResource(R.string.day_tu),
                                            stringResource(R.string.day_we),
                                            stringResource(R.string.day_th),
                                            stringResource(R.string.day_fr),
                                            stringResource(R.string.day_sa),
                                            stringResource(R.string.day_su)
                                        )
                                        for (i in 1..7) {
                                            val a = weeklyDays[i] ?: false
                                            Box(modifier = Modifier.size(40.dp).clip(CircleShape).background(if (a) BrandPurple else c.surfaceVariant).border(BorderStroke(1.dp, if (a) BrandPurple else c.outlineColor), CircleShape).clickable { weeklyDays[i] = !a }.testTag("day_button_$i"), contentAlignment = Alignment.Center) {
                                                Text(dn[i - 1], fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = if (a) Color.White else c.textSecondary)
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(stringResource(R.string.every_word), color = c.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Spacer(Modifier.width(8.dp))
                                        OutlinedTextField(
                                            value = recurrenceInterval,
                                            onValueChange = { if (it.all(Char::isDigit) && it.length <= 2) recurrenceInterval = it },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.width(64.dp), singleLine = true,
                                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BrandPurple, unfocusedBorderColor = c.outlineColor, focusedTextColor = c.textPrimary, unfocusedTextColor = c.textPrimary, cursorColor = BrandPurple),
                                            shape = RoundedCornerShape(8.dp),
                                            textStyle = TextStyle(textAlign = TextAlign.Center, color = c.textPrimary, fontSize = 14.sp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.weeks_word), color = c.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    if ((recurrenceInterval.toIntOrNull() ?: 1) > 1) {
                                        Spacer(Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.surfaceVariant).border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(10.dp)).clickable { showDatePicker = true }.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.DateRange, contentDescription = null, tint = BrandPurple, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(8.dp))
                                                Column {
                                                    Text(stringResource(R.string.start_date), fontSize = 10.sp, color = c.textSecondary, fontWeight = FontWeight.Bold)
                                                    Text(sdf.format(Date(baseDateMillis)), fontSize = 13.sp, color = c.textPrimary, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                            Icon(Icons.Default.Edit, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                            "MONTHLY" -> {
                                val monthlyColor = Color(0xFFFF9800)
                                SectionCard(stringResource(R.string.tab_monthly)) {
                                    // Base date selector
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.surfaceVariant).border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(10.dp)).clickable { showDatePicker = true }.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.DateRange, contentDescription = null, tint = monthlyColor, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Column {
                                                Text(stringResource(R.string.base_date_label), fontSize = 10.sp, color = c.textSecondary, fontWeight = FontWeight.Bold)
                                                Text(sdf.format(Date(baseDateMillis)), fontSize = 13.sp, color = c.textPrimary, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        Icon(Icons.Default.Edit, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(stringResource(R.string.every_word), color = c.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Spacer(Modifier.width(8.dp))
                                        OutlinedTextField(
                                            value = recurrenceInterval,
                                            onValueChange = { if (it.all(Char::isDigit) && it.length <= 2) recurrenceInterval = it },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.width(64.dp), singleLine = true,
                                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = monthlyColor, unfocusedBorderColor = c.outlineColor, focusedTextColor = c.textPrimary, unfocusedTextColor = c.textPrimary, cursorColor = monthlyColor),
                                            shape = RoundedCornerShape(8.dp),
                                            textStyle = TextStyle(textAlign = TextAlign.Center, color = c.textPrimary, fontSize = 14.sp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.months_word), color = c.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    Spacer(Modifier.height(10.dp))

                                    // Option 1: On the 20th
                                    RecurrenceOptionCard(
                                        title = stringResource(R.string.repeat_monthly_date, baseDaySuffix),
                                        subtitle = "Repeats on day $baseDay of every month",
                                        selected = recurrenceSubtype == "DATE",
                                        accentColor = monthlyColor,
                                        onClick = { recurrenceSubtype = "DATE" }
                                    )
                                    Spacer(Modifier.height(6.dp))

                                    // Option 2: On the 3rd Tuesday
                                    RecurrenceOptionCard(
                                        title = stringResource(R.string.repeat_monthly_day_of_week, baseOrdinalWord, baseDowName),
                                        subtitle = "Repeats on the $baseOrdinalWord $baseDowName of every month",
                                        selected = recurrenceSubtype == "DAY_OF_WEEK",
                                        accentColor = monthlyColor,
                                        onClick = { recurrenceSubtype = "DAY_OF_WEEK" }
                                    )
                                    Spacer(Modifier.height(6.dp))

                                    // Option 3: Selected dates
                                    RecurrenceOptionCard(
                                        title = stringResource(R.string.repeat_monthly_selected_dates),
                                        subtitle = stringResource(R.string.select_dates_hint),
                                        selected = recurrenceSubtype == "SELECTED_DATES",
                                        accentColor = monthlyColor,
                                        onClick = { recurrenceSubtype = "SELECTED_DATES" }
                                    )

                                    if (recurrenceSubtype == "SELECTED_DATES") {
                                        Spacer(Modifier.height(8.dp))
                                        val chunkedDates = (1..31).chunked(7)
                                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            chunkedDates.forEach { rowDates ->
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    rowDates.forEach { d ->
                                                        val isSel = selectedDates.contains(d)
                                                        Box(
                                                            modifier = Modifier
                                                                .size(34.dp)
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .background(if (isSel) monthlyColor else c.surfaceVariant)
                                                                .border(BorderStroke(1.dp, if (isSel) monthlyColor else c.outlineColor), RoundedCornerShape(8.dp))
                                                                .clickable {
                                                                    if (isSel) {
                                                                        if (selectedDates.size > 1) selectedDates.remove(d)
                                                                    } else {
                                                                        selectedDates.add(d)
                                                                    }
                                                                },
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text("$d", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isSel) Color.White else c.textPrimary)
                                                        }
                                                    }
                                                    for (e in rowDates.size until 7) {
                                                        Spacer(Modifier.size(34.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            "YEARLY" -> {
                                val yearlyColor = Color(0xFF10B981)
                                SectionCard(stringResource(R.string.tab_yearly)) {
                                    // Base date selector
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.surfaceVariant).border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(10.dp)).clickable { showDatePicker = true }.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.DateRange, contentDescription = null, tint = yearlyColor, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Column {
                                                Text(stringResource(R.string.base_date_label), fontSize = 10.sp, color = c.textSecondary, fontWeight = FontWeight.Bold)
                                                Text(sdf.format(Date(baseDateMillis)), fontSize = 13.sp, color = c.textPrimary, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        Icon(Icons.Default.Edit, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(stringResource(R.string.every_word), color = c.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Spacer(Modifier.width(8.dp))
                                        OutlinedTextField(
                                            value = recurrenceInterval,
                                            onValueChange = { if (it.all(Char::isDigit) && it.length <= 2) recurrenceInterval = it },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.width(64.dp), singleLine = true,
                                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = yearlyColor, unfocusedBorderColor = c.outlineColor, focusedTextColor = c.textPrimary, unfocusedTextColor = c.textPrimary, cursorColor = yearlyColor),
                                            shape = RoundedCornerShape(8.dp),
                                            textStyle = TextStyle(textAlign = TextAlign.Center, color = c.textPrimary, fontSize = 14.sp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.years_word), color = c.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    Spacer(Modifier.height(10.dp))

                                    // Option 1: On 20th October
                                    RecurrenceOptionCard(
                                        title = stringResource(R.string.repeat_yearly_date, baseDaySuffix, baseMonthName),
                                        subtitle = "Repeats every year on $baseMonthName $baseDay",
                                        selected = recurrenceSubtype == "DATE",
                                        accentColor = yearlyColor,
                                        onClick = { recurrenceSubtype = "DATE" }
                                    )
                                    Spacer(Modifier.height(6.dp))

                                    // Option 2: On the 3rd Tuesday of October
                                    RecurrenceOptionCard(
                                        title = stringResource(R.string.repeat_yearly_day_of_week, baseOrdinalWord, baseDowName, baseMonthName),
                                        subtitle = "Repeats every year on the $baseOrdinalWord $baseDowName of $baseMonthName",
                                        selected = recurrenceSubtype == "DAY_OF_WEEK",
                                        accentColor = yearlyColor,
                                        onClick = { recurrenceSubtype = "DAY_OF_WEEK" }
                                    )
                                    Spacer(Modifier.height(6.dp))

                                    // Option 3: On the 20th of selected months
                                    RecurrenceOptionCard(
                                        title = stringResource(R.string.repeat_yearly_selected_months, baseDaySuffix),
                                        subtitle = stringResource(R.string.select_months_hint, baseDaySuffix),
                                        selected = recurrenceSubtype == "SELECTED_MONTHS",
                                        accentColor = yearlyColor,
                                        onClick = { recurrenceSubtype = "SELECTED_MONTHS" }
                                    )

                                    if (recurrenceSubtype == "SELECTED_MONTHS") {
                                        Spacer(Modifier.height(8.dp))
                                        val chunkedMonths = (1..12).chunked(4)
                                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            chunkedMonths.forEach { rowMonths ->
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    rowMonths.forEach { m ->
                                                        val isSel = selectedMonths.contains(m)
                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .height(34.dp)
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .background(if (isSel) yearlyColor else c.surfaceVariant)
                                                                .border(BorderStroke(1.dp, if (isSel) yearlyColor else c.outlineColor), RoundedCornerShape(8.dp))
                                                                .clickable {
                                                                    if (isSel) {
                                                                        if (selectedMonths.size > 1) selectedMonths.remove(m)
                                                                    } else {
                                                                        selectedMonths.add(m)
                                                                    }
                                                                },
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(monthShortNames[m - 1], fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isSel) Color.White else c.textPrimary)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (showDatePicker) {
                            DatePickerDialog(
                                onDismissRequest = { showDatePicker = false },
                                confirmButton = {
                                    TextButton(onClick = {
                                        datePickerState.selectedDateMillis?.let { baseDateMillis = it }
                                        showDatePicker = false
                                    }) {
                                        Text(stringResource(R.string.ok), color = BrandBlue, fontWeight = FontWeight.Bold)
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showDatePicker = false }) {
                                        Text(stringResource(R.string.cancel), color = c.textSecondary)
                                    }
                                }
                            ) {
                                DatePicker(state = datePickerState)
                            }
                        }
                    }

                    // SNOOZE DURATION (Per Alarm)
                    item {
                        SectionCard(stringResource(R.string.snooze_duration_section)) {
                            Text(stringResource(R.string.snooze_duration_hint), fontSize = 11.sp, color = c.textSecondary)
                            Spacer(Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(5, 10, 15, 20, 30).forEach { opt ->
                                    val sel = opt == snoozeMinutes
                                    Box(
                                        modifier = Modifier
                                            .weight(1f).height(36.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (sel) BrandBlue else c.surfaceVariant)
                                            .border(BorderStroke(1.dp, if (sel) BrandBlue else c.outlineColor), RoundedCornerShape(8.dp))
                                            .clickable { snoozeMinutes = opt; customSnooze = opt.toString() },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("${opt}m", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
                                            color = if (sel) Color(0xFF003166) else c.textSecondary)
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.custom_colon), color = c.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Spacer(Modifier.width(10.dp))
                                OutlinedTextField(
                                    value = customSnooze,
                                    onValueChange = { input ->
                                        if (input.all { it.isDigit() } && input.length <= 3) {
                                            customSnooze = input
                                            input.toIntOrNull()?.let { snoozeMinutes = it.coerceIn(1, 180) }
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.width(78.dp),
                                    singleLine = true,
                                    shape = RoundedCornerShape(8.dp),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BrandBlue, unfocusedBorderColor = c.outlineColor, focusedTextColor = c.textPrimary, unfocusedTextColor = c.textPrimary, cursorColor = BrandBlue),
                                    textStyle = TextStyle(textAlign = TextAlign.Center, color = c.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.minutes_word), color = c.textSecondary, fontSize = 13.sp)
                            }
                        }
                    }

                    // PRE-ALARM REMINDER NOTIFICATION
                    item {
                        SectionCard("UPCOMING ALARM REMINDER") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Notify Before Alarm", color = c.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text("Send a notification with a Skip action before ringing", fontSize = 11.sp, color = c.textSecondary)
                                }
                                Switch(
                                    checked = reminderEnabled,
                                    onCheckedChange = { reminderEnabled = it }
                                )
                            }
                            if (reminderEnabled) {
                                Spacer(Modifier.height(10.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(10, 15, 30, 60).forEach { opt ->
                                        val sel = opt == reminderMinutes
                                        Box(
                                            modifier = Modifier
                                                .weight(1f).height(34.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (sel) BrandBlue else c.surfaceVariant)
                                                .border(BorderStroke(1.dp, if (sel) BrandBlue else c.outlineColor), RoundedCornerShape(8.dp))
                                                .clickable { reminderMinutes = opt; customReminder = opt.toString() },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("${opt}m", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
                                                color = if (sel) Color(0xFF003166) else c.textSecondary)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Custom:", color = c.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Spacer(Modifier.width(10.dp))
                                    OutlinedTextField(
                                        value = customReminder,
                                        onValueChange = { input ->
                                            if (input.all { it.isDigit() } && input.length <= 3) {
                                                customReminder = input
                                                input.toIntOrNull()?.let { reminderMinutes = it.coerceIn(1, 240) }
                                            }
                                        },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.width(78.dp),
                                        singleLine = true,
                                        shape = RoundedCornerShape(8.dp),
                                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BrandBlue, unfocusedBorderColor = c.outlineColor, focusedTextColor = c.textPrimary, unfocusedTextColor = c.textPrimary, cursorColor = BrandBlue),
                                        textStyle = TextStyle(textAlign = TextAlign.Center, color = c.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("minutes before", color = c.textSecondary, fontSize = 13.sp)
                                }
                            }
                        }
                    }

                    // WAKE-UP ASSURANCE MODE (v2.9.2)
                    item {
                        SectionCard(stringResource(R.string.wakeup_section_title)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        stringResource(R.string.wakeup_toggle_title),
                                        color = c.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        stringResource(R.string.wakeup_toggle_subtitle),
                                        fontSize = 11.sp,
                                        color = c.textSecondary
                                    )
                                }
                                Switch(
                                    checked = wakeUpAssuranceEnabled,
                                    onCheckedChange = { wakeUpAssuranceEnabled = it }
                                )
                            }

                            if (wakeUpAssuranceEnabled) {
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    stringResource(R.string.wakeup_max_snoozes_label),
                                    color = c.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    if (wakeUpMaxSnoozes == 0) stringResource(R.string.wakeup_max_snoozes_zero_hint)
                                    else stringResource(R.string.wakeup_max_snoozes_hint, wakeUpMaxSnoozes),
                                    fontSize = 11.sp,
                                    color = c.textSecondary
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(0, 1, 2, 3, 5).forEach { opt ->
                                        val sel = opt == wakeUpMaxSnoozes
                                        Box(
                                            modifier = Modifier
                                                .weight(1f).height(34.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (sel) BrandBlue else c.surfaceVariant)
                                                .border(BorderStroke(1.dp, if (sel) BrandBlue else c.outlineColor), RoundedCornerShape(8.dp))
                                                .clickable { wakeUpMaxSnoozes = opt },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                "$opt",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (sel) Color(0xFF003166) else c.textSecondary
                                            )
                                        }
                                    }
                                }

                                Spacer(Modifier.height(14.dp))
                                Text(
                                    stringResource(R.string.wakeup_challenge_type_label),
                                    color = c.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                                Spacer(Modifier.height(8.dp))

                                // QR Code option (Recommended • Strongest)
                                val qrSelected = wakeUpChallengeType == com.example.data.WakeUpSession.CHALLENGE_QR
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { wakeUpChallengeType = com.example.data.WakeUpSession.CHALLENGE_QR },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (qrSelected) BrandGreen.copy(alpha = 0.14f) else c.surfaceVariant,
                                    border = BorderStroke(
                                        width = if (qrSelected) 1.5.dp else 1.dp,
                                        color = if (qrSelected) BrandGreen else c.outlineColor
                                    )
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                "📷 ${stringResource(R.string.wakeup_type_qr)}",
                                                color = c.textPrimary,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 13.sp
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(BrandGreen.copy(alpha = 0.22f))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    stringResource(R.string.wakeup_badge_recommended),
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = BrandGreen
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            stringResource(R.string.wakeup_type_qr_desc),
                                            color = c.textSecondary,
                                            fontSize = 11.sp
                                        )
                                        if (qrSelected) {
                                            Spacer(Modifier.height(10.dp))
                                            if (wakeUpQrCode.isNotBlank()) {
                                                Text(
                                                    "${stringResource(R.string.wakeup_qr_registered_status)}  (${com.example.util.WakeUpChallengeEngine.formatQrPreview(wakeUpQrCode)})",
                                                    color = BrandGreen,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp
                                                )
                                                Spacer(Modifier.height(8.dp))
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    OutlinedButton(
                                                        onClick = { showQrTestMode = true; showQrRegisterDialog = true },
                                                        modifier = Modifier.weight(1f),
                                                        border = BorderStroke(1.dp, BrandGreen)
                                                    ) {
                                                        Text(stringResource(R.string.wakeup_qr_test_btn), fontSize = 11.sp, color = BrandGreen, fontWeight = FontWeight.Bold)
                                                    }
                                                    OutlinedButton(
                                                        onClick = { showQrTestMode = false; showQrRegisterDialog = true },
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Text(stringResource(R.string.wakeup_qr_rescan_btn), fontSize = 11.sp)
                                                    }
                                                    TextButton(onClick = { wakeUpQrCode = "" }) {
                                                        Text(stringResource(R.string.wakeup_qr_clear_btn), fontSize = 11.sp, color = BrandRed)
                                                    }
                                                }
                                            } else {
                                                Text(
                                                    stringResource(R.string.wakeup_qr_not_registered_warning),
                                                    color = BrandOrange,
                                                    fontSize = 11.sp
                                                )
                                                Spacer(Modifier.height(8.dp))
                                                Button(
                                                    onClick = { showQrTestMode = false; showQrRegisterDialog = true },
                                                    colors = ButtonDefaults.buttonColors(containerColor = BrandGreen, contentColor = Color(0xFF003314)),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text(stringResource(R.string.wakeup_qr_register_btn), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                                }
                                            }
                                        }
                                    }
                                }

                                Spacer(Modifier.height(8.dp))

                                // Math Problem option
                                val mathSelected = wakeUpChallengeType == com.example.data.WakeUpSession.CHALLENGE_MATH
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { wakeUpChallengeType = com.example.data.WakeUpSession.CHALLENGE_MATH },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (mathSelected) BrandBlue.copy(alpha = 0.14f) else c.surfaceVariant,
                                    border = BorderStroke(
                                        width = if (mathSelected) 1.5.dp else 1.dp,
                                        color = if (mathSelected) BrandBlue else c.outlineColor
                                    )
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            "🧮 ${stringResource(R.string.wakeup_type_math)}",
                                            color = c.textPrimary,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            stringResource(R.string.wakeup_type_math_desc),
                                            color = c.textSecondary,
                                            fontSize = 11.sp
                                        )
                                        if (mathSelected) {
                                            Spacer(Modifier.height(10.dp))
                                            Text(stringResource(R.string.wakeup_math_difficulty_label), color = c.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            Spacer(Modifier.height(6.dp))
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                listOf(
                                                    com.example.data.WakeUpSession.DIFFICULTY_EASY to R.string.wakeup_diff_easy,
                                                    com.example.data.WakeUpSession.DIFFICULTY_MEDIUM to R.string.wakeup_diff_medium,
                                                    com.example.data.WakeUpSession.DIFFICULTY_HARD to R.string.wakeup_diff_hard
                                                ).forEach { (diffKey, labelRes) ->
                                                    val sel = wakeUpMathDifficulty == diffKey
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f).height(32.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(if (sel) BrandBlue else c.surfaceColor)
                                                            .border(BorderStroke(1.dp, if (sel) BrandBlue else c.outlineColor), RoundedCornerShape(8.dp))
                                                            .clickable { wakeUpMathDifficulty = diffKey },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(stringResource(labelRes), fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                                            color = if (sel) Color(0xFF003166) else c.textSecondary)
                                                    }
                                                }
                                            }
                                            Spacer(Modifier.height(10.dp))
                                            Text(stringResource(R.string.wakeup_math_count_label), color = c.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            Spacer(Modifier.height(6.dp))
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                listOf(1, 2, 3, 4, 5).forEach { cnt ->
                                                    val sel = wakeUpMathCount == cnt
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f).height(32.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(if (sel) BrandBlue else c.surfaceColor)
                                                            .border(BorderStroke(1.dp, if (sel) BrandBlue else c.outlineColor), RoundedCornerShape(8.dp))
                                                            .clickable { wakeUpMathCount = cnt },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text("$cnt", fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                                            color = if (sel) Color(0xFF003166) else c.textSecondary)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                Spacer(Modifier.height(8.dp))

                                // Steps option
                                val stepsSelected = wakeUpChallengeType == com.example.data.WakeUpSession.CHALLENGE_STEPS
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { wakeUpChallengeType = com.example.data.WakeUpSession.CHALLENGE_STEPS },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (stepsSelected) BrandOrange.copy(alpha = 0.14f) else c.surfaceVariant,
                                    border = BorderStroke(
                                        width = if (stepsSelected) 1.5.dp else 1.dp,
                                        color = if (stepsSelected) BrandOrange else c.outlineColor
                                    )
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            "🚶 ${stringResource(R.string.wakeup_type_steps)}",
                                            color = c.textPrimary,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            stringResource(R.string.wakeup_type_steps_desc),
                                            color = c.textSecondary,
                                            fontSize = 11.sp
                                        )
                                        if (stepsSelected) {
                                            Spacer(Modifier.height(10.dp))
                                            Text(stringResource(R.string.wakeup_steps_target_label), color = c.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            Spacer(Modifier.height(6.dp))
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                listOf(15, 25, 40, 60, 100).forEach { target ->
                                                    val sel = wakeUpStepsTarget == target
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f).height(32.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(if (sel) BrandOrange else c.surfaceColor)
                                                            .border(BorderStroke(1.dp, if (sel) BrandOrange else c.outlineColor), RoundedCornerShape(8.dp))
                                                            .clickable { wakeUpStepsTarget = target },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text("$target", fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                                            color = if (sel) Color(0xFF3A1D00) else c.textSecondary)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (showQrRegisterDialog) {
                            QrCodeRegisterDialog(
                                existingQrCode = wakeUpQrCode,
                                isTestMode = showQrTestMode,
                                onDismiss = { showQrRegisterDialog = false },
                                onQrRegistered = { scanned ->
                                    wakeUpQrCode = scanned
                                }
                            )
                        }
                    }

                    // SOUND
                    item {
                        SectionCard(stringResource(R.string.alarm_sound_section)) {
                            // ── Custom track row (always visible) ──
                            if (customTrackUri.isNotEmpty()) {
                                val trackName = run {
                                    val raw = customTrackUri.substringAfterLast("/")
                                    val decoded = try {
                                        android.net.Uri.decode(raw)
                                    } catch (_: Exception) { raw }
                                    decoded.substringAfterLast("%2F").substringAfterLast("/")
                                        .removeSuffix(".mp3").removeSuffix(".m4a")
                                        .removeSuffix(".wav").removeSuffix(".ogg")
                                        .take(36).ifBlank { "Custom Track" }
                                }
                                val selCustom = soundPreset == "Custom Track"
                                val playCustom = isPreviewing == "Custom Track"
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selCustom) BrandBlue.copy(alpha = 0.12f) else c.surfaceVariant)
                                        .border(BorderStroke(1.dp, if (selCustom) BrandBlue else c.outlineColor), RoundedCornerShape(10.dp))
                                        .clickable { soundPreset = "Custom Track" }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        RadioButton(
                                            selected = selCustom,
                                            onClick = { soundPreset = "Custom Track" },
                                            colors = RadioButtonDefaults.colors(selectedColor = BrandBlue, unselectedColor = c.textDisabled)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Column {
                                            Text(
                                                if (trackName == "Custom Track") stringResource(R.string.custom_track) else trackName,
                                                color = if (selCustom) c.textPrimary else c.textSecondary,
                                                fontWeight = if (selCustom) FontWeight.Bold else FontWeight.Normal,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(stringResource(R.string.custom_track_sub), color = c.textDisabled, fontSize = 10.sp)
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            if (playCustom) { onStopPreview(); isPreviewing = null }
                                            else { onPlayPreview(customTrackUri, volume); isPreviewing = "Custom Track" }
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            if (playCustom) Icons.Default.Close else Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            tint = if (playCustom) DeleteRed else BrandBlue
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                            }

                            // ── Pick / Change track button — always visible ──
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.surfaceVariant)
                                    .border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(10.dp))
                                    .clickable { trackPicker.launch(arrayOf("audio/*")) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (customTrackUri.isNotEmpty()) stringResource(R.string.change_track) else stringResource(R.string.pick_from_device),
                                    color = c.textSecondary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }

                            Spacer(Modifier.height(8.dp))

                            // ── Built-in preset rows ──
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                presets.forEach { preset ->
                                    val sel  = preset == soundPreset
                                    val play = isPreviewing == preset
                                    Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (sel) BrandPurple.copy(alpha = 0.12f) else c.surfaceVariant).border(BorderStroke(1.dp, if (sel) BrandPurple else c.outlineColor), RoundedCornerShape(10.dp)).clickable { soundPreset = preset }.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            RadioButton(selected = sel, onClick = { soundPreset = preset }, colors = RadioButtonDefaults.colors(selectedColor = BrandPurple, unselectedColor = c.textDisabled))
                                            Spacer(Modifier.width(4.dp))
                                            Text(preset, color = if (sel) c.textPrimary else c.textSecondary, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, fontSize = 13.sp)
                                        }
                                        IconButton(onClick = { if (play) { onStopPreview(); isPreviewing = null } else { onPlayPreview(preset, volume); isPreviewing = preset } }, modifier = Modifier.size(32.dp)) {
                                            Icon(if (play) Icons.Default.Close else Icons.Default.PlayArrow, contentDescription = null, tint = if (play) DeleteRed else BrandPurple, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // VOLUME + VIBRATE
                    item {
                        SectionCard(stringResource(R.string.volume_vibration_section)) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Build, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(18.dp))
                                Slider(value = volume, onValueChange = { volume = it }, modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                                    colors = SliderDefaults.colors(thumbColor = BrandBlue, activeTrackColor = BrandBlue, inactiveTrackColor = c.surfaceVariant))
                                Icon(Icons.Default.Build, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Phone, contentDescription = null, tint = if (vibrate) BrandPurple else c.textDisabled, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.vibrate), color = c.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                                Switch(checked = vibrate, onCheckedChange = { vibrate = it },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = BrandPurple, uncheckedThumbColor = c.textDisabled, uncheckedTrackColor = c.surfaceVariant))
                            }
                        }
                    }
                }
                } // end ScrollableFadeBox

                fun buildCandidate(): Alarm {
                    syncTime()
                    val daysStr = if (alarmType == "WEEKLY") weeklyDays.filterValues { it }.keys.sorted().joinToString(",") else ""
                    val finalAlarmType = if (alarmType == "DAILY" && dailyMode == "INTERVAL") "CYCLIC" else alarmType
                    val interval = if (finalAlarmType == "CYCLIC") (cyclicInterval.toIntOrNull() ?: 1).coerceAtLeast(1) else 1
                    val validSnooze = snoozeMinutes.coerceIn(1, 180)
                    val finalSubtype = if (alarmType == "MONTHLY" || alarmType == "YEARLY") recurrenceSubtype else ""
                    val finalMonthlyDates = if (alarmType == "MONTHLY") {
                        if (recurrenceSubtype == "SELECTED_DATES") selectedDates.sorted().joinToString(",")
                        else baseDay.toString()
                    } else ""
                    val finalYearlyMonths = if (alarmType == "YEARLY") {
                        if (recurrenceSubtype == "SELECTED_MONTHS") selectedMonths.sorted().joinToString(",")
                        else (baseMonth + 1).toString()
                    } else ""
                    val finalOrdinal = if (recurrenceSubtype == "DAY_OF_WEEK") baseOrdinal else 0
                    val finalDow = if (recurrenceSubtype == "DAY_OF_WEEK") baseDow else 0
                    val recInterval = if (finalAlarmType in listOf("WEEKLY", "MONTHLY", "YEARLY")) {
                        (recurrenceInterval.toIntOrNull() ?: 1).coerceAtLeast(1)
                    } else 1

                    return Alarm(
                        id = if (isDuplicate) 0 else (alarm?.id ?: 0), label = label, hour = hour, minute = minute, isEnabled = true,
                        alarmType = finalAlarmType, weeklyDays = daysStr, cyclicIntervalDays = interval,
                        cyclicStartDate = baseDateMillis, soundPreset = soundPreset, customTrackUri = customTrackUri,
                        vibrate = vibrate, volume = volume, snoozeMinutes = validSnooze,
                        lastTriggeredTime = alarm?.lastTriggeredTime ?: 0L,
                        recurrenceSubtype = finalSubtype,
                        monthlyDates = finalMonthlyDates,
                        monthlyDayOrdinal = finalOrdinal,
                        monthlyDayOfWeek = finalDow,
                        yearlyMonths = finalYearlyMonths,
                        recurrenceInterval = recInterval,
                        groupId = if (isDuplicate) null else alarm?.groupId,
                        reminderEnabled = reminderEnabled,
                        reminderMinutes = reminderMinutes.coerceIn(1, 240),
                        skippedDates = if (isDuplicate) "" else (alarm?.skippedDates ?: ""),
                        wakeUpAssuranceEnabled = wakeUpAssuranceEnabled,
                        wakeUpMaxSnoozes = wakeUpMaxSnoozes.coerceIn(0, 10),
                        wakeUpChallengeType = wakeUpChallengeType,
                        wakeUpMathDifficulty = wakeUpMathDifficulty,
                        wakeUpMathCount = wakeUpMathCount.coerceIn(1, 5),
                        wakeUpStepsTarget = wakeUpStepsTarget.coerceIn(10, 200),
                        wakeUpQrCode = wakeUpQrCode
                    )
                }

                // Live conflict check
                val activeConflict: ConflictResult? = remember(hour, minute, alarmType, dailyMode, cyclicInterval, baseDateMillis, recurrenceSubtype, selectedDates.size, selectedMonths.size, isPm, hour12Str, hour24Str, minuteStr, existingAlarms) {
                    val candidate = buildCandidate()
                    AlarmConflictDetector.findConflict(
                        target = candidate,
                        existingAlarms = existingAlarms,
                        excludeAlarmId = if (isDuplicate) null else alarm?.id,
                        timeFormat = timeFormat
                    )
                }

                if (activeConflict != null) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(WarningAmber.copy(alpha = 0.15f))
                            .border(BorderStroke(1.dp, WarningAmber.copy(alpha = 0.4f)), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.conflict_warning_banner, activeConflict.timeFormatted, activeConflict.dayDescription),
                            color = WarningAmber,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                HorizontalDivider(color = c.outlineColor, modifier = Modifier.padding(vertical = 8.dp))

                var showConflictDialog by remember { mutableStateOf<ConflictResult?>(null) }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(48.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = c.textSecondary),
                        border = BorderStroke(1.dp, c.outlineColor), shape = RoundedCornerShape(12.dp)) {
                        Text(stringResource(R.string.cancel), fontWeight = FontWeight.Bold)
                    }
                    Button(onClick = {
                        val candidate = buildCandidate()
                        val conflict = AlarmConflictDetector.findConflict(
                            target = candidate,
                            existingAlarms = existingAlarms,
                            excludeAlarmId = if (isDuplicate) null else alarm?.id,
                            timeFormat = timeFormat
                        )
                        if (conflict != null) {
                            showConflictDialog = conflict
                        } else {
                            onSave(candidate)
                        }
                    }, modifier = Modifier.weight(1.6f).height(48.dp).testTag("save_alarm_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color(0xFF003166)),
                        shape = RoundedCornerShape(12.dp)) {
                        Text(stringResource(R.string.save_alarm), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    }
                }

                val currentConflict = showConflictDialog
                if (currentConflict != null) {
                    val c2 = LocalAppColors.current
                    val otherLabel = if (currentConflict.conflictingAlarm.label.isNotEmpty()) " (\"${currentConflict.conflictingAlarm.label}\")" else ""
                    AlertDialog(
                        onDismissRequest = { showConflictDialog = null },
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.conflict_dialog_title), fontWeight = FontWeight.Bold, fontSize = 17.sp, color = c2.textPrimary)
                            }
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.conflict_dialog_msg, currentConflict.timeFormatted, currentConflict.dayDescription, otherLabel),
                                fontSize = 13.sp,
                                color = c2.textPrimary
                            )
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    val toSave = buildCandidate()
                                    showConflictDialog = null
                                    onSave(toSave)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color(0xFF003166)),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(stringResource(R.string.btn_save_anyway), fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showConflictDialog = null }) {
                                Text(stringResource(R.string.btn_change_time), color = c2.textSecondary, fontWeight = FontWeight.SemiBold)
                            }
                        },
                        containerColor = c2.surfaceColor,
                        shape = RoundedCornerShape(16.dp)
                    )
                }
            }
        }
    }
}

// ════════════════════════════════════════════════════════
//  SETTINGS PAGE VIEW
// ════════════════════════════════════════════════════════
@Composable
fun SettingsPageView(
    bottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
    timeFormat: String,
    onTimeFormatChange: (String) -> Unit,
    lightWhiteness: Float = 0f,
    onLightWhitenessChange: (Float) -> Unit = {},
    appLanguage: String = "",
    onLanguageChange: (String) -> Unit = {},
    showHomeClock: Boolean = false,
    onShowHomeClockChange: (Boolean) -> Unit = {},
    timerAutoOpenOnFinish: Boolean = false,
    onTimerAutoOpenOnFinishChange: (Boolean) -> Unit = {},
    autoCheckUpdates: Boolean = false,
    onAutoCheckUpdatesChange: (Boolean) -> Unit = {},
    autoDownloadUpdates: Boolean = false,
    onAutoDownloadUpdatesChange: (Boolean) -> Unit = {},
    updateCheckResult: UpdateCheckResult = UpdateCheckResult.Idle,
    isDownloadingUpdate: Boolean = false,
    downloadedApkUri: Uri? = null,
    updateInstallState: UpdateInstallState = UpdateInstallState.Idle,
    onCheckUpdates: () -> Unit = {},
    onDownloadUpdate: (com.example.util.FDroidUpdateInfo) -> Unit = {},
    onInstallUpdate: (Uri) -> Unit = {},
    currentSubpage: String? = null,
    onSubpageChange: (String?) -> Unit = {},
    onScrollingChange: (Boolean) -> Unit = {}
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val installedVersion = remember(context) { ReleaseNotes.getInstalledVersion(context) }

    // Helper functions to check permissions live
    fun checkNotif(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    fun checkExactAlarm(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            am?.canScheduleExactAlarms() ?: true
        } else true
    }

    fun checkFullScreenIntent(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.canUseFullScreenIntent() ?: true
        } else true
    }

    fun checkOverlay(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else true
    }

    var notifGranted      by remember { mutableStateOf(checkNotif()) }
    var exactAlarmGranted by remember { mutableStateOf(checkExactAlarm()) }
    var fullScreenGranted by remember { mutableStateOf(checkFullScreenIntent()) }
    var overlayGranted    by remember { mutableStateOf(checkOverlay()) }
    // Subpage state hoisted to AlarmDashboard for bottom-bar navigation reset

    // Re-check all permissions every time the user returns from system settings (ON_RESUME)
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                notifGranted      = checkNotif()
                exactAlarmGranted = checkExactAlarm()
                fullScreenGranted = checkFullScreenIntent()
                overlayGranted    = checkOverlay()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    if (currentSubpage != null) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSubpageChange(null) }
                    .padding(vertical = 8.dp, horizontal = 4.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back_to_settings), tint = BrandBlue, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.back_to_settings), color = BrandBlue, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
            }

            when (currentSubpage) {
                "About" -> AboutPageView(bottomPadding = bottomPadding, onScrollingChange = onScrollingChange)
                "General" -> {
                    val subScroll = rememberScrollState()
                    LaunchedEffect(subScroll.isScrollInProgress) { onScrollingChange(subScroll.isScrollInProgress) }
                    ScrollableFadeBox(canScrollForward = subScroll.canScrollForward, fadeColor = c.appBackground, fadeHeight = 96.dp, modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(subScroll).padding(bottom = bottomPadding + 36.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(stringResource(R.string.setting_cat_general), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = c.textSecondary, letterSpacing = 1.2.sp)

                        var showLanguagePicker by remember { mutableStateOf(false) }
                        val currentLanguageObj = LocaleManager.SUPPORTED_LANGUAGES.find { it.code == appLanguage }
                            ?: LocaleManager.SUPPORTED_LANGUAGES.first()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.surfaceColor)
                    .border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(14.dp))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(BrandBlue.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Language, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                stringResource(R.string.setting_language_title),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = c.textPrimary
                            )
                            Text(
                                stringResource(R.string.setting_language_subtitle),
                                fontSize = 11.sp,
                                color = c.textSecondary
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Currently selected language chip / expander
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surfaceVariant)
                        .border(BorderStroke(1.dp, if (showLanguagePicker) BrandBlue else c.outlineColor), RoundedCornerShape(10.dp))
                        .clickable { showLanguagePicker = !showLanguagePicker }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(currentLanguageObj.flagEmoji, fontSize = 18.sp)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                currentLanguageObj.nativeName,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = BrandBlue
                            )
                            if (currentLanguageObj.code.isNotEmpty()) {
                                Text(
                                    currentLanguageObj.englishName,
                                    fontSize = 11.sp,
                                    color = c.textSecondary
                                )
                            }
                        }
                    }
                    Icon(
                        if (showLanguagePicker) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = BrandBlue,
                        modifier = Modifier.size(22.dp)
                    )
                }

                AnimatedVisibility(
                    visible = showLanguagePicker,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surfaceVariant)
                            .padding(4.dp)
                    ) {
                        LocaleManager.SUPPORTED_LANGUAGES.forEach { lang ->
                            val isSel = lang.code == appLanguage
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSel) BrandBlue.copy(alpha = 0.2f) else Color.Transparent)
                                    .clickable {
                                        showLanguagePicker = false
                                        onLanguageChange(lang.code)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(lang.flagEmoji, fontSize = 16.sp)
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            lang.nativeName,
                                            fontSize = 13.sp,
                                            fontWeight = if (isSel) FontWeight.ExtraBold else FontWeight.Normal,
                                            color = if (isSel) BrandBlue else c.textPrimary
                                        )
                                        if (lang.code.isNotEmpty()) {
                                            Text(
                                                lang.englishName,
                                                fontSize = 10.sp,
                                                color = c.textSecondary
                                            )
                                        }
                                    }
                                }
                                if (isSel) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
                    }
                    } // end ScrollableFadeBox
                }
                "Appearance" -> {
                    val subScroll = rememberScrollState()
                    LaunchedEffect(subScroll.isScrollInProgress) { onScrollingChange(subScroll.isScrollInProgress) }
                    ScrollableFadeBox(canScrollForward = subScroll.canScrollForward, fadeColor = c.appBackground, fadeHeight = 96.dp, modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(subScroll).padding(bottom = bottomPadding + 36.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(stringResource(R.string.setting_cat_appearance), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = c.textSecondary, letterSpacing = 1.2.sp)

                        // ── APPEARANCE — Theme Mode ──
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(c.surfaceColor)
                .border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(14.dp))
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Build, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.setting_theme_title), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = c.textPrimary)
            }
            Spacer(Modifier.height(12.dp))
            // Dark row: Pure Dark + Dark
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.surfaceVariant).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    Triple("Pure Dark", "🌑", stringResource(R.string.theme_pure_dark)),
                    Triple("Dark", "🌙", stringResource(R.string.theme_dark))
                ).forEach { (mode, emoji, label) ->
                    val selected = themeMode == mode
                    Box(
                        modifier = Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(8.dp))
                            .background(if (selected) Color(0xFF1A1A2E) else Color.Transparent)
                            .border(BorderStroke(if (selected) 1.5.dp else 0.dp, if (selected) BrandBlue else Color.Transparent), RoundedCornerShape(8.dp))
                            .clickable { onThemeModeChange(mode) },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(emoji, fontSize = 13.sp)
                            Text(label, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = if (selected) BrandBlue else c.textSecondary)
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            // Light row: System + Light
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.surfaceVariant).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    Triple("System", "⚙️", stringResource(R.string.theme_system)),
                    Triple("Light", "☀️", stringResource(R.string.theme_light))
                ).forEach { (mode, emoji, label) ->
                    val selected = themeMode == mode
                    Box(
                        modifier = Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(8.dp))
                            .background(if (selected) BrandBlue else Color.Transparent)
                            .clickable { onThemeModeChange(mode) },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(emoji, fontSize = 13.sp)
                            Text(label, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = if (selected) Color(0xFF003166) else c.textSecondary)
                        }
                    }
                }
            }
            // Whiteness slider — only shown when Light mode is active
            AnimatedVisibility(visible = themeMode == "Light") {
                Column {
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.WbSunny, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.background_brightness), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = c.textPrimary, modifier = Modifier.weight(1f))
                        Text("${(lightWhiteness * 100).toInt()}%", fontSize = 12.sp, color = WarningAmber, fontWeight = FontWeight.ExtraBold)
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.tinted), fontSize = 10.sp, color = c.textDisabled)
                        Slider(
                            value = lightWhiteness,
                            onValueChange = { onLightWhitenessChange(it) },
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                            colors = SliderDefaults.colors(thumbColor = WarningAmber, activeTrackColor = WarningAmber, inactiveTrackColor = c.outlineColor)
                        )
                        Text(stringResource(R.string.pure_white), fontSize = 10.sp, color = c.textDisabled)
                    }
                }
            }
        }


        // ── CLOCK DISPLAY FORMAT (12H / 24H) ──
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(c.surfaceColor)
                .border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(14.dp))
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Notifications, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.setting_clock_format_title), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = c.textPrimary)
            }
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.setting_clock_format_subtitle), fontSize = 12.sp, color = c.textSecondary)
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.surfaceVariant)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("12H" to stringResource(R.string.time_format_12h), "24H" to stringResource(R.string.time_format_24h)).forEach { (fmt, lbl) ->
                    val selected = timeFormat == fmt
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) BrandBlue else Color.Transparent)
                            .clickable { onTimeFormatChange(fmt) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lbl,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (selected) Color(0xFF003166) else c.textSecondary
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = c.outlineColor.copy(alpha = 0.5f))
            Spacer(Modifier.height(10.dp))

            // Toggle to show/hide live clock & date on home screen
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.setting_show_home_clock_title),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = c.textPrimary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        stringResource(R.string.setting_show_home_clock_subtitle),
                        fontSize = 11.sp,
                        color = c.textSecondary
                    )
                }
                Switch(
                    checked = showHomeClock,
                    onCheckedChange = onShowHomeClockChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = BrandBlue,
                        uncheckedThumbColor = c.textDisabled,
                        uncheckedTrackColor = c.surfaceVariant
                    )
                )
            }
        }
                    }
                    } // end ScrollableFadeBox
                }
                "TimersAndAlerts" -> {
                    val subScroll = rememberScrollState()
                    LaunchedEffect(subScroll.isScrollInProgress) { onScrollingChange(subScroll.isScrollInProgress) }
                    ScrollableFadeBox(canScrollForward = subScroll.canScrollForward, fadeColor = c.appBackground, fadeHeight = 96.dp, modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(subScroll).padding(bottom = bottomPadding + 36.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(stringResource(R.string.setting_cat_behavior), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = c.textSecondary, letterSpacing = 1.2.sp)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(c.surfaceColor)
                .border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(14.dp))
                .padding(16.dp)
        ) {
            // Toggle to auto-open app when a timer finishes while in another app
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.setting_timer_auto_open_title),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = c.textPrimary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        stringResource(R.string.setting_timer_auto_open_subtitle),
                        fontSize = 11.sp,
                        color = c.textSecondary
                    )
                }
                Switch(
                    checked = timerAutoOpenOnFinish,
                    onCheckedChange = onTimerAutoOpenOnFinishChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = BrandBlue,
                        uncheckedThumbColor = c.textDisabled,
                        uncheckedTrackColor = c.surfaceVariant
                    )
                )
            }
        }
                    }
                    } // end ScrollableFadeBox
                }
                "Updates" -> {
                    val subScroll = rememberScrollState()
                    LaunchedEffect(subScroll.isScrollInProgress) { onScrollingChange(subScroll.isScrollInProgress) }
                    ScrollableFadeBox(canScrollForward = subScroll.canScrollForward, fadeColor = c.appBackground, fadeHeight = 96.dp, modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(subScroll).padding(bottom = bottomPadding + 36.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(stringResource(R.string.setting_cat_updates), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = c.textSecondary, letterSpacing = 1.2.sp)

                        // Check for updates card
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.surfaceColor)
                                .border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(14.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val installedVer = remember(context) { ReleaseNotes.getInstalledVersion(context) }
                            Text(stringResource(R.string.check_for_updates_title), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = c.textPrimary)
                            Text(
                                "Installed: v${installedVer.versionName} (${installedVer.versionCode}) • Source: F-Droid",
                                fontSize = 12.sp,
                                color = c.textSecondary
                            )

                            Button(
                                onClick = onCheckUpdates,
                                enabled = updateCheckResult !is UpdateCheckResult.Checking,
                                modifier = Modifier.fillMaxWidth().height(44.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color(0xFF003166))
                            ) {
                                if (updateCheckResult is UpdateCheckResult.Checking) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF003166))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.update_checking), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                                } else {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.btn_check_updates), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                                }
                            }

                            when (updateCheckResult) {
                                is UpdateCheckResult.UpToDate -> {
                                    Text(stringResource(R.string.update_up_to_date), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SuccessGreen)
                                }
                                is UpdateCheckResult.Error -> {
                                    Text(updateCheckResult.message, fontSize = 12.sp, color = DeleteRed)
                                }
                                is UpdateCheckResult.UpdateAvailable -> {
                                    val info = updateCheckResult.info
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(BrandBlue.copy(alpha = 0.12f))
                                            .border(BorderStroke(1.dp, BrandBlue.copy(alpha = 0.4f)), RoundedCornerShape(10.dp))
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            "Latest: v${info.latestVersionName} (${info.latestVersionCode})",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = BrandBlue
                                        )
                                        Text(
                                            "Download source: ${info.source}",
                                            fontSize = 11.sp,
                                            color = c.textSecondary
                                        )
                                        when (val st = updateInstallState) {
                                            is UpdateInstallState.Downloading -> {
                                                if (st.progressPercent in 0..100) {
                                                    LinearProgressIndicator(
                                                        progress = { st.progressPercent / 100f },
                                                        modifier = Modifier.fillMaxWidth(),
                                                        color = BrandBlue
                                                    )
                                                    Text("${st.statusText} (${st.progressPercent}%)", fontSize = 11.sp, color = BrandBlue, fontWeight = FontWeight.Bold)
                                                } else {
                                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = BrandBlue)
                                                    Text(st.statusText, fontSize = 11.sp, color = BrandBlue, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                            is UpdateInstallState.ReadyToInstall -> {
                                                Text("APK verified and ready to install.", fontSize = 11.sp, color = SuccessGreen, fontWeight = FontWeight.Medium)
                                                Button(
                                                    onClick = { onInstallUpdate(downloadedApkUri ?: Uri.EMPTY) },
                                                    modifier = Modifier.fillMaxWidth().height(40.dp),
                                                    shape = RoundedCornerShape(8.dp),
                                                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = Color.White)
                                                ) {
                                                    Text(stringResource(R.string.btn_install_now), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                }
                                            }
                                            is UpdateInstallState.WaitingForPermission -> {
                                                Text(
                                                    "Waiting for 'Install unknown apps' permission. Return here after enabling it to auto-resume installation.",
                                                    fontSize = 11.sp,
                                                    color = c.textPrimary
                                                )
                                                Button(
                                                    onClick = { onInstallUpdate(downloadedApkUri ?: Uri.EMPTY) },
                                                    modifier = Modifier.fillMaxWidth().height(40.dp),
                                                    shape = RoundedCornerShape(8.dp),
                                                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color(0xFF003166))
                                                ) {
                                                    Text("Allow & Install", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                }
                                            }
                                            is UpdateInstallState.Error -> {
                                                Text(st.message, fontSize = 11.sp, color = DeleteRed)
                                                Button(
                                                    onClick = { onDownloadUpdate(info) },
                                                    modifier = Modifier.fillMaxWidth().height(40.dp),
                                                    shape = RoundedCornerShape(8.dp),
                                                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color(0xFF003166))
                                                ) {
                                                    Text("Retry Download", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                }
                                            }
                                            else -> {
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Button(
                                                        onClick = { onDownloadUpdate(info) },
                                                        modifier = Modifier.weight(1f).height(40.dp),
                                                        shape = RoundedCornerShape(8.dp),
                                                        colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color(0xFF003166))
                                                    ) {
                                                        Text(stringResource(R.string.btn_download), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                    }
                                                    OutlinedButton(
                                                        onClick = { AppUpdateManager.openFDroidPage(context, info.fdroidPageUrl) },
                                                        modifier = Modifier.weight(1f).height(40.dp),
                                                        shape = RoundedCornerShape(8.dp)
                                                    ) {
                                                        Text("Open F-Droid", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = BrandBlue)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                else -> {}
                            }
                        }

                        // Auto-check & auto-download toggles
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.surfaceColor)
                                .border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(14.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(stringResource(R.string.setting_auto_check_updates_title), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = c.textPrimary)
                                    Spacer(Modifier.height(2.dp))
                                    Text(stringResource(R.string.setting_auto_check_updates_sub), fontSize = 11.sp, color = c.textSecondary)
                                }
                                Switch(
                                    checked = autoCheckUpdates,
                                    onCheckedChange = onAutoCheckUpdatesChange,
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = BrandBlue, uncheckedThumbColor = c.textDisabled, uncheckedTrackColor = c.surfaceVariant)
                                )
                            }
                            HorizontalDivider(color = c.outlineColor.copy(alpha = 0.5f))
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(stringResource(R.string.setting_auto_download_updates_title), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = c.textPrimary)
                                    Spacer(Modifier.height(2.dp))
                                    Text(stringResource(R.string.setting_auto_download_updates_sub), fontSize = 11.sp, color = c.textSecondary)
                                }
                                Switch(
                                    checked = autoDownloadUpdates,
                                    onCheckedChange = onAutoDownloadUpdatesChange,
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = BrandBlue, uncheckedThumbColor = c.textDisabled, uncheckedTrackColor = c.surfaceVariant)
                                )
                            }
                        }
                    }
                    } // end ScrollableFadeBox
                }
                "Permissions" -> {
                    val subScroll = rememberScrollState()
                    LaunchedEffect(subScroll.isScrollInProgress) { onScrollingChange(subScroll.isScrollInProgress) }
                    ScrollableFadeBox(canScrollForward = subScroll.canScrollForward, fadeColor = c.appBackground, fadeHeight = 96.dp, modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(subScroll).padding(bottom = bottomPadding + 36.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(stringResource(R.string.setting_permissions_title).uppercase(), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = c.textSecondary, letterSpacing = 1.2.sp)

        // ── PERMISSIONS & SYSTEM ACCESS ──
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(c.surfaceColor)
                .border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.setting_permissions_title), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = c.textPrimary)
            }
            Text(stringResource(R.string.setting_permissions_subtitle), fontSize = 12.sp, color = c.textSecondary)
            Spacer(Modifier.height(4.dp))

            PermissionRowItem(
                title = stringResource(R.string.perm_notifications),
                subtitle = stringResource(R.string.perm_notifications_sub),
                isGranted = notifGranted,
                onClickManage = {
                    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        }
                    } else {
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                    }
                    context.startActivity(intent)
                }
            )

            PermissionRowItem(
                title = stringResource(R.string.perm_exact_alarm),
                subtitle = stringResource(R.string.perm_exact_alarm_sub),
                isGranted = exactAlarmGranted,
                onClickManage = {
                    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                    } else {
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                    }
                    context.startActivity(intent)
                }
            )

            PermissionRowItem(
                title = stringResource(R.string.perm_fullscreen),
                subtitle = stringResource(R.string.perm_fullscreen_sub),
                isGranted = fullScreenGranted,
                onClickManage = {
                    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}"))
                    } else {
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                    }
                    context.startActivity(intent)
                }
            )

            PermissionRowItem(
                title = stringResource(R.string.perm_overlay),
                subtitle = stringResource(R.string.perm_overlay_sub),
                isGranted = overlayGranted,
                onClickManage = {
                    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                    context.startActivity(intent)
                }
            )
        }
                    }
                    } // end ScrollableFadeBox
                }
            }
        }
    } else {
        val hubScroll = rememberScrollState()
        LaunchedEffect(hubScroll.isScrollInProgress) { onScrollingChange(hubScroll.isScrollInProgress) }
        ScrollableFadeBox(canScrollForward = hubScroll.canScrollForward, fadeColor = c.appBackground, fadeHeight = 96.dp, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(hubScroll).padding(bottom = bottomPadding + 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.settings_title), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = c.textSecondary, letterSpacing = 1.2.sp)

            SettingsCategoryRow(
                icon = Icons.Default.Language,
                title = stringResource(R.string.setting_cat_general),
                description = stringResource(R.string.setting_desc_general),
                onClick = { onSubpageChange("General") }
            )

            SettingsCategoryRow(
                icon = Icons.Default.Build,
                title = stringResource(R.string.setting_cat_appearance),
                description = stringResource(R.string.setting_desc_appearance),
                onClick = { onSubpageChange("Appearance") }
            )

            SettingsCategoryRow(
                icon = Icons.Default.Notifications,
                title = stringResource(R.string.setting_cat_behavior),
                description = stringResource(R.string.setting_desc_behavior),
                onClick = { onSubpageChange("TimersAndAlerts") }
            )

            val missingPerms = (!notifGranted || !exactAlarmGranted || !fullScreenGranted || !overlayGranted)
            SettingsCategoryRow(
                icon = Icons.Default.Lock,
                title = stringResource(R.string.setting_permissions_title),
                description = stringResource(R.string.setting_desc_permissions),
                accentTint = if (missingPerms) WarningAmber else BrandBlue,
                onClick = { onSubpageChange("Permissions") }
            )

            SettingsCategoryRow(
                icon = Icons.Default.Refresh,
                title = stringResource(R.string.setting_cat_updates),
                description = stringResource(R.string.setting_desc_updates),
                accentTint = if (updateCheckResult is UpdateCheckResult.UpdateAvailable) SuccessGreen else BrandBlue,
                onClick = { onSubpageChange("Updates") }
            )

            Spacer(Modifier.height(4.dp))

            SettingsCategoryRow(
                icon = Icons.Default.Info,
                title = stringResource(R.string.about_cyclic_alarms),
                description = stringResource(R.string.about_cyclic_alarms_subtitle, installedVersion.versionName),
                highlighted = true,
                onClick = { onSubpageChange("About") }
            )
        }
        } // end ScrollableFadeBox
    }
} // end SettingsPageView

@Composable
private fun SettingsCategoryRow(
    icon: ImageVector,
    title: String,
    description: String,
    accentTint: Color = BrandBlue,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val c = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.surfaceColor)
            .border(BorderStroke(1.dp, if (highlighted) BrandBlue.copy(alpha = 0.4f) else c.outlineColor), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier.size(40.dp).background(accentTint.copy(alpha = 0.15f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accentTint, modifier = Modifier.size(21.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = c.textPrimary)
                Spacer(Modifier.height(2.dp))
                Text(description, fontSize = 12.sp, color = c.textSecondary, lineHeight = 16.sp)
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = accentTint, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun PermissionRowItem(
    title: String,
    subtitle: String,
    isGranted: Boolean,
    onClickManage: () -> Unit
) {
    val c = LocalAppColors.current
    val bg = if (isGranted) SuccessGreen.copy(alpha = 0.1f) else DeleteRed.copy(alpha = 0.12f)
    val borderCol = if (isGranted) SuccessGreen.copy(alpha = 0.35f) else DeleteRed.copy(alpha = 0.4f)
    val statusCol = if (isGranted) SuccessGreen else DeleteRed
    val statusText = if (isGranted) stringResource(R.string.badge_granted) else stringResource(R.string.badge_disabled)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(BorderStroke(1.dp, borderCol), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                color = c.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(statusCol.copy(alpha = 0.2f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = statusText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = statusCol
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = c.textSecondary,
                lineHeight = 15.sp,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(12.dp))
            Button(
                onClick = onClickManage,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(34.dp),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isGranted) BrandBlue else DeleteRed,
                    contentColor = if (isGranted) Color(0xFF003166) else Color.White
                ),
                elevation = ButtonDefaults.buttonElevation(0.dp)
            ) {
                Text(
                    text = if (isGranted) stringResource(R.string.btn_manage) else stringResource(R.string.btn_fix_now),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

// ════════════════════════════════════════════════════════
//  PERMISSION GATE ITEM  (used in blocking screen)
// ════════════════════════════════════════════════════════
@Composable
private fun PermissionGateItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    onOpenSettings: () -> Unit
) {
    val c = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(DeleteRed.copy(alpha = 0.10f))
            .border(BorderStroke(1.dp, DeleteRed.copy(alpha = 0.45f)), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(DeleteRed.copy(alpha = 0.15f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = DeleteRed, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = c.textPrimary)
            Text(description, fontSize = 11.sp, color = c.textSecondary, lineHeight = 15.sp)
        }
        Spacer(Modifier.width(10.dp))
        Button(
            onClick = onOpenSettings,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            colors = ButtonDefaults.buttonColors(containerColor = DeleteRed, contentColor = Color.White),
            modifier = Modifier.height(38.dp)
        ) {
            Text(stringResource(R.string.btn_grant), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
        }
    }
}

// ════════════════════════════════════════════════════════
//  ABOUT PAGE VIEW
// ════════════════════════════════════════════════════════
// ════════════════════════════════════════════════════════
//  MULTI-TIMER SCREEN (Unlimited concurrent timers)
// ════════════════════════════════════════════════════════
@Composable
fun TimerScreen(
    bottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
    isCompactView: Boolean = false,
    onToggleCompactView: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onScrollingChange: (Boolean) -> Unit = {}
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val installedVersion = remember(context) { ReleaseNotes.getInstalledVersion(context) }
    val timers by com.example.service.TimerStopwatchState.timers.collectAsStateWithLifecycle()

    // Ensure at least one timer exists initially
    LaunchedEffect(Unit) {
        if (timers.isEmpty()) {
            val id = com.example.service.TimerStopwatchState.addTimer()
            com.example.service.TimerStopwatchState.setTimerDuration(id, 5 * 60 * 1000L)
        }
    }

    // Auto-start foreground service whenever any timer or stopwatch is running
    val anyRunning = timers.any { it.isRunning }
    LaunchedEffect(anyRunning) {
        if (anyRunning) {
            com.example.service.TimerStopwatchService.start(context)
        }
    }

    val timerScrollState = rememberScrollState()
    LaunchedEffect(timerScrollState.isScrollInProgress) { onScrollingChange(timerScrollState.isScrollInProgress) }
    ScrollableFadeBox(
        canScrollForward = timerScrollState.canScrollForward,
        fadeColor = c.appBackground,
        fadeHeight = 96.dp,
        modifier = Modifier.fillMaxSize()
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(timerScrollState)
            .padding(bottom = bottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (isCompactView) 8.dp else 16.dp)
    ) {
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.timers_header, timers.size),
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = c.textSecondary,
                letterSpacing = 1.2.sp
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onToggleCompactView,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (isCompactView) Icons.Default.ViewAgenda else Icons.AutoMirrored.Filled.List,
                        contentDescription = "Toggle Compact Timer View",
                        tint = c.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Button(
                    onClick = {
                        val newId = com.example.service.TimerStopwatchState.addTimer()
                        com.example.service.TimerStopwatchState.setTimerDuration(newId, 5 * 60 * 1000L)
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color(0xFF003166)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.add_timer), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = stringResource(R.string.nav_settings),
                        tint = c.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        timers.forEachIndexed { index, timer ->
            MultiTimerCard(
                timer = timer,
                displayIndex = index + 1,
                canRemove = timers.size > 1,
                isCompactView = isCompactView,
                onStart = {
                    com.example.service.TimerStopwatchState.startTimer(timer.id)
                    com.example.service.TimerStopwatchService.start(context)
                },
                onPause = {
                    com.example.service.TimerStopwatchState.pauseTimer(timer.id)
                    com.example.service.TimerStopwatchService.syncOrStop(context)
                },
                onReset = {
                    if (timer.isFinished) {
                        com.example.service.TimerStopwatchService.stopAlert(context)
                    } else {
                        com.example.service.TimerStopwatchState.resetTimer(timer.id)
                        com.example.service.TimerStopwatchService.syncOrStop(context)
                    }
                },
                onClear = {
                    com.example.service.TimerStopwatchService.stopAlert(context)
                },
                onRemove = {
                    val wasFinished = timer.isFinished
                    com.example.service.TimerStopwatchState.removeTimer(timer.id)
                    if (wasFinished) {
                        com.example.service.TimerStopwatchService.stopAlert(context)
                    } else {
                        com.example.service.TimerStopwatchService.syncOrStop(context)
                    }
                },
                onRename = { newName ->
                    com.example.service.TimerStopwatchState.updateLabel(timer.id, newName)
                    com.example.util.WidgetTileSyncHelper.refreshTilesAndWidgets(context)
                },
                onSetDuration = { ms ->
                    com.example.service.TimerStopwatchState.setTimerDuration(timer.id, ms)
                }
            )
        }
    }
    } // end ScrollableFadeBox
}

@Composable
private fun MultiTimerCard(
    timer: com.example.service.TimerInstance,
    displayIndex: Int = 1,
    canRemove: Boolean,
    isCompactView: Boolean = false,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onClear: () -> Unit,
    onRemove: () -> Unit,
    onRename: (String) -> Unit,
    onSetDuration: (Long) -> Unit
) {
    val c = LocalAppColors.current
    var inputHours by remember(timer.id, timer.totalMs) { mutableStateOf("%02d".format(timer.totalMs / 3_600_000L)) }
    var inputMinutes by remember(timer.id, timer.totalMs) { mutableStateOf("%02d".format((timer.totalMs / 60_000L) % 60)) }
    var inputSeconds by remember(timer.id, timer.totalMs) { mutableStateOf("%02d".format((timer.totalMs / 1_000L) % 60)) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDurationDialog by remember { mutableStateOf(false) }

    val progress = if (timer.totalMs == 0L) 0f else (timer.remainingMs.toFloat() / timer.totalMs.toFloat())
    val remH = timer.remainingMs / 3_600_000L
    val remM = (timer.remainingMs / 60_000L) % 60
    val remS = (timer.remainingMs / 1_000L) % 60

    val infiniteTransition = rememberInfiniteTransition(label = "flash_${timer.id}")
    val flashAlpha by infiniteTransition.animateFloat(
        initialValue = 1f, targetValue = 0.2f,
        animationSpec = infiniteRepeatable(tween(500, easing = LinearEasing)), label = "flash"
    )
    val displayAlpha = if (timer.isFinished) flashAlpha else 1f

    val timerLabel = if (!timer.isCustomLabel) {
        stringResource(R.string.timer_default_name, displayIndex)
    } else timer.label

    if (showRenameDialog) {
        var draftName by remember { mutableStateOf(if (timer.isCustomLabel) timer.label else "") }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = c.surfaceColor,
            title = {
                Text(
                    stringResource(R.string.rename_timer_title),
                    fontWeight = FontWeight.ExtraBold,
                    color = c.textPrimary,
                    fontSize = 16.sp
                )
            },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { if (it.length <= 40) draftName = it },
                    placeholder = { Text(timerLabel, color = c.textSecondary) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandBlue,
                        unfocusedBorderColor = c.outlineColor,
                        focusedTextColor = c.textPrimary,
                        unfocusedTextColor = c.textPrimary
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRename(draftName)
                        showRenameDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
                ) {
                    Text(stringResource(R.string.save), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text(stringResource(R.string.cancel), color = c.textSecondary)
                }
            }
        )
    }

    if (showDurationDialog) {
        var dH by remember { mutableStateOf("%02d".format(timer.totalMs / 3_600_000L)) }
        var dM by remember { mutableStateOf("%02d".format((timer.totalMs / 60_000L) % 60)) }
        var dS by remember { mutableStateOf("%02d".format((timer.totalMs / 1_000L) % 60)) }
        AlertDialog(
            onDismissRequest = { showDurationDialog = false },
            containerColor = c.surfaceColor,
            title = {
                Text(
                    timerLabel,
                    fontWeight = FontWeight.ExtraBold,
                    color = c.textPrimary,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        TimerInputField(
                            value = dH, label = stringResource(R.string.unit_hh), tag = "dlg_h_${timer.id}",
                            onValueChange = { if (it.length <= 2 && it.all(Char::isDigit)) dH = it }
                        )
                        Text(":", fontSize = 22.sp, fontWeight = FontWeight.Black, color = BrandBlue, modifier = Modifier.padding(horizontal = 2.dp))
                        TimerInputField(
                            value = dM, label = stringResource(R.string.unit_mm), tag = "dlg_m_${timer.id}",
                            onValueChange = { if (it.length <= 2 && it.all(Char::isDigit)) dM = it }
                        )
                        Text(":", fontSize = 22.sp, fontWeight = FontWeight.Black, color = BrandBlue, modifier = Modifier.padding(horizontal = 2.dp))
                        TimerInputField(
                            value = dS, label = stringResource(R.string.unit_ss), tag = "dlg_s_${timer.id}",
                            onValueChange = { if (it.length <= 2 && it.all(Char::isDigit)) dS = it }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("1m" to 60_000L, "5m" to 300_000L, "10m" to 600_000L, "15m" to 900_000L).forEach { (lbl, ms) ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(BrandBlue.copy(alpha = 0.12f))
                                    .border(BorderStroke(1.dp, BrandBlue.copy(alpha = 0.3f)), RoundedCornerShape(10.dp))
                                    .clickable {
                                        dH = "%02d".format(ms / 3_600_000L)
                                        dM = "%02d".format((ms / 60_000L) % 60)
                                        dS = "00"
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(lbl, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BrandBlue)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val ms = ((dH.toLongOrNull() ?: 0L) * 3600 + (dM.toLongOrNull() ?: 0L) * 60 + (dS.toLongOrNull() ?: 0L)) * 1000L
                        onSetDuration(ms)
                        showDurationDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
                ) {
                    Text(stringResource(R.string.save), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDurationDialog = false }) {
                    Text(stringResource(R.string.cancel), color = c.textSecondary)
                }
            }
        )
    }

    if (isCompactView) {
        val isIdle = !timer.isRunning && timer.remainingMs == timer.totalMs && !timer.isFinished
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(c.surfaceColor)
                .border(
                    BorderStroke(
                        1.dp,
                        if (timer.isFinished) DeleteRed else if (timer.isRunning) BrandBlue else c.outlineColor
                    ),
                    RoundedCornerShape(12.dp)
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { showRenameDialog = true }
                            .padding(horizontal = 2.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = timerLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (timer.isRunning) CyclicAccent else c.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = stringResource(R.string.rename_timer_title),
                            tint = c.textSecondary,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = if (isIdle) Modifier.clip(RoundedCornerShape(6.dp)).clickable { showDurationDialog = true } else Modifier
                    ) {
                        Text(
                            text = String.format("%02d:%02d:%02d", remH, remM, remS),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            color = (if (timer.isFinished) DeleteRed else c.textPrimary).copy(alpha = displayAlpha)
                        )
                        if (timer.isFinished) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.times_up),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = DeleteRed.copy(alpha = displayAlpha)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = onReset,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(9.dp))
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.reset), tint = c.textSecondary, modifier = Modifier.size(16.dp))
                    }

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (timer.isFinished) DeleteRed else if (timer.isRunning) WarningAmber else BrandBlue)
                            .clickable {
                                if (timer.isFinished) onClear()
                                else if (timer.isRunning) onPause()
                                else onStart()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (timer.isFinished) Icons.Default.Close else if (timer.isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = if (timer.isFinished) Color.White else Color(0xFF003166),
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (canRemove) {
                        IconButton(onClick = onRemove, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Timer", tint = DeleteRed, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = if (timer.isFinished) DeleteRed else BrandBlue,
                trackColor = c.surfaceVariant,
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.surfaceColor)
            .border(
                BorderStroke(
                    1.dp,
                    if (timer.isFinished) DeleteRed else if (timer.isRunning) BrandBlue else c.outlineColor
                ),
                RoundedCornerShape(16.dp)
            )
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showRenameDialog = true }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = timerLabel,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (timer.isRunning) CyclicAccent else c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(5.dp))
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = stringResource(R.string.rename_timer_title),
                    tint = c.textSecondary,
                    modifier = Modifier.size(13.dp)
                )
            }
            if (canRemove) {
                IconButton(onClick = onRemove, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete Timer", tint = DeleteRed, modifier = Modifier.size(16.dp))
                }
            }
        }

        if (!timer.isRunning && timer.remainingMs == timer.totalMs && !timer.isFinished) {
            // Edit duration mode
            val focusMgr = LocalFocusManager.current
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                TimerInputField(
                    value = inputHours, label = stringResource(R.string.unit_hh), tag = "h_${timer.id}",
                    onValueChange = {
                        if (it.length <= 2 && it.all(Char::isDigit)) {
                            inputHours = it
                            val ms = ((inputHours.toLongOrNull() ?: 0L) * 3600 + (inputMinutes.toLongOrNull() ?: 0L) * 60 + (inputSeconds.toLongOrNull() ?: 0L)) * 1000L
                            onSetDuration(ms)
                        }
                    }
                )
                Text(":", fontSize = 24.sp, fontWeight = FontWeight.Black, color = BrandBlue, modifier = Modifier.padding(horizontal = 2.dp))
                TimerInputField(
                    value = inputMinutes, label = stringResource(R.string.unit_mm), tag = "m_${timer.id}",
                    onValueChange = {
                        if (it.length <= 2 && it.all(Char::isDigit)) {
                            inputMinutes = it
                            val ms = ((inputHours.toLongOrNull() ?: 0L) * 3600 + (inputMinutes.toLongOrNull() ?: 0L) * 60 + (inputSeconds.toLongOrNull() ?: 0L)) * 1000L
                            onSetDuration(ms)
                        }
                    }
                )
                Text(":", fontSize = 24.sp, fontWeight = FontWeight.Black, color = BrandBlue, modifier = Modifier.padding(horizontal = 2.dp))
                TimerInputField(
                    value = inputSeconds, label = stringResource(R.string.unit_ss), tag = "s_${timer.id}",
                    onValueChange = {
                        if (it.length <= 2 && it.all(Char::isDigit)) {
                            inputSeconds = it
                            val ms = ((inputHours.toLongOrNull() ?: 0L) * 3600 + (inputMinutes.toLongOrNull() ?: 0L) * 60 + (inputSeconds.toLongOrNull() ?: 0L)) * 1000L
                            onSetDuration(ms)
                        }
                    },
                    onDone = { focusMgr.clearFocus() }
                )
            }

            // Quick presets
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("1m" to 60_000L, "5m" to 300_000L, "10m" to 600_000L, "15m" to 900_000L, "30m" to 1_800_000L).forEach { (lbl, ms) ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(BrandBlue.copy(alpha = 0.12f))
                            .border(BorderStroke(1.dp, BrandBlue.copy(alpha = 0.3f)), RoundedCornerShape(12.dp))
                            .clickable {
                                inputHours = "%02d".format(ms / 3_600_000L)
                                inputMinutes = "%02d".format((ms / 60_000L) % 60)
                                inputSeconds = "00"
                                onSetDuration(ms)
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(lbl, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BrandBlue)
                    }
                }
            }
        } else {
            // Running or Paused / Finished
            Text(
                text = String.format("%02d:%02d:%02d", remH, remM, remS),
                fontSize = 38.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                color = (if (timer.isFinished) DeleteRed else c.textPrimary).copy(alpha = displayAlpha)
            )
            if (timer.isFinished) {
                Text(
                    stringResource(R.string.times_up),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = DeleteRed.copy(alpha = displayAlpha)
                )
            }
        }

        // Progress line
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = if (timer.isFinished) DeleteRed else BrandBlue,
            trackColor = c.surfaceVariant,
        )

        // Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onReset,
                modifier = Modifier.weight(1f).height(44.dp),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, c.outlineColor),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = c.textSecondary)
            ) {
                Text(stringResource(R.string.reset), fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }

            Button(
                onClick = {
                    if (timer.isFinished) onClear()
                    else if (timer.isRunning) onPause()
                    else onStart()
                },
                modifier = Modifier.weight(1.5f).height(44.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (timer.isFinished) DeleteRed else if (timer.isRunning) WarningAmber else BrandBlue,
                    contentColor = if (timer.isFinished) Color.White else Color(0xFF003166)
                )
            ) {
                Icon(
                    imageVector = if (timer.isFinished) Icons.Default.Close else if (timer.isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (timer.isFinished) stringResource(R.string.clear) else if (timer.isRunning) stringResource(R.string.pause) else stringResource(R.string.start),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp
                )
            }
        }
    }
}

@Composable
private fun TimerInputField(
    value: String, label: String, tag: String,
    onValueChange: (String) -> Unit, onDone: (() -> Unit)? = null
) {
    val c = LocalAppColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        OutlinedTextField(
            value = value, onValueChange = onValueChange,
            textStyle = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center, color = c.textPrimary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number,
                imeAction = if (onDone != null) ImeAction.Done else ImeAction.Next),
            keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
            modifier = Modifier.width(62.dp).testTag(tag),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = BrandBlue, unfocusedBorderColor = c.outlineColor,
                focusedContainerColor = c.surfaceVariant, unfocusedContainerColor = c.surfaceVariant,
                cursorColor = BrandBlue, focusedTextColor = c.textPrimary, unfocusedTextColor = c.textPrimary
            ),
            singleLine = true, shape = RoundedCornerShape(10.dp)
        )
        Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.textSecondary)
    }
}

// ════════════════════════════════════════════════════════
//  STOPWATCH SCREEN (Unlimited Stopwatches, Service Synced)
// ════════════════════════════════════════════════════════
@Composable
fun StopwatchScreen(
    bottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
    onOpenSettings: () -> Unit = {},
    onScrollingChange: (Boolean) -> Unit = {}
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val stopwatches by com.example.service.TimerStopwatchState.stopwatches.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        if (stopwatches.isEmpty()) {
            com.example.service.TimerStopwatchState.addStopwatch()
        }
    }

    val anyRunning = stopwatches.any { it.isRunning }
    LaunchedEffect(anyRunning) {
        if (anyRunning) {
            com.example.service.TimerStopwatchService.start(context)
        }
    }

    val swScrollState = rememberScrollState()
    LaunchedEffect(swScrollState.isScrollInProgress) { onScrollingChange(swScrollState.isScrollInProgress) }
    ScrollableFadeBox(
        canScrollForward = swScrollState.canScrollForward,
        fadeColor = c.appBackground,
        fadeHeight = 96.dp,
        modifier = Modifier.fillMaxSize()
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(swScrollState)
            .padding(bottom = bottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.stopwatches_header, stopwatches.size),
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = c.textSecondary,
                letterSpacing = 1.2.sp
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = { com.example.service.TimerStopwatchState.addStopwatch() },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color(0xFF003166)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.add_stopwatch), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = stringResource(R.string.nav_settings),
                        tint = c.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        stopwatches.forEach { sw ->
            MultiStopwatchCard(
                stopwatch = sw,
                canRemove = stopwatches.size > 1,
                onStart = {
                    com.example.service.TimerStopwatchState.startStopwatch(sw.id)
                    com.example.service.TimerStopwatchService.start(context)
                },
                onPause = {
                    com.example.service.TimerStopwatchState.pauseStopwatch(sw.id)
                    com.example.service.TimerStopwatchService.syncOrStop(context)
                },
                onReset = {
                    com.example.service.TimerStopwatchState.resetStopwatch(sw.id)
                    com.example.service.TimerStopwatchService.syncOrStop(context)
                },
                onLap = {
                    com.example.service.TimerStopwatchState.lapStopwatch(sw.id)
                },
                onRemove = {
                    com.example.service.TimerStopwatchState.removeStopwatch(sw.id)
                    com.example.service.TimerStopwatchService.syncOrStop(context)
                },
                onRename = { newName ->
                    com.example.service.TimerStopwatchState.updateStopwatchLabel(sw.id, newName)
                }
            )
        }
    }
    } // end ScrollableFadeBox
}

@Composable
private fun MultiStopwatchCard(
    stopwatch: com.example.service.StopwatchInstance,
    canRemove: Boolean,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onLap: () -> Unit,
    onRemove: () -> Unit,
    onRename: (String) -> Unit
) {
    val c = LocalAppColors.current
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInput by remember(stopwatch.id, stopwatch.label) { mutableStateOf(stopwatch.label) }

    fun playClickBeep() {
        try {
            val toneG = android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 60)
            toneG.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 80)
        } catch (_: Exception) {}
    }

    fun formatElapsed(ms: Long): String {
        val h  = ms / 3_600_000L
        val m  = (ms / 60_000L) % 60
        val s  = (ms / 1_000L) % 60
        val cs = (ms % 1_000L) / 10
        return if (h > 0) String.format("%02d:%02d:%02d.%02d", h, m, s, cs)
        else String.format("%02d:%02d.%02d", m, s, cs)
    }

    val lapMs = stopwatch.elapsedMs - stopwatch.lastLapMs

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = c.surfaceColor,
        border = BorderStroke(1.dp, if (stopwatch.isRunning) CyclicAccent.copy(alpha = 0.55f) else c.outlineColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            renameInput = stopwatch.label
                            showRenameDialog = true
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = stopwatch.label,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = c.textPrimary
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Default.Edit, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(14.dp))
                }
                if (canRemove) {
                    IconButton(onClick = onRemove, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.delete), tint = c.textSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Main display
            Box(
                modifier = Modifier.size(172.dp)
                    .background(BrandBlue.copy(alpha = 0.07f), CircleShape)
                    .border(BorderStroke(2.dp, if (stopwatch.isRunning) CyclicAccent.copy(alpha = 0.45f) else BrandBlue.copy(alpha = 0.18f)), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = formatElapsed(stopwatch.elapsedMs),
                        fontSize = if (stopwatch.elapsedMs >= 3_600_000L) 26.sp else 32.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        color = if (stopwatch.isRunning) CyclicAccent else c.textPrimary
                    )
                    if (stopwatch.laps.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${stringResource(R.string.lap_prefix, stopwatch.laps.size + 1)} ${formatElapsed(lapMs)}",
                            fontSize = 11.sp, color = c.textSecondary, fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Controls
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        playClickBeep()
                        if (stopwatch.isRunning) onLap() else onReset()
                    },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, c.outlineColor),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = c.textSecondary)
                ) {
                    Icon(
                        imageVector = if (stopwatch.isRunning) Icons.Default.Flag else Icons.Default.Refresh,
                        contentDescription = null, modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (stopwatch.isRunning) stringResource(R.string.lap) else stringResource(R.string.reset), fontWeight = FontWeight.ExtraBold)
                }

                Button(
                    onClick = {
                        playClickBeep()
                        if (stopwatch.isRunning) onPause() else onStart()
                    },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (stopwatch.isRunning) DeleteRed else CyclicAccent,
                        contentColor = if (stopwatch.isRunning) Color.White else Color(0xFF003166)
                    )
                ) {
                    Icon(
                        imageVector = if (stopwatch.isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (stopwatch.isRunning) stringResource(R.string.stop) else stringResource(R.string.start), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                }
            }

            // Lap list
            if (stopwatch.laps.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = c.outlineColor)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.table_lap), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = c.textSecondary, letterSpacing = 0.8.sp)
                    Text(stringResource(R.string.table_lap_time), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = c.textSecondary, letterSpacing = 0.8.sp)
                    Text(stringResource(R.string.table_overall), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = c.textSecondary, letterSpacing = 0.8.sp)
                }
                Spacer(Modifier.height(4.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    val overallMs = stopwatch.laps.runningFold(0L) { acc, v -> acc + v }.drop(1)
                    val fastestLap = stopwatch.laps.minOrNull() ?: 0L
                    val slowestLap = stopwatch.laps.maxOrNull() ?: 0L
                    stopwatch.laps.indices.toList().reversed().forEach { i ->
                        val curLapTime = stopwatch.laps[i]
                        val overall = overallMs[i]
                        val isF = stopwatch.laps.size > 1 && curLapTime == fastestLap
                        val isS = stopwatch.laps.size > 1 && curLapTime == slowestLap
                        val accent = when { isF -> CyclicAccent; isS -> DeleteRed; else -> c.textSecondary }
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                .background(accent.copy(alpha = 0.07f))
                                .border(BorderStroke(1.dp, accent.copy(alpha = 0.2f)), RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${i + 1}", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = accent, modifier = Modifier.width(32.dp))
                            Text(formatElapsed(curLapTime), fontSize = 13.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = c.textPrimary)
                            Text(formatElapsed(overall), fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = c.textSecondary)
                        }
                    }
                }
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = c.surfaceColor,
            title = { Text(stringResource(R.string.rename_stopwatch_title), color = c.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = { onRename(renameInput); showRenameDialog = false }) {
                    Text(stringResource(R.string.save), color = BrandBlue, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text(stringResource(R.string.cancel), color = c.textSecondary)
                }
            }
        )
    }
}

@Composable
fun AboutPageView(
    bottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
    onScrollingChange: (Boolean) -> Unit = {}
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val installedVersion = remember(context) { ReleaseNotes.getInstalledVersion(context) }

    val aboutScrollState = rememberScrollState()
    LaunchedEffect(aboutScrollState.isScrollInProgress) { onScrollingChange(aboutScrollState.isScrollInProgress) }
    ScrollableFadeBox(
        canScrollForward = aboutScrollState.canScrollForward,
        fadeColor = c.appBackground,
        fadeHeight = 96.dp,
        modifier = Modifier.fillMaxSize()
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(aboutScrollState)
            .padding(bottom = bottomPadding + 36.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(stringResource(R.string.about_release_notes_header), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = c.textSecondary, letterSpacing = 1.2.sp)

        // Hero Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(c.surfaceColor)
                .border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(16.dp))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(BrandBlue.copy(alpha = 0.18f))
                    .border(BorderStroke(1.dp, BrandBlue), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Notifications, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text("Cyclic Alarms", fontWeight = FontWeight.Black, fontSize = 20.sp, color = c.textPrimary)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Beema's FINCON", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = BrandBlue)
                Spacer(Modifier.width(8.dp))
                Text("Version ${installedVersion.versionName} (${installedVersion.versionCode})", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = SuccessGreen,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(SuccessGreen.copy(alpha = 0.15f)).padding(horizontal = 8.dp, vertical = 2.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.hero_tagline), fontSize = 12.sp, color = c.textSecondary, textAlign = TextAlign.Center)
        }

        // ── SUPPORT & COMMUNITY CARD ──
        var showBugReportDialog by remember { mutableStateOf(false) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(c.surfaceColor)
                .border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(14.dp))
                .padding(16.dp)
        ) {
            Text(stringResource(R.string.support_community_header), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = c.textSecondary, letterSpacing = 1.sp)
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(BrandBlue.copy(alpha = 0.12f))
                    .border(BorderStroke(1.dp, BrandBlue.copy(alpha = 0.3f)), RoundedCornerShape(12.dp))
                    .clickable { showBugReportDialog = true }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(modifier = Modifier.size(40.dp).background(BrandBlue.copy(alpha = 0.2f), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Build, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Report a Bug / Feedback", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = c.textPrimary)
                        Text("Submit directly on GitHub", fontSize = 11.sp, color = BrandBlue, fontWeight = FontWeight.Medium)
                    }
                }
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(BrandPurple.copy(alpha = 0.12f))
                    .border(BorderStroke(1.dp, BrandPurple.copy(alpha = 0.3f)), RoundedCornerShape(12.dp))
                    .clickable {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/pramodbeema/cyclic-alarms"))
                        context.startActivity(intent)
                    }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(modifier = Modifier.size(40.dp).background(BrandPurple.copy(alpha = 0.2f), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = BrandPurple, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Star on GitHub", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = c.textPrimary)
                        Text("Enjoying Cyclic Alarms? Give us a star!", fontSize = 11.sp, color = BrandPurple, fontWeight = FontWeight.Medium)
                    }
                }
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = BrandPurple, modifier = Modifier.size(18.dp))
            }
        }

        if (showBugReportDialog) {
            ReportBugFeedbackDialog(onDismiss = { showBugReportDialog = false })
        }

        // ── EXPANDABLE RELEASE NOTES ──
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(c.surfaceColor)
                .border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Star, contentDescription = null, tint = BrandPurple, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.release_history_title), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = c.textPrimary)
            }
            Text(stringResource(R.string.release_history_subtitle), fontSize = 12.sp, color = c.textSecondary)
            Spacer(Modifier.height(4.dp))

            // Dynamic Release Notes (latest expanded by default)
            ReleaseNotes.all.forEachIndexed { index, entry ->
                val isCurrent = entry.versionName == installedVersion.versionName || (index == 0 && ReleaseNotes.all.none { it.versionName == installedVersion.versionName })
                ExpandableReleaseNoteCard(
                    version = if (isCurrent) "${entry.title} (Current Release)" else entry.title,
                    badgeText = if (isCurrent) stringResource(R.string.badge_latest) else entry.badge,
                    isInitiallyExpanded = isCurrent,
                    items = entry.items
                )
            }

            // v1.8.4 — Collapsed
            ExpandableReleaseNoteCard(
                version = stringResource(R.string.rel_v1_8_4_title),
                badgeText = "v1.8.4",
                isInitiallyExpanded = false,
                items = listOf(
                    "🧩" to stringResource(R.string.rel_v1_8_4_item1),
                    "🎛️" to stringResource(R.string.rel_v1_8_4_item2),
                    "✏️" to stringResource(R.string.rel_v1_8_4_item3),
                    "🔕" to stringResource(R.string.rel_v1_8_4_item4)
                )
            )

            // v1.8.3 — Collapsed
            ExpandableReleaseNoteCard(
                version = stringResource(R.string.rel_v1_8_3_title),
                badgeText = "v1.8.3",
                isInitiallyExpanded = false,
                items = listOf(
                    "⏰" to stringResource(R.string.rel_v1_8_3_item1),
                    "📐" to stringResource(R.string.rel_v1_8_3_item2),
                    "📑" to stringResource(R.string.rel_v1_8_3_item3),
                    "🎨" to stringResource(R.string.rel_v1_8_3_item4)
                )
            )

            // v1.8.2 — Collapsed
            ExpandableReleaseNoteCard(
                version = stringResource(R.string.rel_v1_8_2_title),
                badgeText = "v1.8.2",
                isInitiallyExpanded = false,
                items = listOf(
                    "🤖" to stringResource(R.string.rel_v1_8_2_item1),
                    "⚡" to stringResource(R.string.rel_v1_8_2_item2)
                )
            )

            // v1.8.1 — Collapsed
            ExpandableReleaseNoteCard(
                version = stringResource(R.string.rel_v1_8_1_title),
                badgeText = "v1.8.1",
                isInitiallyExpanded = false,
                items = listOf(
                    "✨" to stringResource(R.string.rel_v1_8_1_item1),
                    "⚡" to stringResource(R.string.rel_v1_8_1_item2)
                )
            )

            // v1.8 — Collapsed
            ExpandableReleaseNoteCard(
                version = stringResource(R.string.rel_v1_8_title),
                badgeText = "v1.8",
                isInitiallyExpanded = false,
                items = listOf(
                    "📑" to stringResource(R.string.rel_v1_8_item1),
                    "✨" to stringResource(R.string.rel_v1_8_item2)
                )
            )

            // v1.7.3 — Collapsed
            ExpandableReleaseNoteCard(
                version = stringResource(R.string.rel_v1_7_3_title),
                badgeText = "v1.7.3",
                isInitiallyExpanded = false,
                items = listOf(
                    "⏰" to stringResource(R.string.rel_v1_7_3_item1),
                    "⏱️" to stringResource(R.string.rel_v1_7_3_item2)
                )
            )

            // v1.7.2 — Collapsed
            ExpandableReleaseNoteCard(
                version = stringResource(R.string.rel_v1_7_2_title),
                badgeText = "v1.7.2",
                isInitiallyExpanded = false,
                items = listOf(
                    "🔒" to stringResource(R.string.rel_v1_7_2_item1),
                    "🔕" to stringResource(R.string.rel_v1_7_2_item2)
                )
            )

            // v1.7.1 — Collapsed
            ExpandableReleaseNoteCard(
                version = stringResource(R.string.rel_v1_7_1_title),
                badgeText = "v1.7.1",
                isInitiallyExpanded = false,
                items = listOf(
                    "🕒" to stringResource(R.string.rel_v1_7_1_item1),
                    "🔄" to stringResource(R.string.rel_v1_7_1_item2)
                )
            )

            // v1.7 — Collapsed
            ExpandableReleaseNoteCard(
                version = stringResource(R.string.rel_v1_7_title),
                badgeText = "v1.7",
                isInitiallyExpanded = false,
                items = listOf(
                    "🔔" to stringResource(R.string.rel_v1_7_item1),
                    "⏰" to stringResource(R.string.rel_v1_7_item2)
                )
            )

            // v1.6.5 — Collapsed
            ExpandableReleaseNoteCard(
                version = stringResource(R.string.rel_v1_6_5_title),
                badgeText = "v1.6.5",
                isInitiallyExpanded = false,
                items = listOf(
                    "⏰" to stringResource(R.string.rel_v1_6_5_item1)
                )
            )

            // v1.6.4 — Collapsed
            ExpandableReleaseNoteCard(
                version = stringResource(R.string.rel_v1_6_4_title),
                badgeText = "v1.6.4",
                isInitiallyExpanded = false,
                items = listOf(
                    "🌐" to stringResource(R.string.rel_v1_6_4_item1),
                    "🚀" to stringResource(R.string.rel_v1_6_4_item2),
                    "🔢" to stringResource(R.string.rel_v1_6_4_item3)
                )
            )

            // v1.6.3 — Collapsed
            ExpandableReleaseNoteCard(
                version = stringResource(R.string.rel_v1_6_3_title),
                badgeText = "v1.6.3",
                isInitiallyExpanded = false,
                items = listOf(
                    "🌐" to stringResource(R.string.rel_v1_6_3_item1),
                    "🚀" to stringResource(R.string.rel_v1_6_3_item2),
                    "⚙️" to stringResource(R.string.rel_v1_6_3_item3)
                )
            )

            // v1.6.2 — Collapsed
            ExpandableReleaseNoteCard(
                version = stringResource(R.string.rel_v1_6_2_title),
                badgeText = "v1.6.2",
                isInitiallyExpanded = false,
                items = listOf(
                    "🛡" to stringResource(R.string.rel_v1_6_2_item1),
                    "⏱" to stringResource(R.string.rel_v1_6_2_item2),
                    "🔇" to stringResource(R.string.rel_v1_6_2_item3),
                    "🧭" to stringResource(R.string.rel_v1_6_2_item4),
                    "🔒" to stringResource(R.string.rel_v1_6_2_item5)
                )
            )

            // v1.6.1 — Collapsed
            ExpandableReleaseNoteCard(
                version = stringResource(R.string.rel_v1_6_1_title),
                badgeText = "v1.6.1",
                isInitiallyExpanded = false,
                items = listOf(
                    "📦" to stringResource(R.string.rel_v1_6_1_item1),
                    "🔑" to stringResource(R.string.rel_v1_6_1_item2)
                )
            )

            // v1.6 — Collapsed
            ExpandableReleaseNoteCard(
                version = stringResource(R.string.rel_v1_6_title),
                badgeText = "v1.6",
                isInitiallyExpanded = false,
                items = listOf(
                    "🔔" to stringResource(R.string.rel_v1_6_item1),
                    "🎨" to stringResource(R.string.rel_v1_6_item2),
                    "🌤" to stringResource(R.string.rel_v1_6_item3)
                )
            )

            // v1.5 — Collapsed
            ExpandableReleaseNoteCard(
                version = stringResource(R.string.rel_v1_5_title),
                badgeText = "v1.5",
                isInitiallyExpanded = false,
                items = listOf(
                    "🎵" to stringResource(R.string.rel_v1_5_item1),
                    "⏱" to stringResource(R.string.rel_v1_5_item2),
                    "🌑" to stringResource(R.string.rel_v1_5_item3),
                    "☀️" to stringResource(R.string.rel_v1_5_item4),
                    "🔄" to stringResource(R.string.rel_v1_5_item5),
                    "🔔" to stringResource(R.string.rel_v1_5_item6)
                )
            )

            // v1.4 — Collapsed
            ExpandableReleaseNoteCard(
                version = stringResource(R.string.rel_v1_4_title),
                badgeText = "v1.4",
                isInitiallyExpanded = false,
                items = listOf(
                    "📦" to stringResource(R.string.rel_v1_4_item1),
                    "🎯" to stringResource(R.string.rel_v1_4_item2)
                )
            )

            // v1.3 — Collapsed
            ExpandableReleaseNoteCard(
                version = stringResource(R.string.rel_v1_3_title),
                badgeText = "v1.3",
                isInitiallyExpanded = false,
                items = listOf(
                    "⏱" to stringResource(R.string.rel_v1_3_item1),
                    "⏱" to stringResource(R.string.rel_v1_3_item2),
                    "🔒" to stringResource(R.string.rel_v1_3_item3),
                    "📱" to stringResource(R.string.rel_v1_3_item4),
                    "🌀" to stringResource(R.string.rel_v1_3_item5),
                    "🖼" to stringResource(R.string.rel_v1_3_item6)
                )
            )

            // v1.2 — Collapsed
            ExpandableReleaseNoteCard(
                version = stringResource(R.string.rel_v1_2_title),
                badgeText = "v1.2",
                isInitiallyExpanded = false,
                items = listOf(
                    "🌀" to stringResource(R.string.rel_v1_2_item1),
                    "⏱" to stringResource(R.string.rel_v1_2_item2),
                    "🔒" to stringResource(R.string.rel_v1_2_item3),
                    "📱" to stringResource(R.string.rel_v1_2_item4),
                    "🕒" to stringResource(R.string.rel_v1_2_item5),
                    "📅" to stringResource(R.string.rel_v1_2_item6),
                    "🎨" to stringResource(R.string.rel_v1_2_item7),
                    "🔑" to stringResource(R.string.rel_v1_2_item8),
                    "✉️" to stringResource(R.string.rel_v1_2_item9)
                )
            )

            // v1.1 — Collapsed by default
            ExpandableReleaseNoteCard(
                version = stringResource(R.string.rel_v1_1_title),
                badgeText = "v1.1",
                isInitiallyExpanded = false,
                items = listOf(
                    "🌙" to stringResource(R.string.rel_v1_1_item1),
                    "🕐" to stringResource(R.string.rel_v1_1_item2),
                    "👁"  to stringResource(R.string.rel_v1_1_item3),
                    "🔔" to stringResource(R.string.rel_v1_1_item4),
                    "🔊" to stringResource(R.string.rel_v1_1_item5),
                    "🏷"  to stringResource(R.string.rel_v1_1_item6)
                )
            )

            // v1.0 — Collapsed by default
            ExpandableReleaseNoteCard(
                version = stringResource(R.string.rel_v1_0_title),
                badgeText = "v1.0",
                isInitiallyExpanded = false,
                items = listOf(
                    "⏰" to stringResource(R.string.rel_v1_0_item1),
                    "📅" to stringResource(R.string.rel_v1_0_item2),
                    "🎵" to stringResource(R.string.rel_v1_0_item3),
                    "😴" to stringResource(R.string.rel_v1_0_item4),
                    "📋" to stringResource(R.string.rel_v1_0_item5)
                )
            )
        }

        // Creator Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(c.surfaceColor)
                .border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(stringResource(R.string.creator_ack_header), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = c.textSecondary, letterSpacing = 1.sp)
            Text(stringResource(R.string.creator_ack_body1), fontSize = 12.sp, color = c.textSecondary, lineHeight = 18.sp)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.creator_ack_body2), fontSize = 11.sp, color = BrandBlue, fontWeight = FontWeight.Bold)
        }
    }
    } // end ScrollableFadeBox
}

@Composable
private fun ExpandableReleaseNoteCard(
    version: String,
    badgeText: String,
    isInitiallyExpanded: Boolean,
    items: List<Pair<String, String>>
) {
    val c = LocalAppColors.current
    var expanded by remember { mutableStateOf(isInitiallyExpanded) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.surfaceVariant)
            .border(BorderStroke(1.dp, if (isInitiallyExpanded) BrandBlue.copy(alpha = 0.4f) else c.outlineColor), RoundedCornerShape(12.dp))
            .clickable { expanded = !expanded }
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(version, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = c.textPrimary)
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isInitiallyExpanded) BrandBlue.copy(alpha = 0.18f) else c.outlineColor.copy(alpha = 0.3f))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(badgeText, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (isInitiallyExpanded) BrandBlue else c.textSecondary)
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = c.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HorizontalDivider(color = c.outlineColor)
                Spacer(Modifier.height(2.dp))
                items.forEach { (emoji, desc) ->
                    Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
                        Text(emoji, fontSize = 13.sp, modifier = Modifier.width(24.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(desc, fontSize = 12.sp, color = c.textSecondary, fontWeight = FontWeight.Medium, lineHeight = 18.sp)
                    }
                }
            }
        }
    }
}

// ════════════════════════════════════════════════════════
//  RINGING SCREEN
// ════════════════════════════════════════════════════════
@Composable
fun RingingScreen(
    activeSessions: List<com.example.service.RingingState.ActiveAlarm>,
    timeFormat: String = "12H"
) {
    val context = LocalContext.current
    var selectedSessionId by remember { mutableStateOf(activeSessions.firstOrNull()?.sessionId ?: "") }
    val activeAlarm = activeSessions.firstOrNull { it.sessionId == selectedSessionId }
        ?: activeSessions.first()

    LaunchedEffect(activeSessions.map { it.sessionId }) {
        if (activeSessions.none { it.sessionId == selectedSessionId }) {
            selectedSessionId = activeSessions.firstOrNull()?.sessionId ?: ""
        }
    }

    var ticks by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(800); ticks++ } }

    var currentTimeMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            currentTimeMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    var userOpenedChallenge by remember(activeAlarm.sessionId) { mutableStateOf(false) }
    val showChallenge = activeAlarm.wakeUpAssuranceEnabled &&
        (activeAlarm.isChallengeRequired || activeAlarm.isChallengeActive || userOpenedChallenge)

    val is24H = timeFormat == "24H"
    val currentTimeStr = remember(currentTimeMillis, is24H) {
        val pattern = if (is24H) "HH:mm" else "hh:mm a"
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date(currentTimeMillis))
    }
    val currentDateStr = remember(currentTimeMillis) {
        SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(currentTimeMillis))
    }
    val originalTimeStr = remember(activeAlarm.hour, activeAlarm.minute, is24H) {
        if (is24H) {
            String.format("%02d:%02d", activeAlarm.hour, activeAlarm.minute)
        } else {
            val dh = if (activeAlarm.hour == 0) 12 else if (activeAlarm.hour > 12) activeAlarm.hour - 12 else activeAlarm.hour
            String.format("%02d:%02d %s", dh, activeAlarm.minute, if (activeAlarm.hour >= 12) "PM" else "AM")
        }
    }
    val snoozedAtStr = remember(activeAlarm.snoozedAt, is24H) {
        if (activeAlarm.snoozedAt > 0) {
            val pattern = if (is24H) "HH:mm" else "hh:mm a"
            SimpleDateFormat(pattern, Locale.getDefault()).format(Date(activeAlarm.snoozedAt))
        } else ""
    }

    val accentColor = when {
        showChallenge -> BrandGreen
        activeAlarm.isSnoozed -> BrandPurple
        else -> BrandBlue
    }

    val pulse by animateFloatAsState(
        targetValue = if (ticks % 2 == 0) 1.1f else 0.92f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "pulse"
    )

    // Keep user on challenge screen when Wake-Up Assurance requires it
    BackHandler(enabled = activeAlarm.wakeUpAssuranceEnabled) {
        // Intentionally block accidental back-dismiss while Wake-Up Assurance alarm is active
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(AppBackground, Color(0xFF0D1B3E), Color(0xFF160D2E))))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxHeight().padding(vertical = 28.dp)
        ) {
            // Concurrent overlapping alarms switcher
            if (activeSessions.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    activeSessions.forEachIndexed { idx, s ->
                        val sel = s.sessionId == activeAlarm.sessionId
                        val chipLabel = s.label.ifEmpty { "Alarm ${idx + 1}" }
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (sel) accentColor else Color.White.copy(alpha = 0.12f),
                            modifier = Modifier.clickable { selectedSessionId = s.sessionId }
                        ) {
                            Text(
                                text = "${idx + 1}/${activeSessions.size} $chipLabel",
                                color = if (sel) Color(0xFF002030) else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            if (showChallenge) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        currentTimeStr,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Black,
                        color = TextPrimary,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        activeAlarm.label.ifEmpty { stringResource(R.string.ringing_default_label) },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }

                WakeUpChallengeContent(
                    session = activeAlarm,
                    onCompleted = {
                        com.example.service.AlarmService.completeChallenge(context, activeAlarm)
                    },
                    onCancelToRinging = if (activeAlarm.canSnooze) {
                        { userOpenedChallenge = false }
                    } else null
                )

                Spacer(Modifier.height(4.dp))
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (activeAlarm.isSnoozed) {
                            stringResource(R.string.snoozed_alarm_ringing_title)
                        } else {
                            stringResource(R.string.alarm_ringing_title)
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor,
                        letterSpacing = 2.sp
                    )
                    if (activeAlarm.wakeUpAssuranceEnabled) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = (if (activeAlarm.canSnooze) BrandGreen else BrandOrange).copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, (if (activeAlarm.canSnooze) BrandGreen else BrandOrange).copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = if (activeAlarm.canSnooze) {
                                    "🛡 ${stringResource(R.string.wakeup_snoozes_left_badge, activeAlarm.snoozesRemaining)}"
                                } else {
                                    "🛡 ${stringResource(R.string.wakeup_challenge_required_badge)}"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (activeAlarm.canSnooze) BrandGreen else BrandOrange,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    Box(
                        modifier = Modifier
                            .size(140.dp)
                            .graphicsLayer(scaleX = pulse, scaleY = pulse)
                            .background(accentColor.copy(alpha = 0.15f), CircleShape)
                            .border(BorderStroke(2.dp, accentColor.copy(alpha = 0.35f)), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (activeAlarm.isSnoozed) Icons.Default.Refresh else Icons.Default.Notifications,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(70.dp)
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(R.string.current_time_label).uppercase(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor,
                        letterSpacing = 1.5.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        currentTimeStr,
                        fontSize = 54.sp,
                        fontWeight = FontWeight.Black,
                        color = TextPrimary,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        currentDateStr,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        activeAlarm.label.ifEmpty { stringResource(R.string.ringing_default_label) },
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(10.dp))

                    if (activeAlarm.isSnoozed && snoozedAtStr.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = BrandPurple.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, BrandPurple.copy(alpha = 0.45f)),
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = BrandPurple,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = stringResource(R.string.ringing_snoozed_info, snoozedAtStr),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = if (activeAlarm.snoozedDurationMinutes > 0) {
                                            stringResource(R.string.ringing_snoozed_subinfo, activeAlarm.snoozedDurationMinutes, originalTimeStr)
                                        } else {
                                            stringResource(R.string.ringing_original_time, originalTimeStr)
                                        },
                                        fontSize = 11.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            stringResource(R.string.ringing_original_time, originalTimeStr),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextSecondary
                        )
                    }
                }

                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    var selectedSnoozeMins by remember(activeAlarm.sessionId, activeAlarm.snoozeMinutes) {
                        mutableIntStateOf(activeAlarm.snoozeMinutes.coerceIn(1, 180))
                    }

                    // Stepper Row only when Wake-Up Assurance is disabled (assurance locks to configured interval)
                    if (!activeAlarm.wakeUpAssuranceEnabled) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                stringResource(R.string.ringing_snooze_duration),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextSecondary
                            )

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        if (selectedSnoozeMins > 1) {
                                            val step = if (selectedSnoozeMins <= 5) 1 else 5
                                            selectedSnoozeMins = (selectedSnoozeMins - step).coerceAtLeast(1)
                                        }
                                    },
                                    modifier = Modifier
                                        .size(38.dp)
                                        .background(accentColor.copy(alpha = 0.2f), CircleShape)
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = "Decrease Snooze", tint = accentColor, modifier = Modifier.size(20.dp))
                                }

                                Spacer(Modifier.width(12.dp))

                                Text(
                                    "${selectedSnoozeMins}m",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                    color = TextPrimary,
                                    fontFamily = FontFamily.Monospace
                                )

                                Spacer(Modifier.width(12.dp))

                                IconButton(
                                    onClick = {
                                        val step = if (selectedSnoozeMins < 5) 1 else 5
                                        selectedSnoozeMins = (selectedSnoozeMins + step).coerceAtMost(180)
                                    },
                                    modifier = Modifier
                                        .size(38.dp)
                                        .background(accentColor.copy(alpha = 0.2f), CircleShape)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Increase Snooze", tint = accentColor, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }

                    if (activeAlarm.canSnooze) {
                        Button(
                            onClick = {
                                com.example.service.AlarmService.snoozeAlarm(
                                    context = context,
                                    alarmId = activeAlarm.alarmId,
                                    label = activeAlarm.label,
                                    hour = activeAlarm.hour,
                                    minute = activeAlarm.minute,
                                    sound = activeAlarm.soundPreset,
                                    vibrate = activeAlarm.vibrate,
                                    volume = activeAlarm.volume,
                                    snoozeMinutes = selectedSnoozeMins,
                                    customTrackUri = activeAlarm.customTrackUri,
                                    sessionId = activeAlarm.sessionId
                                )
                            },
                            modifier = Modifier.fillMaxWidth().height(60.dp).testTag("snooze_active_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color(0xFF003166)),
                            shape = RoundedCornerShape(30.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.ringing_btn_snooze) + " (${selectedSnoozeMins}m)", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }

                    if (activeAlarm.wakeUpAssuranceEnabled) {
                        Button(
                            onClick = { userOpenedChallenge = true },
                            modifier = Modifier.fillMaxWidth().height(60.dp).testTag("wakeup_challenge_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = BrandGreen, contentColor = Color(0xFF003314)),
                            shape = RoundedCornerShape(30.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.wakeup_challenge_now_btn), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                com.example.service.AlarmService.dismissAlarm(
                                    context = context,
                                    alarmId = activeAlarm.alarmId,
                                    label = activeAlarm.label,
                                    hour = activeAlarm.hour,
                                    minute = activeAlarm.minute,
                                    sessionId = activeAlarm.sessionId
                                )
                            },
                            modifier = Modifier.fillMaxWidth().height(60.dp).testTag("dismiss_active_button"),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                            border = BorderStroke(2.dp, OutlineColor),
                            shape = RoundedCornerShape(30.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.ringing_btn_dismiss), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReportBugFeedbackDialog(onDismiss: () -> Unit) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val installedVersion = remember(context) { ReleaseNotes.getInstalledVersion(context) }
    val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current

    val issueTypes = listOf("Bug Report", "Feature Request", "Feedback")
    var selectedType by remember { mutableStateOf(issueTypes[0]) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var attachments by remember { mutableStateOf<List<Uri>>(emptyList()) }

    val attachmentPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {}
            }
            attachments = (attachments + uris).distinct()
        }
    }

    fun resolveAttachmentName(uri: Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                } ?: uri.lastPathSegment ?: "Attachment"
        } catch (_: Exception) {
            uri.lastPathSegment ?: "Attachment"
        }
    }

    fun isVideoUri(uri: Uri): Boolean {
        val mime = try { context.contentResolver.getType(uri) } catch (_: Exception) { null }
        return mime?.startsWith("video/") == true
    }

    val appVersion = remember {
        try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val vName = pInfo.versionName ?: "unknown"
            val vCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                pInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode.toLong()
            }
            "v$vName ($vCode)"
        } catch (_: Exception) {
            "unknown"
        }
    }
    val deviceInfoBlock = remember(appVersion) {
        """
        |---
        |**Device & App Info (Mandatory)**
        |- App Version: $appVersion
        |- Android OS: ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT})
        |- Device Model: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}
        """.trimMargin()
    }

    val formattedTitle = if (title.isBlank()) "[$selectedType] " else "[$selectedType] ${title.trim()}"
    val formattedBody = buildString {
        appendLine("**Type:** $selectedType")
        appendLine()
        appendLine("**Description:**")
        appendLine(description.trim().ifBlank { "(No description provided)" })
        if (attachments.isNotEmpty()) {
            appendLine()
            appendLine("**Attachments (${attachments.size}):**")
            attachments.forEach { uri ->
                appendLine("- ${resolveAttachmentName(uri)}")
            }
        }
        appendLine()
        append(deviceInfoBlock)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceColor,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                "Report a Bug / Feedback",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp,
                color = c.textPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Issue Type", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.textSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    issueTypes.forEach { type ->
                        val isSelected = selectedType == type
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) BrandBlue.copy(alpha = 0.2f) else c.surfaceVariant)
                                .border(
                                    BorderStroke(1.dp, if (isSelected) BrandBlue else c.outlineColor),
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { selectedType = type }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                type,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) BrandBlue else c.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title", fontSize = 12.sp) },
                    placeholder = { Text("Short summary of the issue", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description", fontSize = 12.sp) },
                    placeholder = { Text("What happened? Steps to reproduce...", fontSize = 12.sp) },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                // Attachments (Images & Videos)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surfaceVariant)
                        .border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Attachments (${attachments.size})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.textPrimary
                        )
                        TextButton(
                            onClick = { attachmentPicker.launch(arrayOf("image/*", "video/*")) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Attach Image / Video", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BrandBlue)
                        }
                    }
                    if (attachments.isEmpty()) {
                        Text(
                            "Optional: attach screenshots or screen recordings.",
                            fontSize = 10.sp,
                            color = c.textSecondary
                        )
                    } else {
                        attachments.forEach { uri ->
                            val isVid = isVideoUri(uri)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.surfaceColor)
                                    .border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (isVid) Icons.Default.Videocam else Icons.Default.Image,
                                    contentDescription = null,
                                    tint = BrandBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    resolveAttachmentName(uri),
                                    fontSize = 11.sp,
                                    color = c.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { attachments = attachments - uri },
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Remove attachment", tint = DeleteRed, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surfaceVariant)
                        .border(BorderStroke(1.dp, c.outlineColor), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        "Diagnostic Info (Auto-attached)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary
                    )
                    Text(
                        "App: $appVersion • Android ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT})\nDevice: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}",
                        fontSize = 10.sp,
                        color = c.textSecondary,
                        lineHeight = 14.sp
                    )
                }

                Text(
                    "Tip: Use 'Share' to send your report along with attached images/videos via email or another app. GitHub web issues require attaching files manually on the GitHub page.",
                    fontSize = 11.sp,
                    color = c.textSecondary,
                    lineHeight = 15.sp
                )
            }
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (attachments.isNotEmpty()) {
                    Button(
                        onClick = {
                            try {
                                val shareIntent = if (attachments.size == 1) {
                                    Intent(Intent.ACTION_SEND).apply {
                                        type = context.contentResolver.getType(attachments.first()) ?: "*/*"
                                        putExtra(Intent.EXTRA_SUBJECT, formattedTitle)
                                        putExtra(Intent.EXTRA_TEXT, formattedBody)
                                        putExtra(Intent.EXTRA_STREAM, attachments.first())
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                } else {
                                    Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                        type = "*/*"
                                        putExtra(Intent.EXTRA_SUBJECT, formattedTitle)
                                        putExtra(Intent.EXTRA_TEXT, formattedBody)
                                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(attachments))
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                }
                                val clipData = android.content.ClipData.newUri(context.contentResolver, "attachment", attachments.first())
                                attachments.drop(1).forEach { clipData.addItem(android.content.ClipData.Item(it)) }
                                shareIntent.clipData = clipData
                                context.startActivity(Intent.createChooser(shareIntent, "Share Report & Attachments"))
                            } catch (e: Exception) {
                                android.widget.Toast.makeText(context, "Unable to share attachments", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = Color.White)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share with Attachments (${attachments.size})", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val fullCopy = "$formattedTitle\n\n$formattedBody"
                            clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(fullCopy))
                            android.widget.Toast.makeText(context, "Report copied to clipboard", android.widget.Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, c.outlineColor)
                    ) {
                        Text("Copy Report", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                    }
                    Button(
                        onClick = {
                            if (attachments.isNotEmpty()) {
                                val fullCopy = "$formattedTitle\n\n$formattedBody"
                                clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(fullCopy))
                            }
                            val url = "https://github.com/pramodbeema/cyclic-alarms/issues/new" +
                                "?title=${Uri.encode(formattedTitle)}" +
                                "&body=${Uri.encode(formattedBody)}"
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            context.startActivity(intent)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color(0xFF003166))
                    ) {
                        Text("Open GitHub", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = c.textSecondary, fontSize = 12.sp)
            }
        }
    )
}


