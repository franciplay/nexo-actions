package com.nexo.choptorch

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlin.math.abs

/**
 * Listens for 5 individual wrist twists around the phone's Y axis and calculates
 * a personalized gyroscope threshold (rad/s).
 */
class TwistCalibrator(
    context: Context,
    private val targetTwists: Int = 5,
    private val onLiveMagnitude: (Float) -> Unit,
    private val onTwistRecorded: (peaks: List<Float>) -> Unit,
    private val onCompleted: (peaks: List<Float>, recommendedThreshold: Float) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gyroSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    private val recordedPeaks = mutableListOf<Float>()
    private var trackingPeak = false
    private var currentPeak = 0f
    private var lastAboveFloorMs = 0L
    private var lastRecordedMs = 0L
    private var isRunning = false

    fun hasGyroscope(): Boolean = gyroSensor != null

    fun start() {
        if (isRunning) return
        val sensor = gyroSensor ?: return
        recordedPeaks.clear()
        trackingPeak = false
        currentPeak = 0f
        lastAboveFloorMs = 0L
        lastRecordedMs = 0L
        isRunning = true
        ServiceState.setTwistCalibrating(true)
        sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        if (!isRunning) return
        isRunning = false
        sensorManager.unregisterListener(this)
        ServiceState.setTwistCalibrating(false)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!isRunning || event == null || event.sensor.type != Sensor.TYPE_GYROSCOPE) return
        val nowMs = SystemClock.elapsedRealtime()
        val absY = abs(event.values[1])
        onLiveMagnitude(absY)

        if (nowMs - lastRecordedMs < MIN_GAP_AFTER_TWIST_MS) {
            return
        }

        if (absY >= TWIST_FLOOR_RAD_S) {
            trackingPeak = true
            lastAboveFloorMs = nowMs
            if (absY > currentPeak) {
                currentPeak = absY
            }
        } else if (trackingPeak && nowMs - lastAboveFloorMs >= PEAK_SETTLE_MS) {
            recordedPeaks.add(currentPeak)
            val snapshot = recordedPeaks.toList()
            trackingPeak = false
            currentPeak = 0f
            lastRecordedMs = nowMs

            onTwistRecorded(snapshot)

            if (snapshot.size >= targetTwists) {
                val recommended = computeRecommendedThreshold(snapshot)
                stop()
                onCompleted(snapshot, recommended)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun computeRecommendedThreshold(peaks: List<Float>): Float {
        if (peaks.isEmpty()) return 6.0f
        val sorted = peaks.sorted()
        val core = if (sorted.size >= 5) sorted.subList(1, sorted.size - 1) else sorted
        val avgPeak = core.average().toFloat()
        return (avgPeak * 0.72f).coerceIn(Preferences.MIN_TWIST_THRESHOLD, Preferences.MAX_TWIST_THRESHOLD)
    }

    companion object {
        private const val TWIST_FLOOR_RAD_S = 2.0f
        private const val PEAK_SETTLE_MS = 180L
        private const val MIN_GAP_AFTER_TWIST_MS = 350L
    }
}
