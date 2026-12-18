package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "alarm_groups")
data class AlarmGroup(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val soundPreset: String = "High Pitch",
    val customTrackUri: String = "",
    val vibrate: Boolean = true,
    val reminderEnabled: Boolean = false,
    val reminderMinutes: Int = 30,
    val createdAt: Long = System.currentTimeMillis()
)
