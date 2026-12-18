package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmGroupDao {
    @Query("SELECT * FROM alarm_groups ORDER BY createdAt ASC")
    fun getAllGroups(): Flow<List<AlarmGroup>>

    @Query("SELECT * FROM alarm_groups WHERE id = :id LIMIT 1")
    suspend fun getGroupById(id: Int): AlarmGroup?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGroup(group: AlarmGroup): Long

    @Update
    suspend fun updateGroup(group: AlarmGroup)

    @Delete
    suspend fun deleteGroup(group: AlarmGroup)

    @Query("UPDATE alarms SET groupId = NULL WHERE groupId = :groupId")
    suspend fun ungroupAlarms(groupId: Int)
}
