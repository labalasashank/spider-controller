package com.spidercontroller.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.spidercontroller.app.model.ControllerProfiles
import com.spidercontroller.app.model.ControllerSettings
import com.spidercontroller.app.ui.theme.SpiderColors

@Composable
fun SettingsDialog(
    settings: ControllerSettings,
    onUpdate: ((ControllerSettings) -> ControllerSettings) -> Unit,
    onTestVibration: () -> Unit,
    onDismiss: () -> Unit
) {
    val cycleTargets = ControllerProfiles.REMAPPABLE_BUTTONS
    val ps = settings.usePlayStationLayout

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 370.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(SpiderColors.SurfaceCard)
                .border(1.dp, SpiderColors.BorderSubtle, RoundedCornerShape(18.dp))
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CONTROLLER SETTINGS",
                    color = SpiderColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )
                TextButton(
                    onClick = { onUpdate { ControllerSettings() } }
                ) {
                    Text("RESET", color = SpiderColors.AccentBlue, fontSize = 11.sp)
                }
            }

            HorizontalDivider(color = SpiderColors.BorderSubtle, modifier = Modifier.padding(vertical = 6.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Haptics / Vibration section
                SwitchRow(
                    label = "Vibration / Haptic Feedback",
                    checked = settings.vibrationEnabled,
                    onCheckedChange = { c -> onUpdate { it.copy(vibrationEnabled = c) } }
                )
                if (settings.vibrationEnabled) {
                    SliderRow(
                        label = "Vibration Strength",
                        value = settings.vibrationStrength,
                        valueRange = 0.2f..1.0f,
                        display = "${(settings.vibrationStrength * 100).toInt()}%",
                        onValueChange = { v -> onUpdate { it.copy(vibrationStrength = v) } }
                    )
                    OutlinedButton(
                        onClick = onTestVibration,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("TEST VIBRATION (COMBO PULSE)", color = SpiderColors.AccentRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                SwitchRow(
                    label = "PlayStation Symbols (△ ○ ✕ □ / L1 R1)",
                    checked = settings.usePlayStationLayout,
                    onCheckedChange = { c -> onUpdate { it.copy(usePlayStationLayout = c) } }
                )
                SwitchRow(
                    label = "Show Miles Morales Action Labels",
                    checked = settings.showActionHints,
                    onCheckedChange = { c -> onUpdate { it.copy(showActionHints = c) } }
                )
                SwitchRow(
                    label = "Invert Right Stick Y (Camera)",
                    checked = settings.invertRightY,
                    onCheckedChange = { c -> onUpdate { it.copy(invertRightY = c) } }
                )

                HorizontalDivider(color = SpiderColors.BorderSubtle, modifier = Modifier.padding(vertical = 4.dp))

                SliderRow(
                    label = "Left Stick Sensitivity",
                    value = settings.leftSensitivity,
                    valueRange = 0.5f..1.8f,
                    display = "%.2fx".format(settings.leftSensitivity),
                    onValueChange = { v -> onUpdate { it.copy(leftSensitivity = v) } }
                )
                SliderRow(
                    label = "Right Stick (Camera) Sensitivity",
                    value = settings.rightSensitivity,
                    valueRange = 0.5f..2.0f,
                    display = "%.2fx".format(settings.rightSensitivity),
                    onValueChange = { v -> onUpdate { it.copy(rightSensitivity = v) } }
                )
                SliderRow(
                    label = "Left Stick Deadzone",
                    value = settings.leftDeadzone,
                    valueRange = 0.0f..0.35f,
                    display = "${(settings.leftDeadzone * 100).toInt()}%",
                    onValueChange = { v -> onUpdate { it.copy(leftDeadzone = v) } }
                )
                SliderRow(
                    label = "Right Stick Deadzone",
                    value = settings.rightDeadzone,
                    valueRange = 0.0f..0.35f,
                    display = "${(settings.rightDeadzone * 100).toInt()}%",
                    onValueChange = { v -> onUpdate { it.copy(rightDeadzone = v) } }
                )

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "BUTTON MAPPING (TAP TO CYCLE)",
                    color = SpiderColors.AccentRed,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Maps physical phone button to outgoing game button signal.",
                    color = SpiderColors.TextMuted,
                    fontSize = 10.sp
                )

                val rows = cycleTargets.chunked(4)
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { phys ->
                            val currentTarget = settings.buttonMappings[phys] ?: phys
                            val physDisp = ControllerProfiles.displayButtonName(phys, ps)
                            val tgtDisp = ControllerProfiles.displayButtonName(currentTarget, ps)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SpiderColors.BackgroundElevated)
                                    .border(1.dp, SpiderColors.BorderSubtle, RoundedCornerShape(8.dp))
                                    .clickable {
                                        val idx = cycleTargets.indexOf(currentTarget)
                                        val next = cycleTargets[(idx + 1) % cycleTargets.size]
                                        onUpdate { s ->
                                            val updated = s.buttonMappings.toMutableMap()
                                            updated[phys] = next
                                            s.copy(buttonMappings = updated)
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$physDisp → $tgtDisp",
                                    color = if (phys == currentTarget) SpiderColors.TextPrimary else SpiderColors.AccentBlue,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = SpiderColors.AccentRed),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("DONE", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    display: String,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = SpiderColors.TextPrimary, fontSize = 11.sp)
            Text(display, color = SpiderColors.AccentBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = SpiderColors.AccentRed,
                activeTrackColor = SpiderColors.AccentBlue,
                inactiveTrackColor = SpiderColors.BorderSubtle
            )
        )
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = SpiderColors.TextPrimary, fontSize = 12.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
