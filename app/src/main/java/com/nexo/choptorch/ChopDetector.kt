package com.nexo.choptorch

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Double-chop gesture detector.
 *
 * Looks for two sharp lateral/wrist-chop linear acceleration spikes separated by
 * [MIN_CHOP_INTERVAL_MS]..[MAX_CHOP_INTERVAL_MS], followed by [COOLDOWN_MS] to
 * prevent accidental double toggles.
 */
class ChopDetector(
    private var threshold: Float = 14.3f,
    private val onDoubleChop: () -> Unit,
    private val onMagnitude: (Float) -> Unit = {},
    private val onChopProgress: (Int) -> Unit = {}
) {
    private var gravityX = 0f
    private var gravityY = 0f
    private var gravityZ = 0f

    private var firstChopTimeMs = 0L
    private var lastTriggerTimeMs = 0L
    private var lastSampleResetMs = 0L

    fun setThreshold(value: Float) {
        threshold = value.coerceIn(8f, 100f)
    }

    fun reset() {
        firstChopTimeMs = 0L
        onChopProgress(0)
    }

    /**
     * Feed linear acceleration (m/s², gravity already removed).
     */
    fun onLinearAcceleration(x: Float, y: Float, z: Float, nowMs: Long) {
        // Chop motion is strongly dominated by the X axis (side-to-side karate chop),
        // with some Z/Y contribution so holding the phone slightly angled still feels natural.
        val magnitude = sqrt(x * x * 1.15f + y * y * 0.18f + z * z * 0.35f)
        processMagnitude(abs(x), magnitude, nowMs)
    }

    /**
     * Fallback for devices without TYPE_LINEAR_ACCELERATION: strips gravity with a high-pass filter.
     */
    fun onRawAccelerometer(x: Float, y: Float, z: Float, nowMs: Long) {
        val alpha = 0.8f
        gravityX = alpha * gravityX + (1f - alpha) * x
        gravityY = alpha * gravityY + (1f - alpha) * y
        gravityZ = alpha * gravityZ + (1f - alpha) * z
        onLinearAcceleration(x - gravityX, y - gravityY, z - gravityZ, nowMs)
    }

    private fun processMagnitude(lateralX: Float, weightedMagnitude: Float, nowMs: Long) {
        // Throttle UI meter updates slightly (~30 Hz) to keep overhead low.
        if (nowMs - lastSampleResetMs >= 33L) {
            lastSampleResetMs = nowMs
            onMagnitude(weightedMagnitude)
        }

        if (nowMs - lastTriggerTimeMs < COOLDOWN_MS) {
            return
        }

        // Expire first chop if the second chop didn't happen in time.
        if (firstChopTimeMs != 0L && nowMs - firstChopTimeMs > MAX_CHOP_INTERVAL_MS) {
            firstChopTimeMs = 0L
            onChopProgress(0)
        }

        val isChopPeak = weightedMagnitude >= threshold && lateralX >= threshold * 0.55f
        if (!isChopPeak) return

        if (firstChopTimeMs == 0L) {
            firstChopTimeMs = nowMs
            onChopProgress(1)
        } else {
            val elapsed = nowMs - firstChopTimeMs
            if (elapsed in MIN_CHOP_INTERVAL_MS..MAX_CHOP_INTERVAL_MS) {
                firstChopTimeMs = 0L
                lastTriggerTimeMs = nowMs
                onChopProgress(2)
                onDoubleChop()
            }
        }
    }

    companion object {
        private const val MIN_CHOP_INTERVAL_MS = 130L
        private const val MAX_CHOP_INTERVAL_MS = 600L
        private const val COOLDOWN_MS = 950L
    }
}
