package com.nexo.choptorch

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * AccessibilityService that locks the screen using GLOBAL_ACTION_LOCK_SCREEN
 * (API 28+), which keeps fingerprint and face unlock working normally — unlike
 * the legacy DevicePolicyManager.lockNow() admin API.
 *
 * Supports:
 * 1. Double-tap on blank Home Screen or Lock Screen space (via TYPE_VIEW_CLICKED).
 * 2. Optional invisible Status Bar double-tap strip (TYPE_ACCESSIBILITY_OVERLAY)
 *    that also forwards downward swipes to GLOBAL_ACTION_NOTIFICATIONS.
 */
class ScreenLockAccessibilityService : AccessibilityService() {

    private lateinit var prefs: Preferences
    private lateinit var keyguardManager: KeyguardManager
    private lateinit var windowManager: WindowManager
    private lateinit var vibrator: Vibrator

    private var launcherPackage: String? = null
    private var lastBlankTapMs: Long = 0L
    private var lastLockTimeMs: Long = 0L
    private var statusBarOverlay: View? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        prefs = Preferences(this)
        keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        launcherPackage = resolveDefaultLauncherPackage()
        ServiceState.setAccessibilityConnected(true)
        syncOverlay()
    }

    override fun onDestroy() {
        removeStatusBarOverlay()
        if (instance === this) {
            instance = null
        }
        ServiceState.setAccessibilityConnected(false)
        super.onDestroy()
    }

    override fun onInterrupt() = Unit

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        if (!prefs.doubleTapLockEnabled) return

        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                // Keep overlay synced in case preferences changed.
                syncOverlay()
                val pkg = event.packageName?.toString()
                if (pkg != null && pkg != launcherPackage && pkg != SYSTEM_UI_PACKAGE) {
                    lastBlankTapMs = 0L
                }
            }
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                handleViewClicked(event)
            }
        }
    }

    private fun handleViewClicked(event: AccessibilityEvent) {
        val isLocked = keyguardManager.isKeyguardLocked
        val pkg = event.packageName?.toString() ?: return

        val onAllowedScreen = when {
            isLocked && prefs.doubleTapLockScreenEnabled && pkg == SYSTEM_UI_PACKAGE -> true
            !isLocked && prefs.doubleTapHomeEnabled && pkg == launcherPackage -> true
            else -> false
        }
        if (!onAllowedScreen) {
            lastBlankTapMs = 0L
            return
        }

        if (!isBlankEvent(event)) {
            lastBlankTapMs = 0L
            return
        }

        val now = SystemClock.elapsedRealtime()
        if (now - lastBlankTapMs in MIN_DOUBLE_TAP_MS..MAX_DOUBLE_TAP_MS) {
            lastBlankTapMs = 0L
            triggerLock()
        } else {
            lastBlankTapMs = now
        }
    }

    private fun isBlankEvent(event: AccessibilityEvent): Boolean {
        if (event.text.any { !it.isNullOrBlank() }) return false
        if (!event.contentDescription.isNullOrBlank()) return false

        val source: AccessibilityNodeInfo = (try {
            event.source
        } catch (_: Exception) {
            null
        }) ?: return true // Event with no node text/description from launcher/keyguard root.

        return try {
            val hasLabel = !source.text.isNullOrBlank() || !source.contentDescription.isNullOrBlank()
            if (hasLabel) {
                false
            } else {
                val cls = source.className?.toString().orEmpty()
                BLANK_CONTAINER_KEYWORDS.any { cls.contains(it, ignoreCase = true) } ||
                    (!source.isEditable && !source.isCheckable && source.childCount > 0)
            }
        } finally {
            @Suppress("DEPRECATION")
            source.recycle()
        }
    }

    fun triggerLock() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastLockTimeMs < LOCK_COOLDOWN_MS) return
        lastLockTimeMs = now

        if (prefs.doubleTapHapticEnabled && vibrator.hasVibrator()) {
            vibrator.vibrate(VibrationEffect.createOneShot(35L, 180))
        }
        performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
    }

    fun syncOverlay() {
        val wantOverlay = prefs.doubleTapLockEnabled && prefs.doubleTapStatusBarEnabled
        if (wantOverlay && statusBarOverlay == null) {
            addStatusBarOverlay()
        } else if (!wantOverlay && statusBarOverlay != null) {
            removeStatusBarOverlay()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addStatusBarOverlay() {
        val density = resources.displayMetrics.density
        val statusBarResId = resources.getIdentifier("status_bar_height", "dimen", "android")
        val statusBarHeight = if (statusBarResId > 0) {
            resources.getDimensionPixelSize(statusBarResId)
        } else {
            (32 * density).toInt()
        }

        var shadeTriggeredForGesture = false
        val detector = GestureDetector(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent): Boolean {
                    shadeTriggeredForGesture = false
                    return true
                }

                override fun onDoubleTap(e: MotionEvent): Boolean {
                    val isLocked = keyguardManager.isKeyguardLocked
                    if ((isLocked && prefs.doubleTapLockScreenEnabled) ||
                        (!isLocked && prefs.doubleTapHomeEnabled) ||
                        prefs.doubleTapStatusBarEnabled
                    ) {
                        triggerLock()
                        return true
                    }
                    return false
                }

                override fun onScroll(
                    e1: MotionEvent?,
                    e2: MotionEvent,
                    distanceX: Float,
                    distanceY: Float
                ): Boolean {
                    val dy = e2.rawY - (e1?.rawY ?: e2.rawY)
                    if (!shadeTriggeredForGesture && dy > 28 * density) {
                        shadeTriggeredForGesture = true
                        performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
                        return true
                    }
                    return false
                }

                override fun onFling(
                    e1: MotionEvent?,
                    e2: MotionEvent,
                    velocityX: Float,
                    velocityY: Float
                ): Boolean {
                    val dy = e2.rawY - (e1?.rawY ?: e2.rawY)
                    if (!shadeTriggeredForGesture && dy > 20 * density && velocityY > 120) {
                        shadeTriggeredForGesture = true
                        performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
                        return true
                    }
                    return false
                }
            }
        )

        val view = View(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setOnTouchListener { _, event ->
                detector.onTouchEvent(event)
                true
            }
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            statusBarHeight,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        try {
            windowManager.addView(view, params)
            statusBarOverlay = view
        } catch (_: Exception) {
            statusBarOverlay = null
        }
    }

    private fun removeStatusBarOverlay() {
        statusBarOverlay?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
                // Already removed.
            }
            statusBarOverlay = null
        }
    }

    private fun resolveDefaultLauncherPackage(): String? {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val pkg = packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
        return if (pkg == "android") null else pkg
    }

    companion object {
        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
        private const val MIN_DOUBLE_TAP_MS = 60L
        private const val MAX_DOUBLE_TAP_MS = 450L
        private const val LOCK_COOLDOWN_MS = 700L

        private val BLANK_CONTAINER_KEYWORDS = listOf(
            "Workspace",
            "CellLayout",
            "Launcher",
            "FrameLayout",
            "LinearLayout",
            "RelativeLayout",
            "ConstraintLayout",
            "CoordinatorLayout",
            "ViewGroup",
            "Keyguard",
            "NotificationShade",
            "StatusBar",
            "Scrim"
        )

        @Volatile
        private var instance: ScreenLockAccessibilityService? = null

        fun refreshConfig() {
            instance?.syncOverlay()
        }

        fun lockScreenNow(): Boolean {
            val svc = instance ?: return false
            svc.triggerLock()
            return true
        }
    }
}
