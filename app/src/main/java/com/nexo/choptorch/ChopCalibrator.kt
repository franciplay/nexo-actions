package com.nexo.choptorch

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlin.math.sqrt

/**
 * Listens for 5 individual chop motions and calculates a personalized threshold.
 *
 * Uses a peak-capture window so a single wrist swing records its true maximum
 * acceleration once rather than double-counting.
 */
class ChopCalibrator(
    context: Context,
    private val targetChops: Int = 5,
    private val onLiveMagnitude: (Float) -> Unit,
    private val onChopRecorded: (peaks: List<Float>) -> Unit,
    private val onCompleted: (peaks: List<Float>, recommendedThreshold: Float) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val linearSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val accelSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var gravityX = 0f
    private var gravityY = 0f
    private var gravityZ = 0f

    private val recordedPeaks = mutableListOf<Float>()
    private var trackingPeak = false
    private var currentPeak = 0f
    private var lastAboveFloorMs = 0L
    private var lastRecordedMs = 0L
    private var isRunning = false

    fun start() {
        if (isRunning) return
        recordedPeaks.clear()
        trackingPeak = false
        currentPeak = 0f
        lastAboveFloorMs = 0L
        lastRecordedMs = 0L

        val sensor = linearSensor ?: accelSensor ?: return
        isRunning = true
        ServiceState.setCalibrating(true)
        sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        if (!isRunning) return
        isRunning = false
        sensorManager.unregisterListener(this)
        ServiceState.setCalibrating(false)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!isRunning || event == null) return
        val nowMs = SystemClock.elapsedRealtime()

        val (lx, ly, lz) = when (event.sensor.type) {
            Sensor.TYPE_LINEAR_ACCELERATION -> Triple(event.values[0], event.values[1], event.values[2])
            Sensor.TYPE_ACCELEROMETER -> {
                val alpha = 0.8f
                gravityX = alpha * gravityX + (1f - alpha) * event.values[0]
                gravityY = alpha * gravityY + (1f - alpha) * event.values[1]
                gravityZ = alpha * gravityZ + (1f - alpha) * event.values[2]
                Triple(event.values[0] - gravityX, event.values[1] - gravityY, event.values[2] - gravityZ)
            }
            else -> return
        }

        // Same weighting formula as ChopDetector so calibrated thresholds match 1:1.
        val magnitude = sqrt(lx * lx * 1.15f + ly * ly * 0.18f + lz * lz * 0.35f)
        onLiveMagnitude(magnitude)

        if (nowMs - lastRecordedMs < MIN_GAP_AFTER_CHOP_MS) {
            return
        }

        if (magnitude >= CHOP_FLOOR_MPS2) {
            trackingPeak = true
            lastAboveFloorMs = nowMs
            if (magnitude > currentPeak) {
                currentPeak = magnitude
            }
        } else if (trackingPeak && nowMs - lastAboveFloorMs >= PEAK_SETTLE_MS) {
            // Peak finished — save this chop.
            recordedPeaks.add(currentPeak)
            val snapshot = recordedPeaks.toList()
            trackingPeak = false
            currentPeak = 0f
            lastRecordedMs = nowMs

            onChopRecorded(snapshot)

            if (snapshot.size >= targetChops) {
                val recommended = computeRecommendedThreshold(snapshot)
                stop()
                onCompleted(snapshot, recommended)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun computeRecommendedThreshold(peaks: List<Float>): Float {
        if (peaks.isEmpty()) return 14.3f
        val sorted = peaks.sorted()
        // Drop the single lowest/highest outlier if we have 5 samples, then average the middle 3.
        val core = if (sorted.size >= 5) sorted.subList(1, sorted.size - 1) else sorted
        val avgPeak = core.average().toFloat()
        // Set threshold at 72% of the user's typical chop peak so normal chops trigger reliably
        // while casual bumps don't.
        return (avgPeak * 0.72f).coerceIn(Preferences.MIN_THRESHOLD, Preferences.MAX_THRESHOLD)
    }

    companion object {
        private const val CHOP_FLOOR_MPS2 = 12f
        private const val PEAK_SETTLE_MS = 140L
        private const val MIN_GAP_AFTER_CHOP_MS = 280L
    }
}
