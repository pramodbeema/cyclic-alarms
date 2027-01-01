package com.example.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.WorldClockCatalog
import com.example.data.WorldClockZone
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandCyan
import com.example.ui.theme.CyclicAccent
import com.example.ui.theme.DeleteRed
import com.example.ui.theme.LocalAppColors
import kotlinx.coroutines.delay

@Composable
fun WorldClockScreen(
    homeZone: WorldClockZone,
    hasCustomHomeZone: Boolean,
    selectedZones: List<WorldClockZone>,
    timeFormat: String,
    bottomPadding: Dp = 0.dp,
    onSetHomeZone: (WorldClockZone) -> Unit,
    onResetHomeZone: () -> Unit,
    onAddSelectedZone: (WorldClockZone) -> Unit,
    onRemoveSelectedZone: (String) -> Unit,
    onPromoteSelectedZone: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onScrollingChange: (Boolean) -> Unit = {}
) {
    var showSliderPage by remember { mutableStateOf(false) }

    BackHandler(enabled = showSliderPage) {
        showSliderPage = false
    }

    AnimatedContent(
        targetState = showSliderPage,
        transitionSpec = {
            if (targetState) {
                (slideInHorizontally { it / 3 } + fadeIn()) togetherWith
                    (slideOutHorizontally { -it / 5 } + fadeOut())
            } else {
                (slideInHorizontally { -it / 5 } + fadeIn()) togetherWith
                    (slideOutHorizontally { it / 3 } + fadeOut())
            }
        },
        label = "world_clock_page_transition"
    ) { inSliderPage ->
        if (inSliderPage) {
            WorldClockSliderPage(
                homeZone = homeZone,
                selectedZones = selectedZones,
                timeFormat = timeFormat,
                bottomPadding = bottomPadding,
                onBack = { showSliderPage = false }
            )
        } else {
            WorldClockOverviewPage(
                homeZone = homeZone,
                hasCustomHomeZone = hasCustomHomeZone,
                selectedZones = selectedZones,
                timeFormat = timeFormat,
                bottomPadding = bottomPadding,
                onSetHomeZone = onSetHomeZone,
                onResetHomeZone = onResetHomeZone,
                onAddSelectedZone = onAddSelectedZone,
                onRemoveSelectedZone = onRemoveSelectedZone,
                onPromoteSelectedZone = onPromoteSelectedZone,
                onOpenSlider = { showSliderPage = true },
                onOpenSettings = onOpenSettings,
                onScrollingChange = onScrollingChange
            )
        }
    }
}

