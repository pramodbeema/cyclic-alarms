package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Alarm
import com.example.data.AlarmScheduler
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.DeleteRed
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.SuccessGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SkipOccurrencesDialog(
    alarm: Alarm,
    timeFormat: String,
    onDismiss: () -> Unit,
    onConfirmSkip: (Set<String>) -> Unit,
    onUnskipDate: (String) -> Unit,
    onClearAllSkips: () -> Unit
) {
    val c = LocalAppColors.current
    val existingSkipped = remember(alarm.skippedDates) { alarm.getSkippedDatesSet() }
    val dateFmt = remember { SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()) }
    val timeFmt = remember(timeFormat) {
        SimpleDateFormat(if (timeFormat == "24H") "HH:mm" else "h:mm a", Locale.getDefault())
    }

    // How many consecutive ACTIVE (not yet skipped) upcoming occurrences to skip
    var skipCount by remember { mutableStateOf(1) }

    // Fetch enough occurrences to display skipped ones plus several active future ones
    val allUpcoming = remember(alarm, skipCount) {
        val targetTotal = (existingSkipped.size + skipCount + 5).coerceIn(10, 30)
        AlarmScheduler.calculateUpcomingOccurrences(
            alarm = alarm,
            count = targetTotal,
            includeSkipped = true
        )
    }

    val activeUpcoming = remember(allUpcoming, existingSkipped) {
        allUpcoming.filter { !existingSkipped.contains(AlarmScheduler.dateKey(it)) }
    }

    val dateKeysToSkip = remember(activeUpcoming, skipCount) {
        activeUpcoming.take(skipCount).map { AlarmScheduler.dateKey(it) }.toSet()
    }

    val nextEligibleAfterSkip = remember(activeUpcoming, skipCount) {
        activeUpcoming.getOrNull(skipCount)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceColor,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.EventBusy, contentDescription = null, tint = Color(0xFFFF9800), modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        "Skip Upcoming Occurrences",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = c.textPrimary
                    )
                    Text(
                        "${alarm.label.ifBlank { "Alarm" }} • ${timeFmt.format(Date(allUpcoming.firstOrNull() ?: System.currentTimeMillis()))}",
                        fontSize = 11.sp,
                        color = c.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Choose how many consecutive upcoming occurrences to skip. Your recurrence interval and start date remain unchanged.",
                    fontSize = 12.sp,
                    color = c.textSecondary
                )

                // Quick count chips + stepper
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(1, 2, 3, 5).forEach { preset ->
                        val selected = skipCount == preset
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) Color(0xFFFF9800).copy(alpha = 0.22f) else c.surfaceVariant)
                                .border(
                                    BorderStroke(1.dp, if (selected) Color(0xFFFF9800) else c.outlineColor),
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { skipCount = preset }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                "$preset",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color(0xFFFF9800) else c.textPrimary
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = { if (skipCount > 1) skipCount-- },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Decrease", tint = c.textPrimary, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        "$skipCount",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = c.textPrimary
                    )
                    IconButton(
                        onClick = { if (skipCount < 20) skipCount++ },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Increase", tint = c.textPrimary, modifier = Modifier.size(16.dp))
                    }
                }

                // Preview list of occurrences
                Text(
                    "Schedule Preview",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = c.textSecondary,
                    letterSpacing = 0.8.sp
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(allUpcoming) { _, millis ->
                        val key = AlarmScheduler.dateKey(millis)
                        val isAlreadySkipped = existingSkipped.contains(key)
                        val willSkipNow = dateKeysToSkip.contains(key)
                        val isNextEligible = nextEligibleAfterSkip != null && millis == nextEligibleAfterSkip

                        val rowBg = when {
                            isAlreadySkipped -> c.surfaceVariant.copy(alpha = 0.5f)
                            willSkipNow -> Color(0xFFFF9800).copy(alpha = 0.14f)
                            isNextEligible -> SuccessGreen.copy(alpha = 0.12f)
                            else -> c.surfaceVariant.copy(alpha = 0.35f)
                        }
                        val rowBorder = when {
                            willSkipNow -> Color(0xFFFF9800).copy(alpha = 0.5f)
                            isNextEligible -> SuccessGreen.copy(alpha = 0.5f)
                            else -> c.outlineColor.copy(alpha = 0.5f)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(rowBg)
                                .border(BorderStroke(1.dp, rowBorder), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = dateFmt.format(Date(millis)),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isAlreadySkipped || willSkipNow) c.textSecondary else c.textPrimary,
                                    textDecoration = if (isAlreadySkipped || willSkipNow) TextDecoration.LineThrough else TextDecoration.None
                                )
                                Text(
                                    text = timeFmt.format(Date(millis)),
                                    fontSize = 10.sp,
                                    color = c.textSecondary
                                )
                            }
                            when {
                                isAlreadySkipped -> {
                                    TextButton(
                                        onClick = { onUnskipDate(key) },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) {
                                        Icon(Icons.Default.Restore, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("Restore", fontSize = 10.sp, color = BrandBlue, fontWeight = FontWeight.Bold)
                                    }
                                }
                                willSkipNow -> {
                                    Text(
                                        "WILL SKIP",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFFFF9800),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color(0xFFFF9800).copy(alpha = 0.18f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                isNextEligible -> {
                                    Text(
                                        "NEXT ALARM",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = SuccessGreen,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(SuccessGreen.copy(alpha = 0.18f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmSkip(dateKeysToSkip)
                    onDismiss()
                },
                enabled = dateKeysToSkip.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF9800), contentColor = Color.White)
            ) {
                Text(
                    "Skip ${dateKeysToSkip.size}",
                    fontWeight = FontWeight.ExtraBold
                )
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (existingSkipped.isNotEmpty()) {
                    TextButton(onClick = {
                        onClearAllSkips()
                        onDismiss()
                    }) {
                        Text("Clear Skips", color = DeleteRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = c.textSecondary, fontSize = 12.sp)
                }
            }
        }
    )
}
