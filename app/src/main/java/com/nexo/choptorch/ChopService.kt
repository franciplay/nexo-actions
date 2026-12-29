package com.nexo.choptorch

import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.provider.MediaStore
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat

class ChopService : Service(), SensorEventListener {

    private lateinit var prefs: Preferences
    private lateinit var sensorManager: SensorManager
    private lateinit var powerManager: PowerManager
    private lateinit var torchController: TorchController
    private lateinit var detector: ChopDetector
    private lateinit var twistDetector: TwistDetector

    private var motionSensor: Sensor? = null
    private var gyroSensor: Sensor? = null
    private var usingLinearAccel: Boolean = false
    private var proximitySensor: Sensor? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private var isScreenOn: Boolean = true
    private var isPocketCovered: Boolean = false
    private var accelRegistered: Boolean = false
    private var gyroRegistered: Boolean = false
    private var proxRegistered: Boolean = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON -> {
                    isScreenOn = true
                    updateSensorRegistration()
                    updateWakeLock()
                }
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenOn = false
                    updateSensorRegistration()
                    updateWakeLock()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Preferences(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        isScreenOn = powerManager.isInteractive

        torchController = TorchController(this)
        torchController.register()

        detector = ChopDetector(
            threshold = prefs.thresholdForSensitivity(),
            onDoubleChop = { onDoubleChopDetected() },
            onMagnitude = { mag -> ServiceState.setLastChopMagnitude(mag) },
            onChopProgress = { count -> ServiceState.setChopCount(count) }
        )

        twistDetector = TwistDetector(
            threshold = prefs.twistThresholdForSensitivity(),
            onDoubleTwist = { onDoubleTwistDetected() },
            onMagnitude = { mag -> ServiceState.setLastTwistMagnitude(mag) },
            onTwistProgress = { count -> ServiceState.setTwistCount(count) }
        )

        val linear = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        if (linear != null) {
            motionSensor = linear
            usingLinearAccel = true
        } else {
            motionSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            usingLinearAccel = false
        }
        gyroSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        proximitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)

        createNotificationChannel()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        registerReceiver(screenReceiver, filter)

        startForegroundCompat(buildNotification())
        ServiceState.setRunning(true)
        updateSensorRegistration()
        updateWakeLock()
        requestTileRefresh()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                prefs.enabled = false
                prefs.twistEnabled = false
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_TORCH -> {
                torchController.toggle(playHaptic = prefs.hapticEnabled)
                refreshNotification()
            }
            ACTION_REFRESH_CONFIG -> {
                if (!prefs.anyGestureEnabled) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                detector.setThreshold(prefs.thresholdForSensitivity())
                twistDetector.setThreshold(prefs.twistThresholdForSensitivity())
                updateSensorRegistration()
                updateWakeLock()
                refreshNotification()
            }
            else -> {
                detector.setThreshold(prefs.thresholdForSensitivity())
                twistDetector.setThreshold(prefs.twistThresholdForSensitivity())
                updateSensorRegistration()
                updateWakeLock()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterSensors()
        releaseWakeLock()
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: IllegalArgumentException) {
            // Already unregistered.
        }
        torchController.unregister()
        ServiceState.setRunning(false)
        ServiceState.setChopCount(0)
        ServiceState.setLastChopMagnitude(0f)
        ServiceState.setTwistCount(0)
        ServiceState.setLastTwistMagnitude(0f)
        requestTileRefresh()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        when (event.sensor.type) {
            Sensor.TYPE_PROXIMITY -> {
                val maxRange = event.sensor.maximumRange
                isPocketCovered = event.values[0] < maxRange
                ServiceState.setPocketCovered(isPocketCovered)
            }
            Sensor.TYPE_LINEAR_ACCELERATION -> {
                detector.onLinearAcceleration(
                    event.values[0],
                    event.values[1],
                    event.values[2],
                    SystemClock.elapsedRealtime()
                )
            }
            Sensor.TYPE_ACCELEROMETER -> {
                detector.onRawAccelerometer(
                    event.values[0],
                    event.values[1],
                    event.values[2],
                    SystemClock.elapsedRealtime()
                )
            }
            Sensor.TYPE_GYROSCOPE -> {
                twistDetector.onGyroscope(
                    event.values[0],
                    event.values[1],
                    event.values[2],
                    SystemClock.elapsedRealtime()
                )
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun onDoubleChopDetected() {
        if (!prefs.enabled || ServiceState.isCalibrating.value) {
            return
        }
        if (prefs.pocketGuardEnabled && isPocketCovered) {
            return
        }
        torchController.toggle(playHaptic = prefs.hapticEnabled)
        refreshNotification()
    }

    private fun onDoubleTwistDetected() {
        if (!prefs.twistEnabled || ServiceState.isTwistCalibrating.value) {
            return
        }
        if (prefs.twistPocketGuardEnabled && isPocketCovered) {
            return
        }
        if (prefs.twistHapticEnabled) {
            torchController.playCameraHaptic()
        }
        openCamera()
    }

    private fun openCamera() {
        // 1. Briefly turn the screen on if it is asleep.
        @Suppress("DEPRECATION")
        val screenWakeLock = powerManager.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                PowerManager.ACQUIRE_CAUSES_WAKEUP or
                PowerManager.ON_AFTER_RELEASE,
            "NexoActions::CameraWake"
        )
        try {
            screenWakeLock.acquire(3000L)
        } catch (_: Exception) {
            // Best effort.
        }

        // 2. Launch through a showWhenLocked/turnScreenOn trampoline activity so
        //    Android allows the secure camera over the lock screen and screen-off state.
        val launcherIntent = Intent(this, CameraLaunchActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val options = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                startActivity(launcherIntent, options.toBundle())
            } else {
                startActivity(launcherIntent)
            }
        } catch (_: Exception) {
            // Fallback directly to the camera intent via PendingIntent.
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            val action = if (keyguardManager.isKeyguardLocked) {
                MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE
            } else {
                MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA
            }
            try {
                val cameraIntent = Intent(action).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                startActivity(cameraIntent)
            } catch (_: Exception) {
                // No camera handler available.
            }
        }
    }

