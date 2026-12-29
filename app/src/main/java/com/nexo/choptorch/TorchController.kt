package com.nexo.choptorch

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class TorchController(context: Context) {
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        manager.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val cameraId: String? = findBackFlashCameraId()

    @Volatile
    var isTorchOn: Boolean = false
        private set

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(camId: String, enabled: Boolean) {
            if (camId == cameraId) {
                isTorchOn = enabled
                ServiceState.setTorchOn(enabled)
            }
        }
    }

    fun register() {
        cameraManager.registerTorchCallback(torchCallback, mainHandler)
    }

    fun unregister() {
        try {
            cameraManager.unregisterTorchCallback(torchCallback)
        } catch (_: IllegalArgumentException) {
            // Already unregistered.
        }
    }

    fun toggle(playHaptic: Boolean): Boolean {
        val newState = !isTorchOn
        setTorch(newState, playHaptic)
        return newState
    }

    fun setTorch(enabled: Boolean, playHaptic: Boolean) {
        val id = cameraId ?: return
        try {
            cameraManager.setTorchMode(id, enabled)
            isTorchOn = enabled
            ServiceState.setTorchOn(enabled)
            if (playHaptic) {
                if (enabled) playOnHaptic() else playOffHaptic()
            }
        } catch (_: Exception) {
            // Camera may be temporarily unavailable (e.g., in use by camera app).
        }
    }

    /**
     * Flashlight ON feedback: 2 short crisp vibrations.
     */
    fun playOnHaptic() {
        if (!vibrator.hasVibrator()) return
        val timings = longArrayOf(0L, 65L, 75L, 65L)
        val amplitudes = intArrayOf(0, 235, 0, 235)
        vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
    }

    /**
     * Flashlight OFF feedback: 1 long vibration.
     */
    fun playOffHaptic() {
        if (!vibrator.hasVibrator()) return
        vibrator.vibrate(VibrationEffect.createOneShot(260L, 235))
    }

    /**
     * Light single tick used when recording each calibration chop.
     */
    fun playTickHaptic() {
        if (!vibrator.hasVibrator()) return
        vibrator.vibrate(VibrationEffect.createOneShot(30L, 160))
    }

    /**
     * Camera launch feedback: 1 short crisp pulse.
     */
    fun playCameraHaptic() {
        if (!vibrator.hasVibrator()) return
        vibrator.vibrate(VibrationEffect.createOneShot(110L, 235))
    }

    private fun findBackFlashCameraId(): String? {
        return try {
            cameraManager.cameraIdList.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val isBack = chars.get(CameraCharacteristics.LENS_FACING) ==
                    CameraCharacteristics.LENS_FACING_BACK
                hasFlash && isBack
            } ?: cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (_: Exception) {
            null
        }
    }
}
