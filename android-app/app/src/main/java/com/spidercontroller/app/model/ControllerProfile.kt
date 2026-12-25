package com.spidercontroller.app.model

/**
 * Built-in profile definitions for Marvel's Spider-Man: Miles Morales (DualSense Default layout).
 * Maps visual PlayStation symbols to the standard protocol names so the PC receiver
 * stays 100% compatible with both keyboard/mouse and optional Xbox 360 backends.
 */
data class ComboEntry(
    val name: String,
    val buttons: String
)

object ControllerProfiles {
    const val MILES_MORALES = "Marvel's Spider-Man: Miles Morales"
    const val STANDARD = "Standard Gamepad"

    val MILES_DEFAULT_HINTS = ControllerSettings.DEFAULT_MILES_LABELS

    val MILES_COMBOS = listOf(
        ComboEntry("Yank & Throw", "L1 + R1"),
        ComboEntry("Zip to Point", "L2 + R2"),
        ComboEntry("Venom Dash", "L1 + △"),
        ComboEntry("Venom Jump", "L1 + ✕"),
        ComboEntry("Venom Punch", "L1 + □"),
        ComboEntry("Finisher", "○ + △"),
        ComboEntry("Venom Smash", "L1 + □ + ✕"),
        ComboEntry("Charge Jump", "R2 + ✕"),
        ComboEntry("Mega Venom Blast", "L1 + ○ + △")
    )

    val REMAPPABLE_BUTTONS = listOf("A", "B", "X", "Y", "LB", "RB", "L3", "R3")

    fun displayButtonName(protocolName: String, playStation: Boolean): String {
        if (!playStation) return protocolName
        return when (protocolName) {
            "A" -> "✕"
            "B" -> "○"
            "X" -> "□"
            "Y" -> "△"
            "LB" -> "L1"
            "RB" -> "R1"
            "LT" -> "L2"
            "RT" -> "R2"
            "START" -> "OPT"
            "SELECT" -> "MAP"
            else -> protocolName
        }
    }
}
