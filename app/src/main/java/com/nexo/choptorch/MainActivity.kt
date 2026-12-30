package com.nexo.choptorch

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private lateinit var prefs: Preferences
    private lateinit var previewTorch: TorchController

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        // UI refreshes onResume.
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        prefs = Preferences(this)
        previewTorch = TorchController(this)
        previewTorch.register()

        setContent {
            val dark = isSystemInDarkTheme()
            val colorScheme = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dark -> dynamicDarkColorScheme(this)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamicLightColorScheme(this)
                dark -> darkColorScheme()
                else -> lightColorScheme()
            }

            MaterialTheme(colorScheme = colorScheme) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    NexoActionsScreen(
                        prefs = prefs,
                        torchController = previewTorch,
                        onRequestNotificationPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        previewTorch.unregister()
        super.onDestroy()
    }
}

@Composable
private fun NexoActionsScreen(
    prefs: Preferences,
    torchController: TorchController,
    onRequestNotificationPermission: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val isRunning by ServiceState.isRunning.collectAsState()
    val isTorchOn by ServiceState.isTorchOn.collectAsState()
    val lastMagnitude by ServiceState.lastChopMagnitude.collectAsState()
    val chopCount by ServiceState.chopCount.collectAsState()
    val isPocketCovered by ServiceState.isPocketCovered.collectAsState()

    var sensitivity by remember { mutableFloatStateOf(prefs.sensitivity) }
    var chopEnabled by remember { mutableStateOf(prefs.enabled) }
    var screenOffEnabled by remember { mutableStateOf(prefs.screenOffEnabled) }
    var pocketGuardEnabled by remember { mutableStateOf(prefs.pocketGuardEnabled) }
    var hapticEnabled by remember { mutableStateOf(prefs.hapticEnabled) }

    var twistEnabled by remember { mutableStateOf(prefs.twistEnabled) }
    var twistSensitivity by remember { mutableFloatStateOf(prefs.twistSensitivity) }
    var twistHapticEnabled by remember { mutableStateOf(prefs.twistHapticEnabled) }
    var twistPocketGuardEnabled by remember { mutableStateOf(prefs.twistPocketGuardEnabled) }
    val lastTwistMagnitude by ServiceState.lastTwistMagnitude.collectAsState()
    val twistCount by ServiceState.twistCount.collectAsState()

    var selectedTab by remember { mutableStateOf(0) } // 0 = Flashlight, 1 = Camera, 2 = Lock, 3 = Speed

    val speedRunning by ServiceState.speedRunning.collectAsState()
    val rxBytesPerSec by ServiceState.rxBytesPerSec.collectAsState()
    val txBytesPerSec by ServiceState.txBytesPerSec.collectAsState()
    var speedEnabled by remember { mutableStateOf(prefs.speedEnabled) }
    var speedIntervalMs by remember { mutableStateOf(prefs.speedIntervalMs) }
    var speedShowBits by remember { mutableStateOf(prefs.speedShowBits) }
    var speedBigIcon by remember { mutableStateOf(prefs.speedBigIcon) }

    var doubleTapLockEnabled by remember { mutableStateOf(prefs.doubleTapLockEnabled) }
    var doubleTapHomeEnabled by remember { mutableStateOf(prefs.doubleTapHomeEnabled) }
    var doubleTapLockScreenEnabled by remember { mutableStateOf(prefs.doubleTapLockScreenEnabled) }
    var doubleTapStatusBarEnabled by remember { mutableStateOf(prefs.doubleTapStatusBarEnabled) }
    var doubleTapHapticEnabled by remember { mutableStateOf(prefs.doubleTapHapticEnabled) }
    val accessibilityConnected by ServiceState.isAccessibilityConnected.collectAsState()
    var accessibilityEnabled by remember { mutableStateOf(isAccessibilityServiceEnabled(context)) }

    var batteryExempt by remember { mutableStateOf(isBatteryOptimizationIgnored(context)) }
    var notifGranted by remember { mutableStateOf(isNotificationPermissionGranted(context)) }
    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }

    // 5-chop calibration state
    var isCalibrating by remember { mutableStateOf(false) }
    var calibrationPeaks by remember { mutableStateOf<List<Float>>(emptyList()) }
    var calibrationLiveMag by remember { mutableFloatStateOf(0f) }
    var calibrationSummary by remember { mutableStateOf<String?>(null) }

    // 5-twist calibration state
    var isTwistCalibrating by remember { mutableStateOf(false) }
    var twistCalibrationPeaks by remember { mutableStateOf<List<Float>>(emptyList()) }
    var twistCalibrationLiveMag by remember { mutableFloatStateOf(0f) }
    var twistCalibrationSummary by remember { mutableStateOf<String?>(null) }

    val calibrator = remember(context) {
        ChopCalibrator(
            context = context,
            targetChops = 5,
            onLiveMagnitude = { mag ->
                calibrationLiveMag = mag
            },
            onChopRecorded = { peaks ->
                calibrationPeaks = peaks
                if (prefs.hapticEnabled && peaks.size < 5) {
                    torchController.playTickHaptic()
                }
            },
            onCompleted = { peaks, recommendedThreshold ->
                val newSensitivity = prefs.sensitivityForThreshold(recommendedThreshold)
                sensitivity = newSensitivity
                prefs.sensitivity = newSensitivity
                ChopService.refreshConfig(context)
                isCalibrating = false
                calibrationLiveMag = 0f

                val core = peaks.sorted().let { if (it.size >= 5) it.subList(1, it.size - 1) else it }
                val avgPeak = core.average().toFloat()
                calibrationSummary = "Calibrated! Typical chop ${String.format("%.1f", avgPeak)} m/s² → threshold ${String.format("%.1f", recommendedThreshold)} m/s² (${(newSensitivity * 100).roundToInt()}%)"
                if (prefs.hapticEnabled) {
                    torchController.playOnHaptic()
                }
            }
        )
    }

    val twistCalibrator = remember(context) {
        TwistCalibrator(
            context = context,
            targetTwists = 5,
            onLiveMagnitude = { mag ->
                twistCalibrationLiveMag = mag
            },
            onTwistRecorded = { peaks ->
                twistCalibrationPeaks = peaks
                if (prefs.twistHapticEnabled && peaks.size < 5) {
                    torchController.playTickHaptic()
                }
            },
            onCompleted = { peaks, recommendedThreshold ->
                val newSensitivity = prefs.twistSensitivityForThreshold(recommendedThreshold)
                twistSensitivity = newSensitivity
                prefs.twistSensitivity = newSensitivity
                ChopService.refreshConfig(context)
                isTwistCalibrating = false
                twistCalibrationLiveMag = 0f

                val core = peaks.sorted().let { if (it.size >= 5) it.subList(1, it.size - 1) else it }
                val avgPeak = core.average().toFloat()
                twistCalibrationSummary = "Calibrated! Typical twist ${String.format("%.1f", avgPeak)} rad/s → threshold ${String.format("%.1f", recommendedThreshold)} rad/s (${(newSensitivity * 100).roundToInt()}%)"
                if (prefs.twistHapticEnabled) {
                    torchController.playCameraHaptic()
                }
            }
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                batteryExempt = isBatteryOptimizationIgnored(context)
                notifGranted = isNotificationPermissionGranted(context)
                overlayGranted = Settings.canDrawOverlays(context)
                accessibilityEnabled = isAccessibilityServiceEnabled(context)
                chopEnabled = prefs.enabled
                twistEnabled = prefs.twistEnabled
                doubleTapLockEnabled = prefs.doubleTapLockEnabled
                speedEnabled = prefs.speedEnabled
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                if (isCalibrating) {
                    calibrator.stop()
                    isCalibrating = false
                    calibrationLiveMag = 0f
                }
                if (isTwistCalibrating) {
                    twistCalibrator.stop()
                    isTwistCalibrating = false
                    twistCalibrationLiveMag = 0f
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            calibrator.stop()
            twistCalibrator.stop()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val threshold = prefs.thresholdForSensitivity(sensitivity)
    val twistThreshold = prefs.twistThresholdForSensitivity(twistSensitivity)
    val heroContainerColor by animateColorAsState(
        targetValue = if (isTorchOn) {
            MaterialTheme.colorScheme.tertiaryContainer
        } else if (isRunning && chopEnabled) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "heroColor"
    )
    val cameraHeroColor by animateColorAsState(
        targetValue = if (isRunning && twistEnabled) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "cameraHeroColor"
    )
    val lockHeroColor by animateColorAsState(
        targetValue = if (doubleTapLockEnabled && (accessibilityConnected || accessibilityEnabled)) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "lockHeroColor"
    )

    fun syncServiceState() {
        if (prefs.anyGestureEnabled) {
            if (ServiceState.isRunning.value) {
                ChopService.refreshConfig(context)
            } else {
                ChopService.start(context)
            }
        } else {
            ChopService.stop(context)
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = {
                        Icon(
                            if (isTorchOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                            contentDescription = "Flashlight"
                        )
                    },
                    label = { Text("Flashlight") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Rounded.CameraAlt, contentDescription = "Camera") },
                    label = { Text("Camera") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Rounded.Lock, contentDescription = "Lock") },
                    label = { Text("Lock") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Rounded.Speed, contentDescription = "Speed") },
                    label = { Text("Speed") }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (selectedTab == 0) {
            Column {
                Text(
                    text = "Nexo Actions",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Double-chop flashlight gesture",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Hero status & master switch
            Card(
                colors = CardDefaults.cardColors(containerColor = heroContainerColor),
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isTorchOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                                contentDescription = null,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text(
                                    text = when {
                                        isTorchOn -> "Flashlight ON"
                                        isRunning && chopEnabled -> "Listening for chop-chop"
                                        else -> "Paused"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = when {
                                        isRunning && chopEnabled && pocketGuardEnabled && isPocketCovered -> "Pocket detected — guarded"
                                        isRunning && chopEnabled && screenOffEnabled -> "Active even when screen is off"
                                        isRunning && chopEnabled -> "Active when screen is on"
                                        else -> "Toggle on to start listening"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = chopEnabled,
                            onCheckedChange = { enable ->
                                chopEnabled = enable
                                prefs.enabled = enable
                                syncServiceState()
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = { torchController.toggle(playHaptic = hapticEnabled) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isTorchOn) Icons.Rounded.FlashlightOff else Icons.Rounded.FlashlightOn,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isTorchOn) "Turn Off" else "Turn On")
                        }
                    }
                }
            }

            // Permissions checklist (only emphasize missing ones)
            if (!batteryExempt || !notifGranted) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Warning, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Recommended permissions",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (!batteryExempt) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        Icons.Rounded.BatteryChargingFull,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Unrestricted battery",
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "Prevents Pixel from killing the service",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                FilledTonalButton(onClick = { requestIgnoreBatteryOptimizations(context) }) {
                                    Text("Allow")
                                }
                            }
                        }

                        if (!notifGranted) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        Icons.Rounded.Notifications,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Notifications",
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "Shows pause & toggle controls",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                FilledTonalButton(onClick = onRequestNotificationPermission) {
                                    Text("Allow")
                                }
                            }
                        }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Battery unrestricted & notifications ready",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Live Chop Meter & Sensitivity
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Chop Sensitivity",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${(sensitivity * 100).roundToInt()}%  (${threshold.roundToInt()} m/s²)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    ChopMeterBar(
                        magnitude = if (isCalibrating) calibrationLiveMag else lastMagnitude,
                        threshold = threshold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = when {
                                isCalibrating -> "Live chop: ${String.format("%.1f", calibrationLiveMag)} m/s²"
                                isRunning -> "Peak: ${String.format("%.1f", lastMagnitude)} m/s²"
                                else -> "Turn on flashlight gesture or calibrate below"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!isCalibrating && chopCount > 0) {
                            Text(
                                text = "Chops: $chopCount/2",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (isCalibrating) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Chop naturally 5 times (${calibrationPeaks.size}/5)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    for (i in 0 until 5) {
                                        val done = i < calibrationPeaks.size
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .background(
                                                    color = if (done) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                                    },
                                                    shape = CircleShape
                                                )
                                        )
                                    }
                                }
                                if (calibrationPeaks.isNotEmpty()) {
                                    Text(
                                        text = calibrationPeaks.joinToString(" · ") {
                                            String.format("%.1f", it)
                                        } + " m/s²",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        calibrator.stop()
                                        isCalibrating = false
                                        calibrationPeaks = emptyList()
                                        calibrationLiveMag = 0f
                                    }
                                ) {
                                    Text("Cancel")
                                }
                            }
                        }
                    } else {
                        FilledTonalButton(
                            onClick = {
                                calibrationPeaks = emptyList()
                                calibrationSummary = null
                                calibrationLiveMag = 0f
                                isCalibrating = true
                                calibrator.start()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Calibrate (5 chops)")
                        }

                        calibrationSummary?.let { summary ->
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Slider(
                        value = sensitivity,
                        onValueChange = {
                            sensitivity = it
                            prefs.sensitivity = it
                            calibrationSummary = null
                            ChopService.refreshConfig(context)
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Firm", style = MaterialTheme.typography.labelSmall)
                        Text("Gentle", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            // Flashlight Haptics Card
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Vibration, contentDescription = null)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Haptic feedback",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "ON: 2 short buzzes · OFF: 1 long buzz",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = hapticEnabled,
                            onCheckedChange = {
                                hapticEnabled = it
                                prefs.hapticEnabled = it
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { torchController.playOnHaptic() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Test ON (2×)")
                        }
                        OutlinedButton(
                            onClick = { torchController.playOffHaptic() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Test OFF (1×)")
                        }
                    }
                }
            }

            // Behavior Toggles
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ToggleRow(
                        title = "Screen-off detection",
                        subtitle = "Holds a lightweight wake lock when the screen is off so chop-chop works from standby",
                        checked = screenOffEnabled,
                        onCheckedChange = {
                            screenOffEnabled = it
                            prefs.screenOffEnabled = it
                            ChopService.refreshConfig(context)
                        }
                    )

                    ToggleRow(
                        title = "Pocket protection",
                        subtitle = "Ignores chops while the proximity sensor is covered",
                        checked = pocketGuardEnabled,
                        onCheckedChange = {
                            pocketGuardEnabled = it
                            prefs.pocketGuardEnabled = it
                            ChopService.refreshConfig(context)
                        }
                    )
                }
            }

            Text(
                text = "Made for Nexo · Zero ads · No Camera permission required",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 12.dp)
            )
            } else if (selectedTab == 1) {
                // ===== CAMERA TAB: Double-Twist Camera =====
                Column {
                    Text(
                        text = "Nexo Actions",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Double-twist wrist gesture to open Camera",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = cameraHeroColor),
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CameraAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column {
                                    Text(
                                        text = if (isRunning && twistEnabled) "Listening for twist" else "Paused",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = when {
                                            !twistCalibrator.hasGyroscope() -> "No gyroscope detected on device"
                                            isRunning && twistEnabled && twistPocketGuardEnabled && isPocketCovered -> "Pocket detected — guarded"
                                            isRunning && twistEnabled && screenOffEnabled -> "Active even when screen is off"
                                            isRunning && twistEnabled -> "Active when screen is on"
                                            else -> "Toggle on to enable twist-to-camera"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = twistEnabled,
                                enabled = twistCalibrator.hasGyroscope(),
                                onCheckedChange = { enable ->
                                    twistEnabled = enable
                                    prefs.twistEnabled = enable
                                    syncServiceState()
                                }
                            )
                        }

                        Button(
                            onClick = {
                                if (twistHapticEnabled) {
                                    torchController.playCameraHaptic()
                                }
                                openCameraFromUi(context)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Test Open Camera")
                        }
                    }
                }

                // Background camera launch permission (SYSTEM_ALERT_WINDOW)
                if (!overlayGranted) {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp)
                            ) {
                                Icon(Icons.Rounded.Layers, contentDescription = null)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Display over other apps",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "Required on Android to open Camera from the background",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            FilledTonalButton(onClick = { requestOverlayPermission(context) }) {
                                Text("Allow")
                            }
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Background camera launch allowed",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Twist Sensitivity & Live Gyro Meter
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Twist Sensitivity",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${(twistSensitivity * 100).roundToInt()}%  (${String.format("%.1f", twistThreshold)} rad/s)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        ChopMeterBar(
                            magnitude = if (isTwistCalibrating) twistCalibrationLiveMag else lastTwistMagnitude,
                            threshold = twistThreshold,
                            maxScale = 14f
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = when {
                                    isTwistCalibrating -> "Live twist: ${String.format("%.1f", twistCalibrationLiveMag)} rad/s"
                                    isRunning && twistEnabled -> "Gyro Y: ${String.format("%.1f", lastTwistMagnitude)} rad/s"
                                    else -> "Turn on twist gesture or calibrate below"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!isTwistCalibrating && twistCount > 0) {
                                Text(
                                    text = "Twists: $twistCount/3",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (isTwistCalibrating) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "Twist wrist naturally 5 times (${twistCalibrationPeaks.size}/5)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        for (i in 0 until 5) {
                                            val done = i < twistCalibrationPeaks.size
                                            Box(
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .background(
                                                        color = if (done) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.surfaceContainerHighest
                                                        },
                                                        shape = CircleShape
                                                    )
                                            )
                                        }
                                    }
                                    if (twistCalibrationPeaks.isNotEmpty()) {
                                        Text(
                                            text = twistCalibrationPeaks.joinToString(" · ") {
                                                String.format("%.1f", it)
                                            } + " rad/s",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            twistCalibrator.stop()
                                            isTwistCalibrating = false
                                            twistCalibrationPeaks = emptyList()
                                            twistCalibrationLiveMag = 0f
                                        }
                                    ) {
                                        Text("Cancel")
                                    }
                                }
                            }
                        } else {
                            FilledTonalButton(
                                onClick = {
                                    twistCalibrationPeaks = emptyList()
                                    twistCalibrationSummary = null
                                    twistCalibrationLiveMag = 0f
                                    isTwistCalibrating = true
                                    twistCalibrator.start()
                                },
                                enabled = twistCalibrator.hasGyroscope(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Calibrate (5 twists)")
                            }

                            twistCalibrationSummary?.let { summary ->
                                Text(
                                    text = summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        Slider(
                            value = twistSensitivity,
                            onValueChange = {
                                twistSensitivity = it
                                prefs.twistSensitivity = it
                                twistCalibrationSummary = null
                                ChopService.refreshConfig(context)
                            }
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Firm", style = MaterialTheme.typography.labelSmall)
                            Text("Gentle", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                // Camera Launch Haptic
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Vibration, contentDescription = null)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Launch haptic",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "1 short crisp buzz when Camera opens",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = twistHapticEnabled,
                                onCheckedChange = {
                                    twistHapticEnabled = it
                                    prefs.twistHapticEnabled = it
                                }
                            )
                        }

                        OutlinedButton(
                            onClick = { torchController.playCameraHaptic() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Test Camera Buzz")
                        }
                    }
                }

                // Camera behavior toggles
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        ToggleRow(
                            title = "Screen-off detection",
                            subtitle = "Shared with Flashlight — keeps listening in standby using a lightweight wake lock",
                            checked = screenOffEnabled,
                            onCheckedChange = {
                                screenOffEnabled = it
                                prefs.screenOffEnabled = it
                                ChopService.refreshConfig(context)
                            }
                        )

                        ToggleRow(
                            title = "Pocket protection",
                            subtitle = "Ignores twists while the proximity sensor is covered",
                            checked = twistPocketGuardEnabled,
                            onCheckedChange = {
                                twistPocketGuardEnabled = it
                                prefs.twistPocketGuardEnabled = it
                                ChopService.refreshConfig(context)
                            }
                        )
                    }
                }

                Text(
                    text = "Tip: turn your wrist like a doorknob back and forth twice",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 12.dp)
                )
            } else if (selectedTab == 2) {
                // ===== LOCK TAB: Double-Tap to Lock Screen =====
                val isA11yReady = accessibilityConnected || accessibilityEnabled

                Column {
                    Text(
                        text = "Nexo Actions",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Double-tap to lock (keeps fingerprint unlock working)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = lockHeroColor),
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column {
                                    Text(
                                        text = when {
                                            doubleTapLockEnabled && isA11yReady -> "Double-tap ready"
                                            doubleTapLockEnabled && !isA11yReady -> "Enable Accessibility"
                                            else -> "Paused"
                                        },
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Uses GLOBAL_ACTION_LOCK_SCREEN — no PIN forced",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = doubleTapLockEnabled,
                                onCheckedChange = { enable ->
                                    doubleTapLockEnabled = enable
                                    prefs.doubleTapLockEnabled = enable
                                    ScreenLockAccessibilityService.refreshConfig()
                                }
                            )
                        }

                        Button(
                            onClick = {
                                if (!ScreenLockAccessibilityService.lockScreenNow()) {
                                    openAccessibilitySettings(context)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isA11yReady) "Test Lock Screen" else "Open Accessibility Settings")
                        }
                    }
                }

                if (!isA11yReady) {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp)
                            ) {
                                Icon(Icons.Rounded.Warning, contentDescription = null)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Accessibility Service",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "Enable \"Nexo Actions Screen Lock\" to lock without breaking fingerprint",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            FilledTonalButton(onClick = { openAccessibilitySettings(context) }) {
                                Text("Enable")
                            }
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Accessibility service active — fingerprint preserved",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        ToggleRow(
                            title = "Home screen blank space",
                            subtitle = "Double-tap an empty spot on your home screen",
                            checked = doubleTapHomeEnabled,
                            onCheckedChange = {
                                doubleTapHomeEnabled = it
                                prefs.doubleTapHomeEnabled = it
                            }
                        )

                        ToggleRow(
                            title = "Lock screen blank space",
                            subtitle = "Double-tap an empty spot on your lock screen",
                            checked = doubleTapLockScreenEnabled,
                            onCheckedChange = {
                                doubleTapLockScreenEnabled = it
                                prefs.doubleTapLockScreenEnabled = it
                            }
                        )

                        ToggleRow(
                            title = "Status bar double-tap strip",
                            subtitle = "Invisible strip along the top edge (reliable on Pixel Launcher; swipe down still opens notifications)",
                            checked = doubleTapStatusBarEnabled,
                            onCheckedChange = {
                                doubleTapStatusBarEnabled = it
                                prefs.doubleTapStatusBarEnabled = it
                                ScreenLockAccessibilityService.refreshConfig()
                            }
                        )

                        ToggleRow(
                            title = "Haptic feedback",
                            subtitle = "Subtle buzz when locking the screen",
                            checked = doubleTapHapticEnabled,
                            onCheckedChange = {
                                doubleTapHapticEnabled = it
                                prefs.doubleTapHapticEnabled = it
                            }
                        )
                    }
                }

                Text(
                    text = "Tip: swipe down on the top strip anytime to pull notifications",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 12.dp)
                )
            } else {
                // ===== SPEED TAB: Real-Time Status Bar Network Speed =====
                val totalBytes = rxBytesPerSec + txBytesPerSec
                val speedHeroColor by animateColorAsState(
                    targetValue = if (speedRunning) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    label = "speedHeroColor"
                )

                Column {
                    Text(
                        text = "Nexo Actions",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Lightweight real-time status bar speed meter",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = speedHeroColor),
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = null,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column {
                                    Text(
                                        text = if (speedRunning) {
                                            SpeedIconRenderer.formatInline(totalBytes, speedShowBits)
                                        } else {
                                            "Paused"
                                        },
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (speedRunning) {
                                            "Showing live speed in status bar"
                                        } else {
                                            "Toggle on to start monitoring"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = speedEnabled,
                                onCheckedChange = { enable ->
                                    speedEnabled = enable
                                    prefs.speedEnabled = enable
                                    if (enable) {
                                        SpeedMonitorService.start(context)
                                    } else {
                                        SpeedMonitorService.stop(context)
                                    }
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Download",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "▼ ${SpeedIconRenderer.formatInline(rxBytesPerSec, speedShowBits)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Upload",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "▲ ${SpeedIconRenderer.formatInline(txBytesPerSec, speedShowBits)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Update interval",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                listOf(1000L to "1s", 2000L to "2s", 3000L to "3s").forEach { (ms, label) ->
                                    val selected = speedIntervalMs == ms
                                    if (selected) {
                                        Button(
                                            onClick = { },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(label)
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = {
                                                speedIntervalMs = ms
                                                prefs.speedIntervalMs = ms
                                                SpeedMonitorService.refresh(context)
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(label)
                                        }
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Icon size",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                listOf(false to "Small", true to "Big").forEach { (isBig, label) ->
                                    val selected = speedBigIcon == isBig
                                    if (selected) {
                                        Button(
                                            onClick = { },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(label)
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = {
                                                speedBigIcon = isBig
                                                prefs.speedBigIcon = isBig
                                                SpeedMonitorService.refresh(context)
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(label)
                                        }
                                    }
                                }
                            }
                        }

                        ToggleRow(
                            title = "Show in bits (Kbps / Mbps)",
                            subtitle = "Off = bytes per second (KB/s / MB/s)",
                            checked = speedShowBits,
                            onCheckedChange = {
                                speedShowBits = it
                                prefs.speedShowBits = it
                                SpeedMonitorService.refresh(context)
                            }
                        )
                    }
                }

                Text(
                    text = "Uses TrafficStats · Auto-pauses when screen is off · Zero extra permissions",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ChopMeterBar(
    magnitude: Float,
    threshold: Float,
    maxScale: Float = 100f
) {
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val activeColor = if (magnitude >= threshold) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.primary
    }
    val markerColor = MaterialTheme.colorScheme.error

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(18.dp)
    ) {
        val w = size.width
        val h = size.height
        val radius = CornerRadius(h / 2f, h / 2f)

        drawRoundRect(color = trackColor, size = size, cornerRadius = radius)

        val fillFraction = (magnitude / maxScale).coerceIn(0f, 1f)
        if (fillFraction > 0.01f) {
            drawRoundRect(
                color = activeColor,
                size = Size(w * fillFraction, h),
                cornerRadius = radius
            )
        }

        val markerX = w * (threshold / maxScale).coerceIn(0.02f, 0.98f)
        drawLine(
            color = markerColor,
            start = Offset(markerX, 0f),
            end = Offset(markerX, h),
            strokeWidth = 4.dp.toPx()
        )
    }
}

private fun isBatteryOptimizationIgnored(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

@SuppressLint("BatteryLife")
private fun requestIgnoreBatteryOptimizations(context: Context) {
    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
        data = Uri.parse("package:${context.packageName}")
    }
    context.startActivity(intent)
}

private fun requestOverlayPermission(context: Context) {
    val intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}")
    )
    context.startActivity(intent)
}

private fun isAccessibilityServiceEnabled(context: Context): Boolean {
    val expected = "${context.packageName}/${ScreenLockAccessibilityService::class.java.name}"
    val enabled = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ) ?: return false
    return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
}

private fun openAccessibilitySettings(context: Context) {
    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}

private fun openCameraFromUi(context: Context) {
    val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        // Ignore if no camera app is installed.
    }
}

private fun isNotificationPermissionGranted(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}
