package com.example.data

import android.content.Context
import com.example.util.WidgetTileSyncHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

class AlarmRepository(
    private val alarmDao: AlarmDao,
    context: Context,
    private val alarmGroupDao: AlarmGroupDao? = null
) {
    private val appContext = context.applicationContext
    private val scheduler = AlarmScheduler(appContext)

    val alarms: Flow<List<Alarm>> = alarmDao.getAllAlarms()
    val logs: Flow<List<AlarmLog>> = alarmDao.getAllLogs()
    val groups: Flow<List<AlarmGroup>> = alarmGroupDao?.getAllGroups() ?: emptyFlow()

    suspend fun getAlarmById(id: Int): Alarm? {
        return alarmDao.getAlarmById(id)
    }

    suspend fun insertAlarm(alarm: Alarm) {
        val insertedId = alarmDao.insertAlarm(alarm)
        // Retrieve alarm with proper ID to schedule
        val savedAlarm = alarmDao.getAlarmById(insertedId.toInt())
        if (savedAlarm != null) {
            scheduler.schedule(savedAlarm)
        }
        WidgetTileSyncHelper.refreshTilesAndWidgets(appContext)
    }

    suspend fun updateAlarm(alarm: Alarm) {
        alarmDao.updateAlarm(alarm)
        if (alarm.isEnabled) {
            scheduler.schedule(alarm)
        } else {
            scheduler.cancel(alarm)
        }
        WidgetTileSyncHelper.refreshTilesAndWidgets(appContext)
    }

    suspend fun deleteAlarm(alarm: Alarm) {
        scheduler.cancel(alarm)
        alarmDao.deleteAlarm(alarm)
        WidgetTileSyncHelper.refreshTilesAndWidgets(appContext)
    }

    suspend fun insertLog(log: AlarmLog) {
        alarmDao.insertLog(log)
    }

    suspend fun clearLogs() {
        alarmDao.clearLogs()
    }

    suspend fun insertGroup(group: AlarmGroup): Long {
        return alarmGroupDao?.insertGroup(group) ?: -1L
    }

    suspend fun updateGroup(group: AlarmGroup) {
        alarmGroupDao?.updateGroup(group)
    }

    suspend fun deleteGroup(group: AlarmGroup) {
        alarmGroupDao?.ungroupAlarms(group.id)
        alarmGroupDao?.deleteGroup(group)
    }
}