    private fun updateSensorRegistration() {
        val allowNow = isScreenOn || prefs.screenOffEnabled
        val wantAccel = allowNow && prefs.enabled
        val wantGyro = allowNow && prefs.twistEnabled
        val wantProx = allowNow && (
            (prefs.enabled && prefs.pocketGuardEnabled) ||
                (prefs.twistEnabled && prefs.twistPocketGuardEnabled)
            )

        if (wantAccel && !accelRegistered) {
            motionSensor?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
                accelRegistered = true
            }
        } else if (!wantAccel && accelRegistered) {
            motionSensor?.let { sensorManager.unregisterListener(this, it) }
            accelRegistered = false
            detector.reset()
            ServiceState.setLastChopMagnitude(0f)
        }

        if (wantGyro && !gyroRegistered) {
            gyroSensor?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
                gyroRegistered = true
            }
        } else if (!wantGyro && gyroRegistered) {
            gyroSensor?.let { sensorManager.unregisterListener(this, it) }
            gyroRegistered = false
            twistDetector.reset()
            ServiceState.setLastTwistMagnitude(0f)
        }

        if (wantProx && !proxRegistered) {
            proximitySensor?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
                proxRegistered = true
            }
        } else if (!wantProx && proxRegistered) {
            proximitySensor?.let { sensorManager.unregisterListener(this, it) }
            proxRegistered = false
            isPocketCovered = false
            ServiceState.setPocketCovered(false)
        }
    }

    private fun unregisterSensors() {
        if (accelRegistered || gyroRegistered || proxRegistered) {
            sensorManager.unregisterListener(this)
            accelRegistered = false
            gyroRegistered = false
            proxRegistered = false
            detector.reset()
            twistDetector.reset()
        }
    }

    private fun updateWakeLock() {
        val needsWakeLock = !isScreenOn && prefs.screenOffEnabled && prefs.anyGestureEnabled
        if (needsWakeLock) {
            if (wakeLock == null) {
                wakeLock = powerManager.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "NexoActions::SensorWakeLock"
                ).apply { setReferenceCounted(false) }
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire()
            }
        } else {
            releaseWakeLock()
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let {
            if (it.isHeld) {
                try {
                    it.release()
                } catch (_: RuntimeException) {
                    // Already released.
                }
            }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun refreshNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val toggleTorchIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ChopService::class.java).apply { action = ACTION_TOGGLE_TORCH },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, ChopService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val torchLabel = if (torchController.isTorchOn) "Turn Off" else "Turn On"
        val statusText = when {
            prefs.enabled && prefs.twistEnabled -> "Chop (flashlight) · Twist (camera)"
            prefs.twistEnabled -> "Twist twice to open camera"
            prefs.screenOffEnabled -> "Chop twice anytime (screen-off active)"
            else -> "Chop twice when screen is on"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_flashlight)
            .setContentTitle("Nexo Actions active")
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppIntent)
            .addAction(0, torchLabel, toggleTorchIntent)
            .addAction(0, "Pause", stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notif_channel_desc)
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun requestTileRefresh() {
        try {
            TileService.requestListeningState(
                this,
                android.content.ComponentName(this, ChopTileService::class.java)
            )
        } catch (_: Exception) {
            // Safe to ignore if tile isn't added.
        }
    }

    companion object {
        private const val CHANNEL_ID = "choptorch_service"
        private const val NOTIFICATION_ID = 1001

        const val ACTION_STOP = "com.nexo.choptorch.STOP"
        const val ACTION_TOGGLE_TORCH = "com.nexo.choptorch.TOGGLE_TORCH"
        const val ACTION_REFRESH_CONFIG = "com.nexo.choptorch.REFRESH_CONFIG"

        fun start(context: Context) {
            val intent = Intent(context, ChopService::class.java)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ChopService::class.java))
        }

        fun refreshConfig(context: Context) {
            if (!ServiceState.isRunning.value) return
            val intent = Intent(context, ChopService::class.java).apply {
                action = ACTION_REFRESH_CONFIG
            }
            context.startService(intent)
        }
    }
}
