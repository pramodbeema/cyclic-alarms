package com.example.util

import com.example.data.WakeUpSession
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

data class MathProblem(
    val prompt: String,
    val answer: Int
)

object WakeUpChallengeEngine {

    /**
     * Generates a random arithmetic problem matched to the requested difficulty.
     * Results are always non-negative integers so entry on a numeric keypad is unambiguous.
     */
    fun generateMathProblem(
        difficulty: String = WakeUpSession.DIFFICULTY_MEDIUM,
        random: Random = Random.Default
    ): MathProblem {
        return when (difficulty) {
            WakeUpSession.DIFFICULTY_EASY -> {
                val a = random.nextInt(3, 20)
                val b = random.nextInt(2, 15)
                if (random.nextBoolean()) {
                    MathProblem("$a + $b = ?", a + b)
                } else {
                    val big = maxOf(a, b)
                    val small = minOf(a, b)
                    MathProblem("$big − $small = ?", big - small)
                }
            }
            WakeUpSession.DIFFICULTY_HARD -> {
                when (random.nextInt(3)) {
                    0 -> {
                        val a = random.nextInt(6, 15)
                        val b = random.nextInt(4, 12)
                        val c = random.nextInt(5, 30)
                        MathProblem("($a × $b) + $c = ?", a * b + c)
                    }
                    1 -> {
                        val a = random.nextInt(12, 35)
                        val b = random.nextInt(10, 29)
                        val c = random.nextInt(5, 20)
                        val sum = a + b
                        val sub = c.coerceAtMost(sum - 1)
                        MathProblem("$a + $b − $sub = ?", sum - sub)
                    }
                    else -> {
                        val a = random.nextInt(7, 16)
                        val b = random.nextInt(6, 14)
                        MathProblem("$a × $b = ?", a * b)
                    }
                }
            }
            else -> { // MEDIUM
                when (random.nextInt(3)) {
                    0 -> {
                        val a = random.nextInt(15, 70)
                        val b = random.nextInt(12, 55)
                        MathProblem("$a + $b = ?", a + b)
                    }
                    1 -> {
                        val a = random.nextInt(30, 99)
                        val b = random.nextInt(10, 45)
                        val big = maxOf(a, b)
                        val small = minOf(a, b)
                        MathProblem("$big − $small = ?", big - small)
                    }
                    else -> {
                        val a = random.nextInt(3, 12)
                        val b = random.nextInt(4, 12)
                        MathProblem("$a × $b = ?", a * b)
                    }
                }
            }
        }
    }

    /**
     * Exact comparison after trimming surrounding whitespace.
     */
    fun matchesQrCode(registeredCode: String, scannedCode: String): Boolean {
        val reg = registeredCode.trim()
        val scan = scannedCode.trim()
        return reg.isNotEmpty() && reg == scan
    }

    /**
     * Lightweight accelerometer-based step peak detector used as a fallback on devices
     * that do not expose a hardware [android.hardware.Sensor.TYPE_STEP_DETECTOR].
     */
    class StepPulseDetector(
        private val thresholdDelta: Float = 2.6f,
        private val minStepIntervalMs: Long = 320L
    ) {
        private var gravity = 9.81f
        private var lastStepTimeMs = 0L
        private var wasAboveThreshold = false

        fun onAccelerometerSample(x: Float, y: Float, z: Float, timestampMs: Long): Boolean {
            val magnitude = sqrt(x * x + y * y + z * z)
            // Low-pass filter to track gravity baseline
            gravity = gravity * 0.85f + magnitude * 0.15f
            val linearAccel = magnitude - gravity

            val isAbove = linearAccel > thresholdDelta
            var detected = false
            if (isAbove && !wasAboveThreshold && (timestampMs - lastStepTimeMs) >= minStepIntervalMs) {
                detected = true
                lastStepTimeMs = timestampMs
            }
            wasAboveThreshold = isAbove || (linearAccel > thresholdDelta * 0.55f && wasAboveThreshold)
            return detected
        }

        fun reset() {
            gravity = 9.81f
            lastStepTimeMs = 0L
            wasAboveThreshold = false
        }
    }

    /**
     * Returns a short privacy-friendly summary of a registered QR code value.
     */
    fun formatQrPreview(code: String): String {
        val trimmed = code.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.length <= 24) trimmed else "${trimmed.take(12)}…${trimmed.takeLast(8)}"
    }

    /**
     * Checks whether an answer string matches the expected numeric solution.
     */
    fun isMathAnswerCorrect(input: String, expected: Int): Boolean {
        val parsed = input.trim().toIntOrNull() ?: return false
        return abs(parsed - expected) == 0
    }
}
