package com.nexo.choptorch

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
import android.net.TrafficStats
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock

/**
 * Lightweight foreground service that samples TrafficStats delta every 1–3s
 * (pausing automatically while the screen is off) and renders the live total
 * speed directly into the status bar notification icon.
 */
class SpeedMonitorService : Service() {

    private lateinit var prefs: Preferences
    private lateinit var notificationManager: NotificationManager
    private lateinit var powerManager: PowerManager

    private val handler = Handler(Looper.getMainLooper())
    private var lastRxBytes: Long = 0L
    private var lastTxBytes: Long = 0L
    private var lastSampleTimeMs: Long = 0L
    private var isScreenOn: Boolean = true
    private var isTicking: Boolean = false

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!isTicking || !isScreenOn) return
            sampleAndUpdate()
            handler.postDelayed(this, prefs.speedIntervalMs)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON -> {
                    isScreenOn = true
                    resetBaseline()
                    startTicking()
                }
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenOn = false
                    stopTicking()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Preferences(this)
        notificationManager = getSystemService(NotificationManager::class.java)
        powerManager = getSystemService(PowerManager::class.java)
        isScreenOn = powerManager.isInteractive

        createNotificationChannel()
        registerReceiver(
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            }
        )

        resetBaseline()
        startForegroundCompat(buildNotification(0L, 0L))
        ServiceState.setSpeedRunning(true)

        if (isScreenOn) {
            startTicking()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                prefs.speedEnabled = false
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_REFRESH -> {
                stopTicking()
                if (isScreenOn) startTicking()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stopTicking()
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: IllegalArgumentException) {
            // Already unregistered.
        }
        ServiceState.setSpeedRunning(false)
        ServiceState.setNetworkSpeed(0L, 0L)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startTicking() {
        if (isTicking) return
        isTicking = true
        handler.post(tickRunnable)
    }

    private fun stopTicking() {
        isTicking = false
        handler.removeCallbacks(tickRunnable)
    }

    private fun resetBaseline() {
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        lastRxBytes = if (rx >= 0L) rx else 0L
        lastTxBytes = if (tx >= 0L) tx else 0L
        lastSampleTimeMs = SystemClock.elapsedRealtime()
    }

    private fun sampleAndUpdate() {
        val nowMs = SystemClock.elapsedRealtime()
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()

        if (rx < 0L || tx < 0L) return

        val elapsedMs = (nowMs - lastSampleTimeMs).coerceAtLeast(1L)
        val deltaRx = (rx - lastRxBytes).coerceAtLeast(0L)
        val deltaTx = (tx - lastTxBytes).coerceAtLeast(0L)

        lastRxBytes = rx
        lastTxBytes = tx
        lastSampleTimeMs = nowMs

        val rxPerSec = (deltaRx * 1000L) / elapsedMs
        val txPerSec = (deltaTx * 1000L) / elapsedMs

        ServiceState.setNetworkSpeed(rxPerSec, txPerSec)
        notificationManager.notify(NOTIFICATION_ID, buildNotification(rxPerSec, txPerSec))
    }

    private fun buildNotification(rxPerSec: Long, txPerSec: Long): Notification {
        val total = rxPerSec + txPerSec
        val showBits = prefs.speedShowBits

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, SpeedMonitorService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val title = "Total: ${SpeedIconRenderer.formatInline(total, showBits)}"
        val detail = "▼ ${SpeedIconRenderer.formatInline(rxPerSec, showBits)}   ▲ ${SpeedIconRenderer.formatInline(txPerSec, showBits)}"

        val builder = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(detail)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(openAppIntent)
            .addAction(
                Notification.Action.Builder(null, "Stop", stopIntent).build()
            )

        if (prefs.speedBigIcon && Build.VERSION.SDK_INT >= 36) {
            val chipText = SpeedIconRenderer.formatShortChip(total, showBits)
            builder.setSmallIcon(R.drawable.ic_speed_arrows)
            builder.setShortCriticalText(chipText)
            builder.extras.putBoolean("android.requestPromotedOngoing", true)
        } else {
            builder.setSmallIcon(
                SpeedIconRenderer.createStatusBarIcon(total, showBits, prefs.speedBigIcon)
            )
        }

        return builder.build()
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

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.speed_notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.speed_notif_channel_desc)
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
        }
        notificationManager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "nexo_speed_monitor"
        private const val NOTIFICATION_ID = 2002

        const val ACTION_STOP = "com.nexo.choptorch.SPEED_STOP"
        const val ACTION_REFRESH = "com.nexo.choptorch.SPEED_REFRESH"

        fun start(context: Context) {
            context.startForegroundService(Intent(context, SpeedMonitorService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, SpeedMonitorService::class.java))
        }

        fun refresh(context: Context) {
            if (!ServiceState.speedRunning.value) return
            val intent = Intent(context, SpeedMonitorService::class.java).apply {
                action = ACTION_REFRESH
            }
            context.startService(intent)
        }
    }
}
