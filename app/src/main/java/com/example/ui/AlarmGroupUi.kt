package com.example.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.example.data.AlarmExportImport
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Alarm
import com.example.data.AlarmGroup
import java.util.Locale

@Composable
fun AlarmGroupsRow(
    groups: List<AlarmGroup>,
    alarms: List<Alarm>,
    onGroupClick: (AlarmGroup) -> Unit,
    onCreateGroup: (String) -> Unit,
    onToggleGroup: (AlarmGroup, Boolean) -> Unit,
    onImportAlarms: (List<Alarm>) -> Unit = {}
) {
    val context = LocalContext.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingImportAlarms by remember { mutableStateOf<List<Alarm>?>(null) }
    var duplicateCount by remember { mutableStateOf(0) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                val parsed = AlarmExportImport.parseAlarmsFromJson(json)
                if (parsed.isEmpty()) {
                    Toast.makeText(context, "No alarms found in file", Toast.LENGTH_SHORT).show()
                } else {
                    val dupes = parsed.count { AlarmExportImport.isDuplicate(it, alarms) }
                    if (dupes > 0) {
                        duplicateCount = dupes
                        pendingImportAlarms = parsed
                    } else {
                        onImportAlarms(parsed)
                        Toast.makeText(context, "Imported ${parsed.size} alarm(s)", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Failed to import alarms", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Alarm Groups",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Import", fontSize = 12.sp)
                }
                TextButton(
                    onClick = { showCreateDialog = true },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Group", fontSize = 12.sp)
                }
            }
        }

        if (groups.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(groups, key = { it.id }) { group ->
                    val groupAlarms = alarms.filter { it.groupId == group.id }
                    val anyEnabled = groupAlarms.any { it.isEnabled }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        tonalElevation = 2.dp,
                        modifier = Modifier
                            .widthIn(min = 140.dp, max = 200.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onGroupClick(group) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = group.name,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${groupAlarms.size} alarm${if (groupAlarms.size == 1) "" else "s"}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Switch(
                                checked = anyEnabled,
                                onCheckedChange = { onToggleGroup(group, it) },
                                modifier = Modifier.height(24.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        GroupNameDialog(
            title = "Create Alarm Group",
            initialName = "",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                onCreateGroup(name)
                showCreateDialog = false
            }
        )
    }

    pendingImportAlarms?.let { imported ->
        val nonDuplicates = imported.filter { !AlarmExportImport.isDuplicate(it, alarms) }
        AlertDialog(
            onDismissRequest = { pendingImportAlarms = null },
            title = { Text("Duplicate Alarms Found") },
            text = {
                Text(
                    "$duplicateCount of ${imported.size} alarm(s) already exist with the same time and schedule. " +
                        "How would you like to proceed?"
                )
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    if (nonDuplicates.isNotEmpty()) {
                        TextButton(onClick = {
                            onImportAlarms(nonDuplicates)
                            Toast.makeText(context, "Imported ${nonDuplicates.size} new alarm(s)", Toast.LENGTH_SHORT).show()
                            pendingImportAlarms = null
                        }) {
                            Text("Skip Duplicates (${nonDuplicates.size})")
                        }
                    }
                    TextButton(onClick = {
                        onImportAlarms(imported)
                        Toast.makeText(context, "Imported all ${imported.size} alarm(s)", Toast.LENGTH_SHORT).show()
                        pendingImportAlarms = null
                    }) {
                        Text("Import All Anyway")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportAlarms = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun GroupDetailsPage(
    group: AlarmGroup,
    allAlarms: List<Alarm>,
    allGroups: List<AlarmGroup>,
    timeFormat: String,
    onBack: () -> Unit,
    onRenameGroup: (AlarmGroup, String) -> Unit,
    onDeleteGroup: (AlarmGroup) -> Unit,
    onToggleGroupAlarms: (Int, Boolean) -> Unit,
    onSaveGroupSettings: (AlarmGroup, Boolean) -> Unit,
    onToggleAlarm: (Alarm) -> Unit,
    onEditAlarm: (Alarm) -> Unit,
    onMoveAlarmsToGroup: (Set<Int>, Int?) -> Unit,
    onBulkUpdateAlarms: (Set<Int>, (Alarm) -> Alarm) -> Unit,
    onBulkDeleteAlarms: (Set<Int>) -> Unit
) {
    BackHandler(onBack = onBack)

    val groupAlarms = remember(allAlarms, group.id) {
        allAlarms.filter { it.groupId == group.id }
    }
    val anyEnabled = groupAlarms.any { it.isEnabled }

    val context = LocalContext.current
    var selectedIds by remember { mutableStateOf(setOf<Int>()) }
    val inSelectionMode = selectedIds.isNotEmpty()

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val toExport = groupAlarms.filter { it.id in selectedIds }
                val json = AlarmExportImport.exportAlarmsToJson(toExport)
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                Toast.makeText(context, "Exported ${toExport.size} alarm(s)", Toast.LENGTH_SHORT).show()
                selectedIds = emptySet()
            } catch (e: Exception) {
                Toast.makeText(context, "Failed to export alarms", Toast.LENGTH_SHORT).show()
            }
        }
    }

    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteGroupConfirm by remember { mutableStateOf(false) }
    var showGroupSettingsDialog by remember { mutableStateOf(false) }
    var showAddExistingDialog by remember { mutableStateOf(false) }
    var showBulkAudioDialog by remember { mutableStateOf(false) }
    var showMoveGroupDialog by remember { mutableStateOf(false) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }

    BackHandler(enabled = inSelectionMode) {
        selectedIds = emptySet()
    }

    Scaffold(
        topBar = {
            if (inSelectionMode) {
                TopAppBar(
                    title = { Text("${selectedIds.size} selected") },
                    navigationIcon = {
                        IconButton(onClick = { selectedIds = emptySet() }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear selection")
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            selectedIds = if (selectedIds.size == groupAlarms.size) {
                                emptySet()
                            } else {
                                groupAlarms.map { it.id }.toSet()
                            }
                        }) {
                            Icon(Icons.Default.SelectAll, contentDescription = "Select all")
                        }
                        IconButton(onClick = { showBulkAudioDialog = true }) {
                            Icon(Icons.Default.MusicNote, contentDescription = "Sound & Vibration")
                        }
                        IconButton(onClick = { showMoveGroupDialog = true }) {
                            Icon(Icons.Default.DriveFileMove, contentDescription = "Move / Ungroup")
                        }
                        IconButton(onClick = { exportLauncher.launch("cyclic_alarms_export.json") }) {
                            Icon(Icons.Default.FileUpload, contentDescription = "Export selected")
                        }
                        IconButton(onClick = { showBulkDeleteConfirm = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete selected")
                        }
                    }
                )
            } else {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = group.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            IconButton(onClick = { showRenameDialog = true }) {
                                Icon(Icons.Default.Edit, contentDescription = "Rename group", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        Switch(
                            checked = anyEnabled,
                            onCheckedChange = { onToggleGroupAlarms(group.id, it) }
                        )
                        IconButton(onClick = { showGroupSettingsDialog = true }) {
                            Icon(Icons.Default.Tune, contentDescription = "Group settings")
                        }
                        IconButton(onClick = { showDeleteGroupConfirm = true }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete group")
                        }
                    }
                )
            }
        },
        floatingActionButton = {
            if (!inSelectionMode) {
                ExtendedFloatingActionButton(
                    onClick = { showAddExistingDialog = true },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Add Alarms") }
                )
            }
        },
        bottomBar = {
            if (inSelectionMode) {
                Surface(tonalElevation = 4.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        TextButton(onClick = {
                            onBulkUpdateAlarms(selectedIds) { it.copy(isEnabled = true) }
                            selectedIds = emptySet()
                        }) {
                            Text("Enable")
                        }
                        TextButton(onClick = {
                            onBulkUpdateAlarms(selectedIds) { it.copy(isEnabled = false) }
                            selectedIds = emptySet()
                        }) {
                            Text("Disable")
                        }
                        TextButton(onClick = {
                            onMoveAlarmsToGroup(selectedIds, null)
                            selectedIds = emptySet()
                        }) {
                            Text("Remove from Group")
                        }
                    }
                }
            }
        }
    ) { padding ->
        if (groupAlarms.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No alarms in this group.\nTap 'Add Alarms' to add existing alarms.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(groupAlarms, key = { it.id }) { alarm ->
                    val isSelected = alarm.id in selectedIds
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        tonalElevation = if (isSelected) 6.dp else 2.dp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .combinedClickable(
                                onClick = {
                                    if (inSelectionMode) {
                                        selectedIds = if (isSelected) selectedIds - alarm.id else selectedIds + alarm.id
                                    } else {
                                        onEditAlarm(alarm)
                                    }
                                },
                                onLongClick = {
                                    selectedIds = selectedIds + alarm.id
                                }
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = formatAlarmTimeForGroup(alarm.hour, alarm.minute, timeFormat),
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = alarm.label.ifBlank { "Alarm" },
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = buildString {
                                        append(alarm.soundPreset)
                                        if (alarm.vibrate) append(" · Vibrate")
                                        if (alarm.reminderEnabled) append(" · Reminder ${alarm.reminderMinutes}m")
                                    },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (inSelectionMode) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        selectedIds = if (checked) selectedIds + alarm.id else selectedIds - alarm.id
                                    }
                                )
                            } else {
                                Switch(
                                    checked = alarm.isEnabled,
                                    onCheckedChange = { onToggleAlarm(alarm) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRenameDialog) {
        GroupNameDialog(
            title = "Rename Group",
            initialName = group.name,
            onDismiss = { showRenameDialog = false },
            onConfirm = { newName ->
                onRenameGroup(group, newName)
                showRenameDialog = false
            }
        )
    }

    if (showDeleteGroupConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteGroupConfirm = false },
            title = { Text("Delete Group?") },
            text = { Text("Alarms in '${group.name}' will be ungrouped, not deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteGroupConfirm = false
                    onDeleteGroup(group)
                    onBack()
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteGroupConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showGroupSettingsDialog) {
        GroupSettingsDialog(
            group = group,
            onDismiss = { showGroupSettingsDialog = false },
            onSave = { updatedGroup, applyToExisting ->
                onSaveGroupSettings(updatedGroup, applyToExisting)
                showGroupSettingsDialog = false
            }
        )
    }

    if (showAddExistingDialog) {
        val availableAlarms = allAlarms.filter { it.groupId != group.id }
        AddAlarmsToGroupDialog(
            alarms = availableAlarms,
            timeFormat = timeFormat,
            onDismiss = { showAddExistingDialog = false },
            onAdd = { ids ->
                onMoveAlarmsToGroup(ids, group.id)
                showAddExistingDialog = false
            }
        )
    }

    if (showBulkAudioDialog) {
        BulkAudioSettingsDialog(
            onDismiss = { showBulkAudioDialog = false },
            onApply = { soundPreset, customUri, vibrate ->
                onBulkUpdateAlarms(selectedIds) { alarm ->
                    alarm.copy(
                        soundPreset = soundPreset ?: alarm.soundPreset,
                        customTrackUri = customUri ?: alarm.customTrackUri,
                        vibrate = vibrate ?: alarm.vibrate
                    )
                }
                showBulkAudioDialog = false
                selectedIds = emptySet()
            }
        )
    }

    if (showMoveGroupDialog) {
        MoveToGroupDialog(
            groups = allGroups.filter { it.id != group.id },
            onDismiss = { showMoveGroupDialog = false },
            onSelectGroup = { targetGroupId ->
                onMoveAlarmsToGroup(selectedIds, targetGroupId)
                showMoveGroupDialog = false
                selectedIds = emptySet()
            }
        )
    }

    if (showBulkDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            title = { Text("Delete ${selectedIds.size} Alarms?") },
            text = { Text("This will permanently delete the selected alarms.") },
            confirmButton = {
                TextButton(onClick = {
                    onBulkDeleteAlarms(selectedIds)
                    selectedIds = emptySet()
                    showBulkDeleteConfirm = false
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun GroupNameDialog(
    title: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Group Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onConfirm(name.trim()) }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun GroupSettingsDialog(
    group: AlarmGroup,
    onDismiss: () -> Unit,
    onSave: (AlarmGroup, Boolean) -> Unit
) {
    var soundPreset by remember { mutableStateOf(group.soundPreset) }
    var customUri by remember { mutableStateOf(group.customTrackUri) }
    var vibrate by remember { mutableStateOf(group.vibrate) }
    var reminderEnabled by remember { mutableStateOf(group.reminderEnabled) }
    var reminderMinutesText by remember { mutableStateOf(group.reminderMinutes.toString()) }

    val presets = listOf("High Pitch", "Zen Bowl", "Digital", "Gentle Chime", "Custom")
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            customUri = uri.toString()
            soundPreset = "Custom"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Group Settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Sound Preset", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(presets) { preset ->
                        FilterChip(
                            selected = soundPreset == preset,
                            onClick = {
                                if (preset == "Custom") {
                                    picker.launch("audio/*")
                                } else {
                                    soundPreset = preset
                                    customUri = ""
                                }
                            },
                            label = { Text(preset, fontSize = 12.sp) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Vibrate")
                    Switch(checked = vibrate, onCheckedChange = { vibrate = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Reminder Notification")
                    Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
                }
                if (reminderEnabled) {
                    OutlinedTextField(
                        value = reminderMinutesText,
                        onValueChange = { reminderMinutesText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Reminder minutes before") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                val updated = group.copy(
                    soundPreset = soundPreset,
                    customTrackUri = customUri,
                    vibrate = vibrate,
                    reminderEnabled = reminderEnabled,
                    reminderMinutes = reminderMinutesText.toIntOrNull()?.coerceAtLeast(1) ?: 30
                )
                TextButton(onClick = { onSave(updated, true) }) {
                    Text("Save & Apply to All")
                }
                TextButton(onClick = { onSave(updated, false) }) {
                    Text("Save Only")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun AddAlarmsToGroupDialog(
    alarms: List<Alarm>,
    timeFormat: String,
    onDismiss: () -> Unit,
    onAdd: (Set<Int>) -> Unit
) {
    var selected by remember { mutableStateOf(setOf<Int>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Alarms to Group") },
        text = {
            if (alarms.isEmpty()) {
                Text("All alarms are already in this group.")
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(alarms, key = { it.id }) { alarm ->
                        val checked = alarm.id in selected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (checked) selected - alarm.id else selected + alarm.id
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selected = if (it) selected + alarm.id else selected - alarm.id
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(formatAlarmTimeForGroup(alarm.hour, alarm.minute, timeFormat), fontWeight = FontWeight.Bold)
                                Text(alarm.label.ifBlank { "Alarm" }, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = selected.isNotEmpty(), onClick = { onAdd(selected) }) {
                Text("Add (${selected.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun BulkAudioSettingsDialog(
    onDismiss: () -> Unit,
    onApply: (String?, String?, Boolean?) -> Unit
) {
    var soundPreset by remember { mutableStateOf<String?>(null) }
    var customUri by remember { mutableStateOf<String?>(null) }
    var vibrate by remember { mutableStateOf<Boolean?>(null) }

    val presets = listOf("High Pitch", "Zen Bowl", "Digital", "Gentle Chime", "Custom")
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            customUri = uri.toString()
            soundPreset = "Custom"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bulk Sound & Vibration") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Sound / Ringtone", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(presets) { preset ->
                        FilterChip(
                            selected = soundPreset == preset,
                            onClick = {
                                if (preset == "Custom") {
                                    picker.launch("audio/*")
                                } else {
                                    soundPreset = preset
                                    customUri = ""
                                }
                            },
                            label = { Text(preset, fontSize = 12.sp) }
                        )
                    }
                }
                Text("Vibration", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = vibrate == true,
                        onClick = { vibrate = true },
                        label = { Text("Vibrate On") }
                    )
                    FilterChip(
                        selected = vibrate == false,
                        onClick = { vibrate = false },
                        label = { Text("Vibrate Off") }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(soundPreset, customUri, vibrate) }) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun MoveToGroupDialog(
    groups: List<AlarmGroup>,
    onDismiss: () -> Unit,
    onSelectGroup: (Int?) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move Alarms") },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                item {
                    ListItem(
                        headlineContent = { Text("Remove from Group (Ungrouped)") },
                        modifier = Modifier.clickable { onSelectGroup(null) }
                    )
                }
                items(groups, key = { it.id }) { group ->
                    ListItem(
                        headlineContent = { Text(group.name) },
                        modifier = Modifier.clickable { onSelectGroup(group.id) }
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun formatAlarmTimeForGroup(hour: Int, minute: Int, timeFormat: String): String {
    return if (timeFormat == "24H") {
        String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
    } else {
        val h = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        val amPm = if (hour < 12) "AM" else "PM"
        String.format(Locale.getDefault(), "%d:%02d %s", h, minute, amPm)
    }
}
