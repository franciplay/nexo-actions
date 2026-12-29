package com.nexo.choptorch

import android.content.Context
import android.content.SharedPreferences

class Preferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    /**
     * 0.0f = firm (requires harder chop), 1.0f = sensitive (easier chop).
     */
    var sensitivity: Float
        get() = prefs.getFloat(KEY_SENSITIVITY, 0.55f).coerceIn(0f, 1f)
        set(value) = prefs.edit().putFloat(KEY_SENSITIVITY, value.coerceIn(0f, 1f)).apply()

    var screenOffEnabled: Boolean
        get() = prefs.getBoolean(KEY_SCREEN_OFF, true)
        set(value) = prefs.edit().putBoolean(KEY_SCREEN_OFF, value).apply()

    var pocketGuardEnabled: Boolean
        get() = prefs.getBoolean(KEY_POCKET_GUARD, true)
        set(value) = prefs.edit().putBoolean(KEY_POCKET_GUARD, value).apply()

    var hapticEnabled: Boolean
        get() = prefs.getBoolean(KEY_HAPTIC, true)
        set(value) = prefs.edit().putBoolean(KEY_HAPTIC, value).apply()

    // Double-twist gesture to open Camera
    var twistEnabled: Boolean
        get() = prefs.getBoolean(KEY_TWIST_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_TWIST_ENABLED, value).apply()

    /**
     * 0.0f = firm (requires faster twist), 1.0f = gentle (easier twist).
     */
    var twistSensitivity: Float
        get() = prefs.getFloat(KEY_TWIST_SENSITIVITY, 0.50f).coerceIn(0f, 1f)
        set(value) = prefs.edit().putFloat(KEY_TWIST_SENSITIVITY, value.coerceIn(0f, 1f)).apply()

    var twistHapticEnabled: Boolean
        get() = prefs.getBoolean(KEY_TWIST_HAPTIC, true)
        set(value) = prefs.edit().putBoolean(KEY_TWIST_HAPTIC, value).apply()

    var twistPocketGuardEnabled: Boolean
        get() = prefs.getBoolean(KEY_TWIST_POCKET_GUARD, true)
        set(value) = prefs.edit().putBoolean(KEY_TWIST_POCKET_GUARD, value).apply()

    val anyGestureEnabled: Boolean
        get() = enabled || twistEnabled

    /**
     * Maps sensitivity [0..1] to linear acceleration threshold in m/s².
     * Firm (0.0) -> 85.0 m/s², Default (0.50) -> 47.5 m/s², Gentle (1.0) -> 10.0 m/s².
     */
    fun thresholdForSensitivity(value: Float = sensitivity): Float {
        return MAX_THRESHOLD - (value.coerceIn(0f, 1f) * (MAX_THRESHOLD - MIN_THRESHOLD))
    }

    fun sensitivityForThreshold(threshold: Float): Float {
        val clamped = threshold.coerceIn(MIN_THRESHOLD, MAX_THRESHOLD)
        return ((MAX_THRESHOLD - clamped) / (MAX_THRESHOLD - MIN_THRESHOLD)).coerceIn(0f, 1f)
    }

    /**
     * Maps twist sensitivity [0..1] to gyroscope Y-axis threshold in rad/s.
     * Firm (0.0) -> 10.0 rad/s, Default (0.50) -> 6.0 rad/s, Gentle (1.0) -> 2.0 rad/s.
     */
    fun twistThresholdForSensitivity(value: Float = twistSensitivity): Float {
        return MAX_TWIST_THRESHOLD - (value.coerceIn(0f, 1f) * (MAX_TWIST_THRESHOLD - MIN_TWIST_THRESHOLD))
    }

    fun twistSensitivityForThreshold(threshold: Float): Float {
        val clamped = threshold.coerceIn(MIN_TWIST_THRESHOLD, MAX_TWIST_THRESHOLD)
        return ((MAX_TWIST_THRESHOLD - clamped) / (MAX_TWIST_THRESHOLD - MIN_TWIST_THRESHOLD)).coerceIn(0f, 1f)
    }

    companion object {
        const val MIN_THRESHOLD = 10f
        const val MAX_THRESHOLD = 85f

        const val MIN_TWIST_THRESHOLD = 2.0f
        const val MAX_TWIST_THRESHOLD = 10.0f

        private const val PREFS_NAME = "choptorch_prefs"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_SENSITIVITY = "sensitivity"
        private const val KEY_SCREEN_OFF = "screen_off_enabled"
        private const val KEY_POCKET_GUARD = "pocket_guard_enabled"
        private const val KEY_HAPTIC = "haptic_enabled"
        private const val KEY_TWIST_ENABLED = "twist_enabled"
        private const val KEY_TWIST_SENSITIVITY = "twist_sensitivity"
        private const val KEY_TWIST_HAPTIC = "twist_haptic_enabled"
        private const val KEY_TWIST_POCKET_GUARD = "twist_pocket_guard_enabled"
    }
}
