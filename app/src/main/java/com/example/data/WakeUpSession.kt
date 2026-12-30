package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Persists an active or snoozed wake-up session independently of the scheduled [Alarm] row.
 *
 * Key guarantees:
 * - Snoozes are tracked strictly inside the originating session (`snoozeUsed` / `nextRingAt`)
 *   rather than creating duplicate rows in the `alarms` table.
 * - Each session has its own unique [requestCode] so overlapping/concurrent alarms never
 *   cancel, delay, or overwrite each other's PendingIntents.
 * - Persisting sessions in Room allows surviving process death and device restarts.
 */
@Entity(tableName = "wake_up_sessions")
data class WakeUpSession(
    @PrimaryKey val sessionId: String,
    val alarmId: Int,
    val requestCode: Int,
    val label: String,
    val hour: Int,
    val minute: Int,
    val soundPreset: String,
    val customTrackUri: String = "",
    val vibrate: Boolean = true,
    val volume: Float = 1.0f,
    val snoozeIntervalMinutes: Int = 5,
    val originalTriggerTime: Long,
    val state: String = STATE_RINGING,
    val snoozeUsed: Int = 0,
    val snoozedAt: Long = 0L,
    val nextRingAt: Long = 0L,
    val wakeUpAssuranceEnabled: Boolean = false,
    val wakeUpMaxSnoozes: Int = 3,
    val wakeUpChallengeType: String = CHALLENGE_QR,
    val wakeUpMathDifficulty: String = DIFFICULTY_MEDIUM,
    val wakeUpMathCount: Int = 3,
    val wakeUpStepsTarget: Int = 25,
    val wakeUpQrCode: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    val snoozesRemaining: Int
        get() = if (wakeUpAssuranceEnabled) (wakeUpMaxSnoozes - snoozeUsed).coerceAtLeast(0) else Int.MAX_VALUE

    val canSnooze: Boolean
        get() = !wakeUpAssuranceEnabled || snoozeUsed < wakeUpMaxSnoozes

    val isChallengeRequired: Boolean
        get() = wakeUpAssuranceEnabled && snoozeUsed >= wakeUpMaxSnoozes

    val effectiveChallengeType: String
        get() = when {
            wakeUpChallengeType == CHALLENGE_QR && wakeUpQrCode.isBlank() -> CHALLENGE_MATH
            wakeUpChallengeType in listOf(CHALLENGE_QR, CHALLENGE_MATH, CHALLENGE_STEPS) -> wakeUpChallengeType
            else -> CHALLENGE_MATH
        }

    companion object {
        const val STATE_RINGING = "RINGING"
        const val STATE_SNOOZED = "SNOOZED"
        const val STATE_CHALLENGE_ACTIVE = "CHALLENGE_ACTIVE"
        const val STATE_COMPLETED = "COMPLETED"

        const val CHALLENGE_QR = "QR"
        const val CHALLENGE_MATH = "MATH"
        const val CHALLENGE_STEPS = "STEPS"

        const val DIFFICULTY_EASY = "EASY"
        const val DIFFICULTY_MEDIUM = "MEDIUM"
        const val DIFFICULTY_HARD = "HARD"
    }
}
