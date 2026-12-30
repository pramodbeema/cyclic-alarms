package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [Alarm::class, AlarmLog::class, AlarmGroup::class, WakeUpSession::class], version = 8, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun alarmGroupDao(): AlarmGroupDao
    abstract fun wakeUpSessionDao(): WakeUpSessionDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN snoozeMinutes INTEGER NOT NULL DEFAULT 5")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN recurrenceSubtype TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE alarms ADD COLUMN monthlyDates TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE alarms ADD COLUMN monthlyDayOrdinal INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE alarms ADD COLUMN monthlyDayOfWeek INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE alarms ADD COLUMN yearlyMonths TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN recurrenceInterval INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS alarm_groups (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        soundPreset TEXT NOT NULL DEFAULT 'High Pitch',
                        customTrackUri TEXT NOT NULL DEFAULT '',
                        vibrate INTEGER NOT NULL DEFAULT 1,
                        reminderEnabled INTEGER NOT NULL DEFAULT 0,
                        reminderMinutes INTEGER NOT NULL DEFAULT 30,
                        createdAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL("ALTER TABLE alarms ADD COLUMN groupId INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE alarms ADD COLUMN reminderEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE alarms ADD COLUMN reminderMinutes INTEGER NOT NULL DEFAULT 30")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN skippedDates TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN wakeUpAssuranceEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE alarms ADD COLUMN wakeUpMaxSnoozes INTEGER NOT NULL DEFAULT 3")
                db.execSQL("ALTER TABLE alarms ADD COLUMN wakeUpChallengeType TEXT NOT NULL DEFAULT 'QR'")
                db.execSQL("ALTER TABLE alarms ADD COLUMN wakeUpMathDifficulty TEXT NOT NULL DEFAULT 'MEDIUM'")
                db.execSQL("ALTER TABLE alarms ADD COLUMN wakeUpMathCount INTEGER NOT NULL DEFAULT 3")
                db.execSQL("ALTER TABLE alarms ADD COLUMN wakeUpStepsTarget INTEGER NOT NULL DEFAULT 25")
                db.execSQL("ALTER TABLE alarms ADD COLUMN wakeUpQrCode TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS wake_up_sessions (
                        sessionId TEXT PRIMARY KEY NOT NULL,
                        alarmId INTEGER NOT NULL,
                        requestCode INTEGER NOT NULL,
                        label TEXT NOT NULL,
                        hour INTEGER NOT NULL,
                        minute INTEGER NOT NULL,
                        soundPreset TEXT NOT NULL,
                        customTrackUri TEXT NOT NULL DEFAULT '',
                        vibrate INTEGER NOT NULL DEFAULT 1,
                        volume REAL NOT NULL DEFAULT 1.0,
                        snoozeIntervalMinutes INTEGER NOT NULL DEFAULT 5,
                        originalTriggerTime INTEGER NOT NULL,
                        state TEXT NOT NULL DEFAULT 'RINGING',
                        snoozeUsed INTEGER NOT NULL DEFAULT 0,
                        snoozedAt INTEGER NOT NULL DEFAULT 0,
                        nextRingAt INTEGER NOT NULL DEFAULT 0,
                        wakeUpAssuranceEnabled INTEGER NOT NULL DEFAULT 0,
                        wakeUpMaxSnoozes INTEGER NOT NULL DEFAULT 3,
                        wakeUpChallengeType TEXT NOT NULL DEFAULT 'QR',
                        wakeUpMathDifficulty TEXT NOT NULL DEFAULT 'MEDIUM',
                        wakeUpMathCount INTEGER NOT NULL DEFAULT 3,
                        wakeUpStepsTarget INTEGER NOT NULL DEFAULT 25,
                        wakeUpQrCode TEXT NOT NULL DEFAULT '',
                        updatedAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "cyclic_alarms_db"
                )
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
