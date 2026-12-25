package com.spidercontroller.app.state

import android.app.Application
import android.content.Context
import android.media.AudioAttributes
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import com.spidercontroller.app.model.ConnectionPhase
import com.spidercontroller.app.model.ConnectionUiState
import com.spidercontroller.app.model.ControllerSettings
import com.spidercontroller.app.model.ControllerState
import com.spidercontroller.app.model.StickValue
import com.spidercontroller.app.net.ControllerWebSocketClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.hypot

enum class HapticStyle {
    LIGHT_CLICK,
    BUTTON_PUNCH,
    TRIGGER_ENGAGE,
    TRIGGER_BOTTOM_OUT,
    STICK_RIM,
    COMBO_BURST,
    CONNECT_SUCCESS,
    DISCONNECT_PULSE
}

class ControllerViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = PreferencesStore(application)
    private val notificationSeq = AtomicLong(1L)

    private val _connection = MutableStateFlow(
        ConnectionUiState(
            host = prefs.lastHost,
            port = prefs.lastPort
        )
    )
    val connection: StateFlow<ConnectionUiState> = _connection.asStateFlow()

    private val _settings = MutableStateFlow(prefs.loadSettings())
    val settings: StateFlow<ControllerSettings> = _settings.asStateFlow()

    private val _controllerState = MutableStateFlow(ControllerState.NEUTRAL)
    val controllerState: StateFlow<ControllerState> = _controllerState.asStateFlow()

    // Monotonic counter incremented on every haptic event so Compose can mirror
    // system HapticFeedbackConstants on OEM devices that throttle Vibrator directly.
    private val _hapticPulse = MutableStateFlow(0L)
    val hapticPulse: StateFlow<Long> = _hapticPulse.asStateFlow()

    private val stateLock = Any()
    private var currentState = ControllerState.NEUTRAL
    private var leftStickAtRim = false
    private var rightStickAtRim = false

    private val vibrator: Vibrator? = run {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = application.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            application.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private val wsClient = ControllerWebSocketClient(
        onPaired = { token, backend, profileName, hz ->
            prefs.sessionToken = token.ifBlank { prefs.sessionToken }
            triggerHaptic(HapticStyle.CONNECT_SUCCESS)
            _connection.update {
                it.copy(
                    phase = ConnectionPhase.CONNECTED,
                    backendName = backend,
                    profileName = profileName,
                    targetHz = hz,
                    statusMessage = "Connected ($backend)",
                    showControllerScreen = true,
                    lastNotification = "Connected to PC Receiver",
                    notificationId = notificationSeq.getAndIncrement()
                )
            }
        },
        onPairRejected = { reason ->
            resetControllerState()
            triggerHaptic(HapticStyle.DISCONNECT_PULSE)
            _connection.update {
                it.copy(
                    phase = ConnectionPhase.ERROR,
                    statusMessage = reason,
                    latencyMs = null,
                    lastNotification = "Pairing failed: $reason",
                    notificationId = notificationSeq.getAndIncrement()
                )
            }
        },
        onConnectionLost = { reason ->
            resetControllerState()
            triggerHaptic(HapticStyle.DISCONNECT_PULSE)
            _connection.update {
                it.copy(
                    phase = ConnectionPhase.DISCONNECTED,
                    statusMessage = reason,
                    latencyMs = null,
                    lastNotification = "Disconnected: $reason",
                    notificationId = notificationSeq.getAndIncrement()
                )
            }
        },
        onConnectingState = { message ->
            _connection.update {
                it.copy(
                    phase = if (message.contains("Auth")) ConnectionPhase.PAIRING else ConnectionPhase.CONNECTING,
                    statusMessage = message
                )
            }
        },
        onLatencyUpdate = { rtt ->
            _connection.update { it.copy(latencyMs = rtt) }
        }
    )

    private val connectivityManager =
        application.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onLost(network: Network) {
            if (_connection.value.phase == ConnectionPhase.CONNECTED) {
                wsClient.disconnect(sendNeutral = false, notifyLost = true)
                resetControllerState()
                _connection.update {
                    it.copy(
                        phase = ConnectionPhase.DISCONNECTED,
                        statusMessage = "Wi-Fi network lost. Reconnect when ready.",
                        latencyMs = null,
                        lastNotification = "Network disconnected",
                        notificationId = notificationSeq.getAndIncrement()
                    )
                }
            }
        }
    }

    init {
        try {
            val req = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            connectivityManager?.registerNetworkCallback(req, networkCallback)
        } catch (_: Exception) {
        }
    }

    fun updateHost(host: String) = _connection.update { it.copy(host = host) }
    fun updatePort(port: String) = _connection.update { it.copy(port = port.filter { ch -> ch.isDigit() }.take(5)) }
    fun updatePin(pin: String) = _connection.update { it.copy(pin = pin.filter { ch -> ch.isDigit() }.take(8)) }

    fun openControllerPreview() {
        _connection.update { it.copy(showControllerScreen = true) }
    }

    fun returnToConnectionScreen() {
        _connection.update { it.copy(showControllerScreen = false) }
    }

    fun clearNotification() {
        _connection.update { it.copy(lastNotification = null) }
    }

    fun connectWithPin() {
        val state = _connection.value
        val host = state.host.trim()
        val portNum = state.port.toIntOrNull()
        val pin = state.pin.trim()

        if (host.isEmpty()) {
            _connection.update { it.copy(phase = ConnectionPhase.ERROR, statusMessage = "Enter the PC's local IP address.") }
            return
        }
        if (portNum == null || portNum !in 1024..65535) {
            _connection.update { it.copy(phase = ConnectionPhase.ERROR, statusMessage = "Port must be between 1024 and 65535.") }
            return
        }
        if (pin.length < 4 && prefs.sessionToken.isNullOrBlank()) {
            _connection.update { it.copy(phase = ConnectionPhase.ERROR, statusMessage = "Enter the pairing PIN shown on the PC receiver.") }
            return
        }

        prefs.lastHost = host
        prefs.lastPort = state.port

        val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(48)
        wsClient.connect(
            host = host,
            port = portNum,
            pin = pin,
            deviceName = deviceName,
            sessionToken = if (pin.isEmpty()) prefs.sessionToken else null
        )
    }

    fun reconnect() {
        connectWithPin()
    }

    fun disconnect() {
        wsClient.disconnect(sendNeutral = true, notifyLost = false)
        resetControllerState()
        _connection.update {
            it.copy(
                phase = ConnectionPhase.DISCONNECTED,
                statusMessage = "Disconnected cleanly. All PC inputs released.",
                latencyMs = null,
                showControllerScreen = false,
                lastNotification = "Disconnected from PC",
                notificationId = notificationSeq.getAndIncrement()
            )
        }
    }

    fun updateSettings(transform: (ControllerSettings) -> ControllerSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        prefs.saveSettings(updated)
    }

    fun testVibration() {
        triggerHaptic(HapticStyle.COMBO_BURST)
    }

    private fun applyStickAdjustment(rawX: Float, rawY: Float, deadzone: Float, sensitivity: Float, invertY: Boolean): StickValue {
        val mag = hypot(rawX.toDouble(), rawY.toDouble()).toFloat()
        if (mag <= deadzone || mag == 0f) return StickValue(0f, 0f)
        val rescaled = ((mag - deadzone) / (1f - deadzone).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
        val scale = (rescaled / mag) * sensitivity
        val adjX = (rawX * scale).coerceIn(-1f, 1f)
        val adjY = ((if (invertY) -rawY else rawY) * scale).coerceIn(-1f, 1f)
        return StickValue(adjX, adjY)
    }

    fun setLeftStick(rawX: Float, rawY: Float) {
        val s = _settings.value
        val adjusted = applyStickAdjustment(rawX, rawY, s.leftDeadzone, s.leftSensitivity, invertY = false)
        val mag = hypot(rawX.toDouble(), rawY.toDouble()).toFloat()
        var rimBump = false
        synchronized(stateLock) {
            currentState = currentState.copy(leftStick = adjusted)
            _controllerState.value = currentState
            wsClient.updateState(currentState)
            if (mag >= 0.96f && !leftStickAtRim) {
                leftStickAtRim = true
                rimBump = true
            } else if (mag < 0.85f) {
                leftStickAtRim = false
            }
        }
        if (rimBump) triggerHaptic(HapticStyle.STICK_RIM)
    }

    fun setRightStick(rawX: Float, rawY: Float) {
        val s = _settings.value
        val adjusted = applyStickAdjustment(rawX, rawY, s.rightDeadzone, s.rightSensitivity, invertY = s.invertRightY)
        val mag = hypot(rawX.toDouble(), rawY.toDouble()).toFloat()
        var rimBump = false
        synchronized(stateLock) {
            currentState = currentState.copy(rightStick = adjusted)
            _controllerState.value = currentState
            wsClient.updateState(currentState)
            if (mag >= 0.96f && !rightStickAtRim) {
                rightStickAtRim = true
                rimBump = true
            } else if (mag < 0.85f) {
                rightStickAtRim = false
            }
        }
        if (rimBump) triggerHaptic(HapticStyle.STICK_RIM)
    }

    fun setButton(physicalName: String, pressed: Boolean) {
        val mapped = _settings.value.buttonMappings[physicalName] ?: physicalName
        var changed = false
        var isCombo = false
        synchronized(stateLock) {
            val prev = currentState.buttons[mapped] ?: false
            if (prev != pressed) {
                changed = true
                val nextButtons = currentState.buttons.toMutableMap().apply { put(mapped, pressed) }
                currentState = currentState.copy(buttons = nextButtons)
                _controllerState.value = currentState
                wsClient.updateState(currentState)

                if (pressed) {
                    val l1Held = nextButtons["LB"] == true
                    val circleHeld = nextButtons["B"] == true
                    val triHeld = nextButtons["Y"] == true
                    val r1Held = nextButtons["RB"] == true
                    // Distinct energetic feedback for Venom combos, Yank & Throw, and Finishers
                    isCombo = (l1Held && (mapped in setOf("A", "B", "X", "Y", "RB"))) ||
                        (circleHeld && triHeld) ||
                        (l1Held && r1Held)
                }
            }
        }
        if (changed && pressed) {
            when {
                isCombo -> triggerHaptic(HapticStyle.COMBO_BURST)
                mapped in setOf("A", "B", "X", "Y") -> triggerHaptic(HapticStyle.BUTTON_PUNCH)
                else -> triggerHaptic(HapticStyle.LIGHT_CLICK)
            }
        }
    }

    fun setTrigger(name: String, value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        var crossedEngage = false
        var crossedBottomOut = false
        synchronized(stateLock) {
            val prev = currentState.triggers[name] ?: 0f
            if (abs(prev - clamped) >= 0.01f || clamped == 0f || clamped == 1f) {
                crossedEngage = prev < 0.2f && clamped >= 0.2f
                crossedBottomOut = prev < 0.95f && clamped >= 0.95f
                val nextTriggers = currentState.triggers.toMutableMap().apply { put(name, clamped) }
                currentState = currentState.copy(triggers = nextTriggers)
                _controllerState.value = currentState
                wsClient.updateState(currentState)
            }
        }
        if (crossedBottomOut) {
            triggerHaptic(HapticStyle.TRIGGER_BOTTOM_OUT)
        } else if (crossedEngage) {
            triggerHaptic(HapticStyle.TRIGGER_ENGAGE)
        }
    }

    fun setDpad(up: Boolean, down: Boolean, left: Boolean, right: Boolean) {
        var pressedAny = false
        synchronized(stateLock) {
            val prev = currentState.dpad
            val next = mapOf("up" to up, "down" to down, "left" to left, "right" to right)
            if (prev != next) {
                pressedAny = next.any { (k, v) -> v && !(prev[k] ?: false) }
                currentState = currentState.copy(dpad = next)
                _controllerState.value = currentState
                wsClient.updateState(currentState)
            }
        }
        if (pressedAny) triggerHaptic(HapticStyle.LIGHT_CLICK)
    }

    fun resetControllerState() {
        synchronized(stateLock) {
            currentState = ControllerState.NEUTRAL
            leftStickAtRim = false
            rightStickAtRim = false
            _controllerState.value = currentState
            wsClient.updateState(currentState)
        }
    }

    private fun triggerHaptic(style: HapticStyle) {
        val s = _settings.value
        if (!s.vibrationEnabled || s.vibrationStrength <= 0.01f) return
        val strength = s.vibrationStrength.coerceIn(0.05f, 1.0f)
        fun amp(base: Int): Int = (base * strength).toInt().coerceIn(1, 255)

        // Signal Compose fallback haptic ticker for lightweight UI click styles
        if (style != HapticStyle.STICK_RIM) {
            _hapticPulse.update { it + 1L }
        }

        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = when (style) {
                    HapticStyle.LIGHT_CLICK ->
                        VibrationEffect.createOneShot(22L, amp(185))
                    HapticStyle.BUTTON_PUNCH ->
                        VibrationEffect.createOneShot(32L, amp(230))
                    HapticStyle.TRIGGER_ENGAGE ->
                        VibrationEffect.createOneShot(20L, amp(165))
                    HapticStyle.TRIGGER_BOTTOM_OUT ->
                        VibrationEffect.createOneShot(30L, amp(245))
                    HapticStyle.STICK_RIM ->
                        VibrationEffect.createOneShot(14L, amp(115))
                    HapticStyle.COMBO_BURST ->
                        VibrationEffect.createWaveform(
                            longArrayOf(0L, 34L, 28L, 48L),
                            intArrayOf(0, amp(220), 0, amp(255)),
                            -1
                        )
                    HapticStyle.CONNECT_SUCCESS ->
                        VibrationEffect.createWaveform(
                            longArrayOf(0L, 40L, 45L, 55L),
                            intArrayOf(0, amp(180), 0, amp(240)),
                            -1
                        )
                    HapticStyle.DISCONNECT_PULSE ->
                        VibrationEffect.createOneShot(95L, amp(220))
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val attrs = VibrationAttributes.Builder()
                        .setUsage(VibrationAttributes.USAGE_TOUCH)
                        .build()
                    vib.vibrate(effect, attrs)
                } else {
                    val attrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    @Suppress("DEPRECATION")
                    vib.vibrate(effect, attrs)
                }
            } else {
                val ms = when (style) {
                    HapticStyle.COMBO_BURST -> 75L
                    HapticStyle.DISCONNECT_PULSE -> 95L
                    HapticStyle.STICK_RIM -> 15L
                    else -> 28L
                }
                @Suppress("DEPRECATION")
                vib.vibrate(ms)
            }
        } catch (_: Exception) {
        }
    }

    override fun onCleared() {
        super.onCleared()
        try {
            connectivityManager?.unregisterNetworkCallback(networkCallback)
        } catch (_: Exception) {
        }
        wsClient.shutdown()
    }
}
