package com.nexo.choptorch

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager

/**
 * Translucent trampoline activity that wakes the screen and opens the default
 * camera app directly over the lock screen (avoiding ResolverActivity conflicts
 * when other apps like Tasker also register STILL_IMAGE_CAMERA_SECURE).
 */
class CameraLaunchActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val isLocked = keyguardManager.isKeyguardLocked
        val defaultCameraPkg = resolveDefaultCameraPackage(this)

        val action = if (isLocked) {
            MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE
        } else {
            MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA
        }

        val cameraIntent = Intent(action).apply {
            if (defaultCameraPkg != null) {
                setPackage(defaultCameraPkg)
            }
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }

        try {
            startActivity(cameraIntent)
        } catch (_: Exception) {
            try {
                val fallback = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                    if (defaultCameraPkg != null) {
                        setPackage(defaultCameraPkg)
                    }
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                startActivity(fallback)
            } catch (_: Exception) {
                // No camera app available.
            }
        }

        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        fun resolveDefaultCameraPackage(context: Context): String? {
            val pm = context.packageManager
            val normal = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            val resolved = pm.resolveActivity(normal, 0)?.activityInfo?.packageName
            if (resolved != null && resolved != "android") {
                return resolved
            }
            val secureMatches = pm.queryIntentActivities(
                Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE),
                0
            )
            return secureMatches
                .mapNotNull { it.activityInfo?.packageName }
                .firstOrNull { !it.contains("tasker", ignoreCase = true) }
        }
    }
}
