package com.example

import com.example.data.Alarm
import com.example.data.AlarmExportImport
import com.example.data.WakeUpSession
import com.example.service.RingingState
import com.example.util.WakeUpChallengeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class WakeUpAssuranceTest {

    @Test
    fun alarmDefaultsKeepWakeUpAssuranceDisabled() {
        val alarm = Alarm(label = "Morning", hour = 7, minute = 0)
        assertFalse(alarm.wakeUpAssuranceEnabled)
        assertEquals(3, alarm.wakeUpMaxSnoozes)
        assertEquals(WakeUpSession.CHALLENGE_QR, alarm.wakeUpChallengeType)
        assertEquals("", alarm.wakeUpQrCode)
    }

    @Test
    fun sessionSnoozeCapAndChallengeEnforcement() {
        val base = WakeUpSession(
            sessionId = "alarm_1_1000",
            alarmId = 1,
            requestCode = 300_001,
            label = "Wake Up",
            hour = 6,
            minute = 30,
            soundPreset = "High Pitch",
            originalTriggerTime = 1000L,
            wakeUpAssuranceEnabled = true,
            wakeUpMaxSnoozes = 2,
            snoozeUsed = 0,
            wakeUpChallengeType = WakeUpSession.CHALLENGE_QR,
            wakeUpQrCode = "BATHROOM-QR-2026"
        )
        assertTrue(base.canSnooze)
        assertFalse(base.isChallengeRequired)
        assertEquals(2, base.snoozesRemaining)

        val afterFirstSnooze = base.copy(snoozeUsed = 1)
        assertTrue(afterFirstSnooze.canSnooze)
        assertFalse(afterFirstSnooze.isChallengeRequired)
        assertEquals(1, afterFirstSnooze.snoozesRemaining)

        val afterFinalSnooze = base.copy(snoozeUsed = 2)
        assertFalse(afterFinalSnooze.canSnooze)
        assertTrue(afterFinalSnooze.isChallengeRequired)
        assertEquals(0, afterFinalSnooze.snoozesRemaining)
    }

    @Test
    fun zeroMaxSnoozesRequiresChallengeImmediately() {
        val session = WakeUpSession(
            sessionId = "alarm_2_2000",
            alarmId = 2,
            requestCode = 300_002,
            label = "Exam",
            hour = 5,
            minute = 0,
            soundPreset = "High Pitch",
            originalTriggerTime = 2000L,
            wakeUpAssuranceEnabled = true,
            wakeUpMaxSnoozes = 0,
            snoozeUsed = 0,
            wakeUpChallengeType = WakeUpSession.CHALLENGE_STEPS,
            wakeUpStepsTarget = 30
        )
        assertFalse(session.canSnooze)
        assertTrue(session.isChallengeRequired)
        assertEquals(WakeUpSession.CHALLENGE_STEPS, session.effectiveChallengeType)
    }

    @Test
    fun qrWithoutRegisteredCodeFallsBackToMath() {
        val session = WakeUpSession(
            sessionId = "alarm_3_3000",
            alarmId = 3,
            requestCode = 300_003,
            label = "No QR",
            hour = 7,
            minute = 0,
            soundPreset = "High Pitch",
            originalTriggerTime = 3000L,
            wakeUpAssuranceEnabled = true,
            wakeUpChallengeType = WakeUpSession.CHALLENGE_QR,
            wakeUpQrCode = "   "
        )
        assertEquals(WakeUpSession.CHALLENGE_MATH, session.effectiveChallengeType)
    }

    @Test
    fun qrMatchingTrimsWhitespaceAndRejectsEmpty() {
        assertTrue(WakeUpChallengeEngine.matchesQrCode("KITCHEN-123", "  KITCHEN-123\n"))
        assertFalse(WakeUpChallengeEngine.matchesQrCode("KITCHEN-123", "BEDROOM-456"))
        assertFalse(WakeUpChallengeEngine.matchesQrCode("", "KITCHEN-123"))
        assertFalse(WakeUpChallengeEngine.matchesQrCode("   ", "   "))
    }

    @Test
    fun mathProblemsAcrossAllDifficultiesReturnNonNegativeAnswers() {
        val rng = Random(42)
        listOf(
            WakeUpSession.DIFFICULTY_EASY,
            WakeUpSession.DIFFICULTY_MEDIUM,
            WakeUpSession.DIFFICULTY_HARD
        ).forEach { diff ->
            repeat(50) {
                val p = WakeUpChallengeEngine.generateMathProblem(diff, rng)
                assertTrue("Expected non-negative answer for $diff: ${p.prompt}", p.answer >= 0)
                assertTrue(WakeUpChallengeEngine.isMathAnswerCorrect(p.answer.toString(), p.answer))
                assertFalse(WakeUpChallengeEngine.isMathAnswerCorrect((p.answer + 1).toString(), p.answer))
            }
        }
    }

    @Test
    fun stepPulseDetectorCountsDistinctSteps() {
        val detector = WakeUpChallengeEngine.StepPulseDetector(thresholdDelta = 2.5f, minStepIntervalMs = 300L)
        // Baseline gravity samples
        assertFalse(detector.onAccelerometerSample(0f, 9.81f, 0f, 0L))
        // Step peak 1
        assertTrue(detector.onAccelerometerSample(0f, 14.5f, 0f, 400L))
        // Bounce inside refractory period should not double-count
        assertFalse(detector.onAccelerometerSample(0f, 14.5f, 0f, 500L))
        // Return below threshold
        assertFalse(detector.onAccelerometerSample(0f, 9.5f, 0f, 650L))
        // Step peak 2 after refractory period
        assertTrue(detector.onAccelerometerSample(0f, 15.0f, 0f, 900L))
    }

    @Test
    fun concurrentRingingSessionsRemainIndependent() {
        RingingState.stopRinging()
        val s1 = RingingState.ActiveAlarm(
            sessionId = "s_1",
            requestCode = 300_010,
            alarmId = 10,
            label = "First",
            hour = 7,
            minute = 0,
            soundPreset = "High Pitch",
            vibrate = true,
            volume = 1f
        )
        val s2 = RingingState.ActiveAlarm(
            sessionId = "s_2",
            requestCode = 300_011,
            alarmId = 11,
            label = "Second",
            hour = 7,
            minute = 0,
            soundPreset = "Zen Bowl",
            vibrate = true,
            volume = 1f
        )
        RingingState.startRinging(s1)
        RingingState.startRinging(s2)
        assertEquals(2, RingingState.sessions.value.size)

        // Removing first session must leave second session intact
        RingingState.stopRingingSession("s_1")
        assertEquals(1, RingingState.sessions.value.size)
        assertEquals("s_2", RingingState.sessions.value.first().sessionId)

        RingingState.stopRingingSession("s_2")
        assertTrue(RingingState.sessions.value.isEmpty())
    }
}
