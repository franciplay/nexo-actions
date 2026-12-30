# Nexo Actions

Lightweight, ad-free Android app that brings **double-chop flashlight** and **double-twist camera** motion gestures to any Android phone with an accelerometer and gyroscope.

Built with **Kotlin**, **Jetpack Compose**, and **Material You** (~1.7 MB release APK).

## Features

### Flashlight (Double-Chop)
- **Two quick lateral chops** toggle the flashlight without needing the `CAMERA` permission (`CameraManager.setTorchMode`).
- **Distinct haptic feedback**: 2 short vibrations when turning **ON**, 1 long vibration when turning **OFF** (with preview buttons).
- **5-chop calibration**: perform 5 natural chops and Nexo Actions sets the threshold (`10–85 m/s²`) automatically based on your typical swing.
- **Live acceleration meter** + sensitivity slider.

### Camera (Double-Twist)
- **Two quick wrist twists** (like turning a doorknob back and forth) launch the default camera app with a single crisp haptic pulse.
- Works from the **unlocked screen**, **lock screen**, and **screen-off** standby (uses a translucent `showWhenLocked` / `turnScreenOn` trampoline activity and avoids `ResolverActivity` conflicts with other apps).
- **5-twist calibration** + live gyroscope meter (`2.0–10.0 rad/s`).

### Screen Lock (Double-Tap)
- Locks the screen via `AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN` (API 28+), keeping **fingerprint & face unlock working** normally.
- Supports **home screen** / **lock screen** blank-space taps and an invisible **status bar double-tap strip** (swiping down still opens notifications).

### Network Speed (Status Bar)
- Real-time download/upload/total speed meter using `TrafficStats` (zero extra permissions, auto-pauses when screen is off).
- **Small** compact two-line bitmap icon or **Big** mode: native Android 16/17 **Live Update pill** (`setShortCriticalText`), with a high-contrast rounded **Big badge** fallback on Android 10–15.
- Configurable **1s / 2s / 3s** update interval and **Bytes (KB/s)** vs **Bits (Kbps)** units.

### Background & Controls
- **Screen-off detection** toggle (uses a lightweight partial wake lock when standby listening is enabled).
- **Pocket protection** via proximity sensor to ignore accidental triggers.
- **Quick Settings tile** to pause/resume listening from the notification shade.
- **Auto-start on boot** if any gesture is enabled.
- Zero ads, zero analytics, zero internet permission.

## Setup (Optional ADB Grants)

For the smoothest screen-off experience on modern Android (especially Android 14–17):

```bash
adb install -r NexoActions-v1.0.0.apk
adb shell dumpsys deviceidle whitelist +com.nexo.choptorch
adb shell appops set com.nexo.choptorch SYSTEM_ALERT_WINDOW allow
adb shell appops set com.nexo.choptorch TURN_SCREEN_ON allow
```

## Build from Source

Requires JDK 17+ and Android SDK (`compileSdk 36`, `minSdk 29`).

```bash
./gradlew assembleRelease
```

The shrunk R8 release APK is output to `app/build/outputs/apk/release/app-release.apk`.

## License

MIT License — Created by **Nexo** (`@franciplay`).

> *Independent open-source implementation using standard Android APIs. Not affiliated with or endorsed by any smartphone manufacturer.*
