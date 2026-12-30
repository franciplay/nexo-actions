package com.nexo.choptorch

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object ServiceState {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _isTorchOn = MutableStateFlow(false)
    val isTorchOn: StateFlow<Boolean> = _isTorchOn.asStateFlow()

    private val _lastChopMagnitude = MutableStateFlow(0f)
    val lastChopMagnitude: StateFlow<Float> = _lastChopMagnitude.asStateFlow()

    private val _chopCount = MutableStateFlow(0)
    val chopCount: StateFlow<Int> = _chopCount.asStateFlow()

    private val _isPocketCovered = MutableStateFlow(false)
    val isPocketCovered: StateFlow<Boolean> = _isPocketCovered.asStateFlow()

    private val _isCalibrating = MutableStateFlow(false)
    val isCalibrating: StateFlow<Boolean> = _isCalibrating.asStateFlow()

    private val _lastTwistMagnitude = MutableStateFlow(0f)
    val lastTwistMagnitude: StateFlow<Float> = _lastTwistMagnitude.asStateFlow()

    private val _twistCount = MutableStateFlow(0)
    val twistCount: StateFlow<Int> = _twistCount.asStateFlow()

    private val _isTwistCalibrating = MutableStateFlow(false)
    val isTwistCalibrating: StateFlow<Boolean> = _isTwistCalibrating.asStateFlow()

    private val _isAccessibilityConnected = MutableStateFlow(false)
    val isAccessibilityConnected: StateFlow<Boolean> = _isAccessibilityConnected.asStateFlow()

    private val _speedRunning = MutableStateFlow(false)
    val speedRunning: StateFlow<Boolean> = _speedRunning.asStateFlow()

    private val _rxBytesPerSec = MutableStateFlow(0L)
    val rxBytesPerSec: StateFlow<Long> = _rxBytesPerSec.asStateFlow()

    private val _txBytesPerSec = MutableStateFlow(0L)
    val txBytesPerSec: StateFlow<Long> = _txBytesPerSec.asStateFlow()

    fun setRunning(running: Boolean) {
        _isRunning.value = running
    }

    fun setTorchOn(on: Boolean) {
        _isTorchOn.value = on
    }

    fun setLastChopMagnitude(magnitude: Float) {
        _lastChopMagnitude.value = magnitude
    }

    fun setChopCount(count: Int) {
        _chopCount.value = count
    }

    fun setPocketCovered(covered: Boolean) {
        _isPocketCovered.value = covered
    }

    fun setCalibrating(calibrating: Boolean) {
        _isCalibrating.value = calibrating
    }

    fun setLastTwistMagnitude(magnitude: Float) {
        _lastTwistMagnitude.value = magnitude
    }

    fun setTwistCount(count: Int) {
        _twistCount.value = count
    }

    fun setTwistCalibrating(calibrating: Boolean) {
        _isTwistCalibrating.value = calibrating
    }

    fun setAccessibilityConnected(connected: Boolean) {
        _isAccessibilityConnected.value = connected
    }

    fun setSpeedRunning(running: Boolean) {
        _speedRunning.value = running
    }

    fun setNetworkSpeed(rxBytesPerSec: Long, txBytesPerSec: Long) {
        _rxBytesPerSec.value = rxBytesPerSec
        _txBytesPerSec.value = txBytesPerSec
    }
}
