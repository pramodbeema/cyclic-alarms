package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface WakeUpSessionDao {
    @Query("SELECT * FROM wake_up_sessions WHERE state != 'COMPLETED' ORDER BY originalTriggerTime ASC")
    fun observeActiveSessions(): Flow<List<WakeUpSession>>

    @Query("SELECT * FROM wake_up_sessions WHERE state != 'COMPLETED' ORDER BY originalTriggerTime ASC")
    suspend fun getActiveSessions(): List<WakeUpSession>

    @Query("SELECT * FROM wake_up_sessions WHERE sessionId = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: String): WakeUpSession?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: WakeUpSession)

    @Query("DELETE FROM wake_up_sessions WHERE sessionId = :sessionId")
    suspend fun deleteById(sessionId: String)

    @Query("DELETE FROM wake_up_sessions WHERE state = 'COMPLETED'")
    suspend fun deleteCompleted()
}