@Composable
private fun WorldClockOverviewPage(
    homeZone: WorldClockZone,
    hasCustomHomeZone: Boolean,
    selectedZones: List<WorldClockZone>,
    timeFormat: String,
    bottomPadding: Dp,
    onSetHomeZone: (WorldClockZone) -> Unit,
    onResetHomeZone: () -> Unit,
    onAddSelectedZone: (WorldClockZone) -> Unit,
    onRemoveSelectedZone: (String) -> Unit,
    onPromoteSelectedZone: (String) -> Unit,
    onOpenSlider: () -> Unit,
    onOpenSettings: () -> Unit,
    onScrollingChange: (Boolean) -> Unit
) {
    val c = LocalAppColors.current
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var showHomePicker by remember { mutableStateOf(false) }
    var showAddPicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            val waitMs = 1000L - (nowMs % 1000L)
            delay(waitMs.coerceIn(250L, 1000L))
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(listState.isScrollInProgress) {
        onScrollingChange(listState.isScrollInProgress)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header row matching Timer / Stopwatch tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.world_clock_header),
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
                    onClick = { showAddPicker = true },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandBlue,
                        contentColor = Color(0xFF003166)
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.world_clock_add), fontSize = 12.sp, fontWeight = FontWeight.Bold)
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

        Spacer(Modifier.height(8.dp))

        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = bottomPadding),
            modifier = Modifier.fillMaxSize()
        ) {
            // Home Country Hero Card
            item(key = "home_zone") {
                val homeTime = WorldClockCatalog.formatTime(homeZone.zoneId, timeFormat, includeSeconds = true, nowMs = nowMs)
                val homeDate = WorldClockCatalog.formatDate(homeZone.zoneId, nowMs = nowMs)
                val homeOffset = WorldClockCatalog.formatOffsetLabel(homeZone.zoneId, nowMs = nowMs)
                val homeHour = WorldClockCatalog.getHourOfDay(homeZone.zoneId, nowMs)
                val tod = timeOfDayInfo(homeHour, c.isDark)

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    if (c.isDark) {
                                        listOf(Color(0xFF152845), Color(0xFF0E1B31))
                                    } else {
                                        listOf(Color(0xFFE9F2FF), Color(0xFFF4F8FF))
                                    }
                                )
                            )
                            .padding(16.dp)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(BrandBlue.copy(alpha = 0.2f))
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.world_clock_home_badge),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (c.isDark) BrandCyan else BrandBlue,
                                            letterSpacing = 0.8.sp
                                        )
                                    }
                                    TimeOfDayPill(tod)
                                    Text(
                                        text = homeOffset,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = c.textSecondary
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (hasCustomHomeZone) {
                                        IconButton(
                                            onClick = onResetHomeZone,
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Refresh,
                                                contentDescription = stringResource(R.string.world_clock_reset_home),
                                                tint = c.textSecondary,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { showHomePicker = true },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Edit,
                                            contentDescription = stringResource(R.string.world_clock_change_home),
                                            tint = BrandBlue,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            Text(
                                text = homeZone.displayTitle,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = c.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = homeZone.subtitle,
                                fontSize = 12.sp,
                                color = c.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Text(
                                    text = homeTime,
                                    fontSize = if (timeFormat == "24H") 34.sp else 28.sp,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (c.isDark) BrandCyan else BrandBlue
                                )
                                Text(
                                    text = homeDate,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.textSecondary,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Dedicated Time Slider Page Launcher Card
            item(key = "open_slider_page") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.surfaceColor,
                    border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenSlider() }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(BrandBlue.copy(alpha = 0.25f), CyclicAccent.copy(alpha = 0.22f))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = if (c.isDark) BrandCyan else BrandBlue,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.world_clock_converter_title),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = c.textPrimary,
                                letterSpacing = 0.4.sp
                            )
                            Text(
                                text = if (selectedZones.isEmpty()) {
                                    "Slide -12h to +12h to preview date & time changes"
                                } else {
                                    "Compare Home + ${selectedZones.size} selected ${if (selectedZones.size == 1) "city" else "cities"} together"
                                },
                                fontSize = 11.sp,
                                color = c.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(BrandBlue.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = BrandBlue,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Section header for selected countries
            item(key = "selected_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.world_clock_selected_header, selectedZones.size),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = c.textSecondary,
                        letterSpacing = 1.sp
                    )
                    if (selectedZones.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.world_clock_widget_hint),
                            fontSize = 10.sp,
                            color = c.textDisabled
                        )
                    }
                }
            }

            if (selectedZones.isEmpty()) {
                item(key = "empty_selected") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = c.surfaceColor,
                        border = BorderStroke(1.dp, c.outlineColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAddPicker = true }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(BrandBlue.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Public,
                                    contentDescription = null,
                                    tint = BrandBlue,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.world_clock_empty_title),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = c.textPrimary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.world_clock_empty_desc),
                                fontSize = 12.sp,
                                color = c.textSecondary
                            )
                        }
                    }
                }
            } else {
                items(selectedZones, key = { it.zoneId }) { zone ->
                    val isPrimaryWidgetZone = selectedZones.firstOrNull()?.zoneId == zone.zoneId
                    val zTime = WorldClockCatalog.formatTime(zone.zoneId, timeFormat, includeSeconds = true, nowMs = nowMs)
                    val zDate = WorldClockCatalog.formatDate(zone.zoneId, nowMs = nowMs)
                    val zDiff = WorldClockCatalog.formatDiffFromHome(zone.zoneId, homeZone.zoneId, nowMs = nowMs)
                    val zRelDay = WorldClockCatalog.relativeDayLabel(zone.zoneId, homeZone.zoneId, nowMs = nowMs)
                    val zOffset = WorldClockCatalog.formatOffsetLabel(zone.zoneId, nowMs = nowMs)
                    val tod = timeOfDayInfo(WorldClockCatalog.getHourOfDay(zone.zoneId, nowMs), c.isDark)

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = c.surfaceColor,
                        border = BorderStroke(
                            1.dp,
                            if (isPrimaryWidgetZone) CyclicAccent.copy(alpha = 0.55f) else c.outlineColor
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = zone.displayTitle,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = c.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        TimeOfDayPill(tod)
                                        if (isPrimaryWidgetZone) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(CyclicAccent.copy(alpha = 0.18f))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.world_clock_widget_badge),
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = CyclicAccent
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "$zRelDay • $zDiff • $zOffset",
                                        fontSize = 11.sp,
                                        color = c.textSecondary,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (!isPrimaryWidgetZone) {
                                        IconButton(
                                            onClick = { onPromoteSelectedZone(zone.zoneId) },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.StarBorder,
                                                contentDescription = stringResource(R.string.world_clock_set_widget),
                                                tint = c.textSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else {
                                        Icon(
                                            Icons.Default.Star,
                                            contentDescription = stringResource(R.string.world_clock_widget_badge),
                                            tint = CyclicAccent,
                                            modifier = Modifier
                                                .padding(6.dp)
                                                .size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemoveSelectedZone(zone.zoneId) },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = stringResource(R.string.delete),
                                            tint = DeleteRed.copy(alpha = 0.85f),
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Text(
                                    text = zTime,
                                    fontSize = if (timeFormat == "24H") 26.sp else 22.sp,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = FontFamily.Monospace,
                                    color = c.textPrimary
                                )
                                Text(
                                    text = zDate,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = c.textSecondary,
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showHomePicker) {
        WorldZonePickerDialog(
            title = stringResource(R.string.world_clock_change_home),
            excludedZoneIds = emptySet(),
            timeFormat = timeFormat,
            onDismiss = { showHomePicker = false },
            onSelect = {
                onSetHomeZone(it)
                showHomePicker = false
            }
        )
    }

    if (showAddPicker) {
        val excluded = remember(selectedZones) { selectedZones.map { it.zoneId }.toSet() }
        WorldZonePickerDialog(
            title = stringResource(R.string.world_clock_add_title),
            excludedZoneIds = excluded,
            timeFormat = timeFormat,
            onDismiss = { showAddPicker = false },
            onSelect = {
                onAddSelectedZone(it)
                showAddPicker = false
            }
        )
    }
}

/**
 * Dedicated full-screen World Clock Time Slider page.
 * Keeps the slider and Home readout pinned at the top while displaying all selected
 * countries simultaneously below so users immediately see time, date, and day changes.
 */
@Composable
private fun WorldClockSliderPage(
    homeZone: WorldClockZone,
    selectedZones: List<WorldClockZone>,
    timeFormat: String,
    bottomPadding: Dp,
    onBack: () -> Unit
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var customBaseMs by remember { mutableStateOf<Long?>(null) }
    var offsetMinutes by remember { mutableIntStateOf(0) } // -720..+720 in 15m steps

    val hasCustomTime = customBaseMs != null
    val isPreviewMode = offsetMinutes != 0 || hasCustomTime
    val baseMs = customBaseMs ?: nowMs
    val displayMs = baseMs + offsetMinutes * 60_000L

    fun openDateTimePicker() {
        val tz = java.util.TimeZone.getTimeZone(homeZone.zoneId)
        val cal = java.util.Calendar.getInstance(tz).apply { timeInMillis = displayMs }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val timeCal = java.util.Calendar.getInstance(tz).apply { timeInMillis = displayMs }
                TimePickerDialog(
                    context,
                    { _, hourOfDay, minute ->
                        val picked = java.util.Calendar.getInstance(tz).apply {
                            set(java.util.Calendar.YEAR, year)
                            set(java.util.Calendar.MONTH, month)
                            set(java.util.Calendar.DAY_OF_MONTH, dayOfMonth)
                            set(java.util.Calendar.HOUR_OF_DAY, hourOfDay)
                            set(java.util.Calendar.MINUTE, minute)
                            set(java.util.Calendar.SECOND, 0)
                            set(java.util.Calendar.MILLISECOND, 0)
                        }
                        customBaseMs = picked.timeInMillis
                        offsetMinutes = 0
                    },
                    timeCal.get(java.util.Calendar.HOUR_OF_DAY),
                    timeCal.get(java.util.Calendar.MINUTE),
                    timeFormat == "24H"
                ).show()
            },
            cal.get(java.util.Calendar.YEAR),
            cal.get(java.util.Calendar.MONTH),
            cal.get(java.util.Calendar.DAY_OF_MONTH)
        ).show()
    }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(5000L)
        }
    }

    val accent = if (isPreviewMode) CyclicAccent else if (c.isDark) BrandCyan else BrandBlue
    val homeTime = WorldClockCatalog.formatTime(homeZone.zoneId, timeFormat, includeSeconds = false, nowMs = displayMs)
    val homeDate = WorldClockCatalog.formatDate(homeZone.zoneId, nowMs = displayMs)
    val homeDayDelta = WorldClockCatalog.relativeDayDelta(homeZone.zoneId, nowMs, displayMs)
    val homeTod = timeOfDayInfo(WorldClockCatalog.getHourOfDay(homeZone.zoneId, displayMs), c.isDark)

    val quickSteps = remember { listOf(-360, -180, -60, -15, 0, 15, 60, 180, 360) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Dedicated Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(c.surfaceColor)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.close),
                        tint = c.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.world_clock_converter_title),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = c.textPrimary,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "${selectedZones.size + 1} zones • -12h to +12h",
                        fontSize = 10.sp,
                        color = c.textSecondary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (isPreviewMode) {
                Button(
                    onClick = {
                        customBaseMs = null
                        offsetMinutes = 0
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyclicAccent.copy(alpha = 0.2f),
                        contentColor = CyclicAccent
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.world_clock_converter_reset),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(BrandBlue.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = stringResource(R.string.world_clock_converter_live),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (c.isDark) BrandCyan else BrandBlue,
                        letterSpacing = 0.8.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Pinned Modern Slider Control Panel
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.Transparent,
            border = BorderStroke(1.dp, accent.copy(alpha = if (isPreviewMode) 0.55f else 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            if (c.isDark) {
                                listOf(Color(0xFF14253E), Color(0xFF0C1628))
                            } else {
                                listOf(Color(0xFFEAF3FF), Color(0xFFF6F9FF))
                            }
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Home Zone Header & Offset Badge
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(BrandBlue.copy(alpha = 0.2f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.world_clock_home_badge),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (c.isDark) BrandCyan else BrandBlue,
                                        letterSpacing = 0.7.sp
                                    )
                                }
                                TimeOfDayPill(homeTod)
                                if (homeDayDelta != 0) {
                                    DayChangePill(delta = homeDayDelta)
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = homeZone.displayTitle,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = c.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(accent.copy(alpha = 0.16f))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = when {
                                    offsetMinutes != 0 -> formatConverterOffset(offsetMinutes)
                                    hasCustomTime -> "CUSTOM"
                                    else -> "NOW"
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = accent
                            )
                        }
                    }

                    // Large Home Preview Time & Date (tap to pick a desired date & time)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { openDateTimePicker() }
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = homeTime,
                            fontSize = if (timeFormat == "24H") 36.sp else 30.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            color = accent
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(bottom = 5.dp)
                        ) {
                            Text(
                                text = homeDate,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = c.textSecondary
                            )
                            Icon(
                                imageVector = Icons.Default.CalendarToday,
                                contentDescription = "Pick date and time",
                                tint = accent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    // Ruler Slider (-12h to +12h, 15m snap)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Slider(
                            value = offsetMinutes.toFloat(),
                            onValueChange = { raw ->
                                offsetMinutes = (Math.round(raw / 15f) * 15).coerceIn(-720, 720)
                            },
                            valueRange = -720f..720f,
                            steps = 95,
                            colors = SliderDefaults.colors(
                                thumbColor = accent,
                                activeTrackColor = accent,
                                inactiveTrackColor = c.outlineColor.copy(alpha = 0.6f),
                                activeTickColor = Color.Transparent,
                                inactiveTickColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp)
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            listOf(-720 to "-12h", -360 to "-6h", 0 to "NOW", 360 to "+6h", 720 to "+12h").forEach { (valMin, label) ->
                                val isActive = offsetMinutes == valMin
                                Text(
                                    text = label,
                                    fontSize = 10.sp,
                                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (isActive) accent else c.textSecondary,
                                    modifier = Modifier.clickable { offsetMinutes = valMin }
                                )
                            }
                        }
                    }

                    // Quick Jump Chips + Date & Time Picker Chip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (hasCustomTime) accent.copy(alpha = 0.22f) else BrandBlue.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, if (hasCustomTime) accent.copy(alpha = 0.7f) else BrandBlue.copy(alpha = 0.45f)),
                            modifier = Modifier.clickable { openDateTimePicker() }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CalendarToday,
                                    contentDescription = null,
                                    tint = if (hasCustomTime) accent else BrandBlue,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "Date & Time",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (hasCustomTime) accent else BrandBlue
                                )
                            }
                        }
                        quickSteps.forEach { step ->
                            val selected = !hasCustomTime && offsetMinutes == step
                            val label = if (step == 0) (if (hasCustomTime) "Base" else "NOW") else formatConverterOffset(step)
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = if (selected) accent.copy(alpha = 0.22f) else c.surfaceColor.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, if (selected) accent.copy(alpha = 0.65f) else c.outlineColor),
                                modifier = Modifier.clickable { offsetMinutes = step }
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) accent else c.textSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Simultaneous Countries Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ALL SELECTED COUNTRIES (${selectedZones.size})",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = c.textSecondary,
                letterSpacing = 0.9.sp
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    Icons.Default.Schedule,
                    contentDescription = null,
                    tint = c.textDisabled,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = if (isPreviewMode) "Previewing ${formatConverterOffset(offsetMinutes)}" else "Live times",
                    fontSize = 10.sp,
                    color = if (isPreviewMode) accent else c.textDisabled,
                    fontWeight = if (isPreviewMode) FontWeight.Bold else FontWeight.Normal
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        if (selectedZones.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = c.surfaceColor,
                border = BorderStroke(1.dp, c.outlineColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onBack() }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.Public, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.world_clock_empty_title),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Go back to add countries and compare them simultaneously.",
                        fontSize = 12.sp,
                        color = c.textSecondary
                    )
                }
            }
        } else {
            // Compact, high-density cards so users see many countries simultaneously
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = bottomPadding),
                modifier = Modifier.fillMaxSize()
            ) {
                items(selectedZones, key = { it.zoneId }) { zone ->
                    val zTime = WorldClockCatalog.formatTime(zone.zoneId, timeFormat, includeSeconds = false, nowMs = displayMs)
                    val zDate = WorldClockCatalog.formatDate(zone.zoneId, nowMs = displayMs)
                    val zDiff = WorldClockCatalog.formatDiffFromHome(zone.zoneId, homeZone.zoneId, nowMs = displayMs)
                    val zRelDay = WorldClockCatalog.relativeDayLabel(zone.zoneId, homeZone.zoneId, nowMs = displayMs)
                    val zShiftFromNow = WorldClockCatalog.relativeDayDelta(zone.zoneId, nowMs, displayMs)
                    val zTod = timeOfDayInfo(WorldClockCatalog.getHourOfDay(zone.zoneId, displayMs), c.isDark)
                    val isDifferentDayFromHome = zRelDay != "Today"

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = c.surfaceColor,
                        border = BorderStroke(
                            1.dp,
                            if (zShiftFromNow != 0) CyclicAccent.copy(alpha = 0.55f)
                            else if (isDifferentDayFromHome) BrandBlue.copy(alpha = 0.4f)
                            else c.outlineColor
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = zone.displayTitle,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = c.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    TimeOfDayPill(zTod)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = zDiff,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = c.textSecondary
                                    )
                                    Text(
                                        text = "•",
                                        fontSize = 10.sp,
                                        color = c.textDisabled
                                    )
                                    Text(
                                        text = zRelDay,
                                        fontSize = 11.sp,
                                        fontWeight = if (isDifferentDayFromHome) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = if (isDifferentDayFromHome) {
                                            if (zRelDay == "Tomorrow") Color(0xFF10B981) else Color(0xFFF59E0B)
                                        } else c.textSecondary
                                    )
                                    if (zShiftFromNow != 0) {
                                        DayChangePill(delta = zShiftFromNow)
                                    }
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = zTime,
                                    fontSize = if (timeFormat == "24H") 22.sp else 19.sp,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (zShiftFromNow != 0) CyclicAccent else c.textPrimary
                                )
                                Text(
                                    text = zDate,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (zShiftFromNow != 0 || isDifferentDayFromHome) accent else c.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class TimeOfDayUi(
    val label: String,
    val color: Color,
    val isDay: Boolean,
    val isTwilight: Boolean
)

private fun timeOfDayInfo(hour: Int, isDark: Boolean): TimeOfDayUi = when (hour) {
    in 6..11 -> TimeOfDayUi("AM", if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706), isDay = true, isTwilight = false)
    in 12..16 -> TimeOfDayUi("Day", if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7), isDay = true, isTwilight = false)
    in 17..19 -> TimeOfDayUi("Eve", if (isDark) Color(0xFFFB923C) else Color(0xFFEA580C), isDay = false, isTwilight = true)
    else -> TimeOfDayUi("Night", if (isDark) Color(0xFF94A3B8) else Color(0xFF475569), isDay = false, isTwilight = false)
}

