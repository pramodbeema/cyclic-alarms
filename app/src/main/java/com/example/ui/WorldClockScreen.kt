package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
    val c = LocalAppColors.current
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var offsetMinutes by remember { mutableStateOf(0) } // -720..+720 (-12h..+12h in 15m steps)
    var showHomePicker by remember { mutableStateOf(false) }
    var showAddPicker by remember { mutableStateOf(false) }

    val isPreviewMode = offsetMinutes != 0
    val displayMs = nowMs + offsetMinutes * 60_000L

    LaunchedEffect(isPreviewMode) {
        if (isPreviewMode) return@LaunchedEffect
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
            // Home Country Card
            item(key = "home_zone") {
                val homeTime = WorldClockCatalog.formatTime(homeZone.zoneId, timeFormat, includeSeconds = !isPreviewMode, nowMs = displayMs)
                val homeDate = WorldClockCatalog.formatDate(homeZone.zoneId, nowMs = displayMs)
                val homeOffset = WorldClockCatalog.formatOffsetLabel(homeZone.zoneId, nowMs = displayMs)

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (c.isDark) Color(0xFF14243D) else Color(0xFFEAF2FF),
                    border = BorderStroke(
                        1.dp,
                        if (isPreviewMode) CyclicAccent.copy(alpha = 0.75f) else BrandBlue.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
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
                                if (isPreviewMode) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(CyclicAccent.copy(alpha = 0.22f))
                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = "${stringResource(R.string.world_clock_converter_preview)} ${formatConverterOffset(offsetMinutes)}",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = CyclicAccent,
                                            letterSpacing = 0.6.sp
                                        )
                                    }
                                } else {
                                    Text(
                                        text = homeOffset,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = c.textSecondary
                                    )
                                }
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
                                color = if (isPreviewMode) CyclicAccent else if (c.isDark) BrandCyan else BrandBlue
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

            // Samsung Clock–style Time Zone Converter Slider
            item(key = "time_converter_slider") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.surfaceColor,
                    border = BorderStroke(
                        1.dp,
                        if (isPreviewMode) CyclicAccent.copy(alpha = 0.55f) else c.outlineColor
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = if (isPreviewMode) CyclicAccent else BrandBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.world_clock_converter_title),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = c.textSecondary,
                                    letterSpacing = 0.9.sp
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(
                                            if (isPreviewMode) CyclicAccent.copy(alpha = 0.2f)
                                            else BrandBlue.copy(alpha = 0.14f)
                                        )
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (isPreviewMode) formatConverterOffset(offsetMinutes)
                                               else stringResource(R.string.world_clock_converter_live),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isPreviewMode) CyclicAccent else BrandBlue
                                    )
                                }
                            }

                            if (isPreviewMode) {
                                TextButton(
                                    onClick = { offsetMinutes = 0 },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(26.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = stringResource(R.string.world_clock_converter_reset),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = BrandBlue
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.world_clock_converter_hint),
                            fontSize = 11.sp,
                            color = c.textDisabled
                        )

                        Slider(
                            value = offsetMinutes.toFloat(),
                            onValueChange = { raw ->
                                // Snap to 15-minute increments for accurate half/quarter-hour time zones
                                val snapped = (Math.round(raw / 15f) * 15).coerceIn(-720, 720)
                                offsetMinutes = snapped
                            },
                            valueRange = -720f..720f,
                            steps = 95,
                            colors = SliderDefaults.colors(
                                thumbColor = if (isPreviewMode) CyclicAccent else BrandBlue,
                                activeTrackColor = if (isPreviewMode) CyclicAccent else BrandBlue,
                                inactiveTrackColor = c.outlineColor
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "-12h",
                                fontSize = 10.sp,
                                color = c.textSecondary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { offsetMinutes = (offsetMinutes - 60).coerceAtLeast(-720) }
                            )
                            Text(
                                text = "NOW",
                                fontSize = 10.sp,
                                color = if (!isPreviewMode) BrandBlue else c.textSecondary,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.clickable { offsetMinutes = 0 }
                            )
                            Text(
                                text = "+12h",
                                fontSize = 10.sp,
                                color = c.textSecondary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { offsetMinutes = (offsetMinutes + 60).coerceAtLeast(-720).coerceAtMost(720) }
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
                    val zTime = WorldClockCatalog.formatTime(zone.zoneId, timeFormat, includeSeconds = !isPreviewMode, nowMs = displayMs)
                    val zDate = WorldClockCatalog.formatDate(zone.zoneId, nowMs = displayMs)
                    val zDiff = WorldClockCatalog.formatDiffFromHome(zone.zoneId, homeZone.zoneId, nowMs = displayMs)
                    val zRelDay = WorldClockCatalog.relativeDayLabel(zone.zoneId, homeZone.zoneId, nowMs = displayMs)
                    val zOffset = WorldClockCatalog.formatOffsetLabel(zone.zoneId, nowMs = displayMs)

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
