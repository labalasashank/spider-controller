package com.spidercontroller.app.model

import org.json.JSONObject

data class StickValue(
    val x: Float = 0f,
    val y: Float = 0f
) {
    fun clamped(): StickValue = StickValue(
        x = x.coerceIn(-1f, 1f),
        y = y.coerceIn(-1f, 1f)
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("x", round3(x.coerceIn(-1f, 1f)))
        put("y", round3(y.coerceIn(-1f, 1f)))
    }
}

data class ControllerState(
    val leftStick: StickValue = StickValue(),
    val rightStick: StickValue = StickValue(),
    val buttons: Map<String, Boolean> = DEFAULT_BUTTONS,
    val triggers: Map<String, Float> = DEFAULT_TRIGGERS,
    val dpad: Map<String, Boolean> = DEFAULT_DPAD
) {
    fun isNeutral(): Boolean =
        leftStick.x == 0f && leftStick.y == 0f &&
            rightStick.x == 0f && rightStick.y == 0f &&
            buttons.values.none { it } &&
            triggers.values.all { it <= 0.001f } &&
            dpad.values.none { it }

    fun toJson(sequence: Long, timestampMs: Long): String = JSONObject().apply {
        put("type", "controller_state")
        put("sequence", sequence)
        put("timestamp", timestampMs)
        put("left_stick", leftStick.toJson())
        put("right_stick", rightStick.toJson())
        put("buttons", JSONObject().apply {
            ALL_BUTTONS.forEach { put(it, buttons[it] ?: false) }
        })
        put("triggers", JSONObject().apply {
            put("LT", round3((triggers["LT"] ?: 0f).coerceIn(0f, 1f)))
            put("RT", round3((triggers["RT"] ?: 0f).coerceIn(0f, 1f)))
        })
        put("dpad", JSONObject().apply {
            ALL_DPAD.forEach { put(it, dpad[it] ?: false) }
        })
    }.toString()

    companion object {
        val ALL_BUTTONS = listOf("A", "B", "X", "Y", "LB", "RB", "L3", "R3", "START", "SELECT")
        val ALL_DPAD = listOf("up", "down", "left", "right")
        val DEFAULT_BUTTONS = ALL_BUTTONS.associateWith { false }
        val DEFAULT_TRIGGERS = mapOf("LT" to 0f, "RT" to 0f)
        val DEFAULT_DPAD = ALL_DPAD.associateWith { false }
        val NEUTRAL = ControllerState()
    }
}

enum class ConnectionPhase {
    DISCONNECTED,
    CONNECTING,
    PAIRING,
    CONNECTED,
    ERROR
}

data class ConnectionUiState(
    val phase: ConnectionPhase = ConnectionPhase.DISCONNECTED,
    val host: String = "192.168.1.100",
    val port: String = "8765",
    val pin: String = "",
    val statusMessage: String = "Enter your PC's Wi-Fi IP, port, and pairing PIN.",
    val backendName: String = "",
    val profileName: String = "",
    val targetHz: Int = 60,
    val latencyMs: Long? = null,
    val lastNotification: String? = null,
    val notificationId: Long = 0L,
    val showControllerScreen: Boolean = false
)

data class ControllerSettings(
    val leftSensitivity: Float = 1.0f,
    val rightSensitivity: Float = 1.0f,
    val leftDeadzone: Float = 0.10f,
    val rightDeadzone: Float = 0.08f,
    val invertRightY: Boolean = false,
    val vibrationEnabled: Boolean = true,
    val vibrationStrength: Float = 0.85f,
    val showActionHints: Boolean = true,
    val usePlayStationLayout: Boolean = true,
    val buttonMappings: Map<String, String> = DEFAULT_BUTTON_REMAP,
    val milesLabels: Map<String, String> = DEFAULT_MILES_LABELS
) {
    companion object {
        /** Logical remap: physical control -> outgoing protocol button name. */
        val DEFAULT_BUTTON_REMAP = mapOf(
            "A" to "A",
            "B" to "B",
            "X" to "X",
            "Y" to "Y",
            "LB" to "LB",
            "RB" to "RB",
            "L3" to "L3",
            "R3" to "R3",
            "START" to "START",
            "SELECT" to "SELECT"
        )

        /** Exact Default DualSense mapping for Marvel's Spider-Man: Miles Morales. */
        val DEFAULT_MILES_LABELS = mapOf(
            "A" to "JUMP",
            "B" to "DODGE",
            "X" to "ATTACK",
            "Y" to "WEB-STRIKE",
            "LB" to "VENOM",
            "RB" to "GADGET",
            "LT" to "AIM",
            "RT" to "SWING/SPRINT",
            "L3" to "DIVE / MINE",
            "R3" to "SCAN",
            "START" to "OPTIONS",
            "SELECT" to "MAP / FNSM",
            "DPAD_UP" to "CAMO",
            "DPAD_LEFT" to "SHORT 1",
            "DPAD_RIGHT" to "SHORT 2",
            "DPAD_DOWN" to "HEAL"
        )
    }
}

private fun round3(value: Float): Double = kotlin.math.round(value * 1000.0) / 1000.0
