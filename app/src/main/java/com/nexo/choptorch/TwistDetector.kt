package com.nexo.choptorch

import kotlin.math.abs

/**
 * Double-twist wrist gesture detector for launching the camera.
 *
 * Detects a rapid back-and-forth wrist twist around the phone's long (Y) axis
 * using the gyroscope (rad/s). Specifically requires 3 consecutive alternating
 * angular-velocity peaks (+ / - / + or - / + / -) within [MAX_GESTURE_WINDOW_MS].
 */
class TwistDetector(
    private var threshold: Float = 6.0f,
    private val onDoubleTwist: () -> Unit,
    private val onMagnitude: (Float) -> Unit = {},
    private val onTwistProgress: (Int) -> Unit = {}
) {
    private var lastDirection = 0 // -1 or +1
    private var alternatingCount = 0
    private var firstPeakTimeMs = 0L
    private var lastPeakTimeMs = 0L
    private var lastTriggerTimeMs = 0L
    private var lastSampleUpdateMs = 0L

    fun setThreshold(value: Float) {
        threshold = value.coerceIn(1.5f, 15.0f)
    }

    fun reset() {
        lastDirection = 0
        alternatingCount = 0
        firstPeakTimeMs = 0L
        lastPeakTimeMs = 0L
        onTwistProgress(0)
    }

    /**
     * Feed gyroscope angular velocity (rad/s). Y is the vertical/long axis of the phone
     * (turning the wrist like a doorknob).
     */
    fun onGyroscope(rx: Float, ry: Float, rz: Float, nowMs: Long) {
        val absY = abs(ry)

        if (nowMs - lastSampleUpdateMs >= 33L) {
            lastSampleUpdateMs = nowMs
            onMagnitude(absY)
        }

        if (nowMs - lastTriggerTimeMs < COOLDOWN_MS) {
            return
        }

        if (alternatingCount > 0 && nowMs - firstPeakTimeMs > MAX_GESTURE_WINDOW_MS) {
            reset()
        }

        // Ignore if dominated by pitch/roll noise (e.g., picking up the phone straight up).
        if (absY < threshold) return
        if (absY < abs(rx) * 0.85f && absY < abs(rz) * 0.85f) return

        val dir = if (ry > 0f) 1 else -1

        if (alternatingCount == 0) {
            lastDirection = dir
            alternatingCount = 1
            firstPeakTimeMs = nowMs
            lastPeakTimeMs = nowMs
            onTwistProgress(1)
        } else if (dir != lastDirection && nowMs - lastPeakTimeMs >= MIN_REVERSAL_GAP_MS) {
            lastDirection = dir
            alternatingCount++
            lastPeakTimeMs = nowMs
            onTwistProgress(alternatingCount)

            if (alternatingCount >= REQUIRED_ALTERNATING_PEAKS) {
                reset()
                lastTriggerTimeMs = nowMs
                onDoubleTwist()
            }
        }
    }

    companion object {
        private const val REQUIRED_ALTERNATING_PEAKS = 3
        private const val MIN_REVERSAL_GAP_MS = 75L
        private const val MAX_GESTURE_WINDOW_MS = 1150L
        private const val COOLDOWN_MS = 1400L
    }
}
