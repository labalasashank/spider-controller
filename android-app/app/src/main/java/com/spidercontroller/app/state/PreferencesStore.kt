package com.spidercontroller.app.state

import android.content.Context
import com.spidercontroller.app.model.ControllerSettings
import org.json.JSONObject

class PreferencesStore(context: Context) {
    private val prefs = context.getSharedPreferences("spider_controller_prefs", Context.MODE_PRIVATE)

    var lastHost: String
        get() = prefs.getString("host", "192.168.1.100") ?: "192.168.1.100"
        set(value) = prefs.edit().putString("host", value.trim()).apply()

    var lastPort: String
        get() = prefs.getString("port", "8765") ?: "8765"
        set(value) = prefs.edit().putString("port", value.trim()).apply()

    var sessionToken: String?
        get() = prefs.getString("session_token", null)
        set(value) = prefs.edit().putString("session_token", value).apply()

    fun loadSettings(): ControllerSettings {
        val mappingJson = prefs.getString("button_mappings", null)
        val mappings = ControllerSettings.DEFAULT_BUTTON_REMAP.toMutableMap()
        if (!mappingJson.isNullOrBlank()) {
            try {
                val obj = JSONObject(mappingJson)
                obj.keys().forEach { key ->
                    mappings[key] = obj.optString(key, key)
                }
            } catch (_: Exception) {
            }
        }
        return ControllerSettings(
            leftSensitivity = prefs.getFloat("left_sens", 1.0f),
            rightSensitivity = prefs.getFloat("right_sens", 1.0f),
            leftDeadzone = prefs.getFloat("left_dz", 0.10f),
            rightDeadzone = prefs.getFloat("right_dz", 0.08f),
            invertRightY = prefs.getBoolean("invert_y", false),
            vibrationEnabled = prefs.getBoolean("vibration", true),
            vibrationStrength = prefs.getFloat("vibration_strength", 0.85f),
            showActionHints = prefs.getBoolean("show_hints", true),
            usePlayStationLayout = prefs.getBoolean("ps_layout", true),
            buttonMappings = mappings
        )
    }

    fun saveSettings(settings: ControllerSettings) {
        val mappingObj = JSONObject().apply {
            settings.buttonMappings.forEach { (k, v) -> put(k, v) }
        }
        prefs.edit()
            .putFloat("left_sens", settings.leftSensitivity)
            .putFloat("right_sens", settings.rightSensitivity)
            .putFloat("left_dz", settings.leftDeadzone)
            .putFloat("right_dz", settings.rightDeadzone)
            .putBoolean("invert_y", settings.invertRightY)
            .putBoolean("vibration", settings.vibrationEnabled)
            .putFloat("vibration_strength", settings.vibrationStrength)
            .putBoolean("show_hints", settings.showActionHints)
            .putBoolean("ps_layout", settings.usePlayStationLayout)
            .putString("button_mappings", mappingObj.toString())
            .apply()
    }
}