@Composable
private fun TimeOfDayPill(tod: TimeOfDayUi) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(tod.color.copy(alpha = 0.16f))
            .padding(horizontal = 5.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = when {
                tod.isTwilight -> Icons.Default.WbTwilight
                tod.isDay -> Icons.Default.WbSunny
                else -> Icons.Default.NightsStay
            },
            contentDescription = null,
            tint = tod.color,
            modifier = Modifier.size(10.dp)
        )
    }
}

@Composable
private fun DayChangePill(delta: Int) {
    val isNext = delta > 0
    val color = if (isNext) Color(0xFF10B981) else Color(0xFFF59E0B)
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(color.copy(alpha = 0.18f))
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Text(
            text = if (isNext) "+1d" else "-1d",
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            color = color
        )
    }
}

@Composable
private fun WorldZonePickerDialog(
    title: String,
    excludedZoneIds: Set<String>,
    timeFormat: String,
    onDismiss: () -> Unit,
    onSelect: (WorldClockZone) -> Unit
) {
    val c = LocalAppColors.current
    var query by remember { mutableStateOf("") }
    val results = remember(query, excludedZoneIds) {
        WorldClockCatalog.search(query).filterNot { it.zoneId in excludedZoneIds }
    }
    val nowMs = remember { System.currentTimeMillis() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceColor,
        titleContentColor = c.textPrimary,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close), tint = c.textSecondary)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.world_clock_search_hint), fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (results.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.world_clock_no_results),
                            fontSize = 13.sp,
                            color = c.textSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(results, key = { it.zoneId }) { zone ->
                            val previewTime = WorldClockCatalog.formatTime(zone.zoneId, timeFormat, includeSeconds = false, nowMs = nowMs)
                            val offset = WorldClockCatalog.formatOffsetLabel(zone.zoneId, nowMs = nowMs)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.surfaceVariant.copy(alpha = 0.6f))
                                    .clickable { onSelect(zone) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = zone.displayTitle,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = c.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${zone.country} • $offset",
                                        fontSize = 11.sp,
                                        color = c.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = previewTime,
                                    fontSize = 13.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandBlue
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close), color = BrandBlue, fontWeight = FontWeight.Bold)
            }
        }
    )
}

private fun formatConverterOffset(minutes: Int): String {
    if (minutes == 0) return "LIVE"
    val sign = if (minutes > 0) "+" else "-"
    val absMin = kotlin.math.abs(minutes)
    val h = absMin / 60
    val m = absMin % 60
    return when {
        h > 0 && m > 0 -> "$sign${h}h ${m}m"
        h > 0 -> "$sign${h}h"
        else -> "$sign${m}m"
    }
}
