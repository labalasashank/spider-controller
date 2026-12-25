package com.spidercontroller.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spidercontroller.app.model.ConnectionPhase
import com.spidercontroller.app.model.ConnectionUiState
import com.spidercontroller.app.model.ControllerProfiles
import com.spidercontroller.app.model.ControllerSettings
import com.spidercontroller.app.ui.components.AnalogStick
import com.spidercontroller.app.ui.components.AnalogTrigger
import com.spidercontroller.app.ui.components.DPad
import com.spidercontroller.app.ui.components.FaceButtonCluster
import com.spidercontroller.app.ui.components.HealPillButton
import com.spidercontroller.app.ui.components.MultiTouchButton
import com.spidercontroller.app.ui.components.ShoulderButton
import com.spidercontroller.app.ui.components.SpiderEmblem
import com.spidercontroller.app.ui.theme.SpiderColors

/**
 * Futuristic neon Spider Controller interface recreated purely with interactive
 * Jetpack Compose controls (no static background image).
 * Preserves every existing ViewModel/WebSocket input handler unchanged.
 */
@Composable
fun ControllerScreen(
    connection: ConnectionUiState,
    settings: ControllerSettings,
    onLeftStick: (Float, Float) -> Unit,
    onRightStick: (Float, Float) -> Unit,
    onButton: (String, Boolean) -> Unit,
    onTrigger: (String, Float) -> Unit,
    onDpad: (Boolean, Boolean, Boolean, Boolean) -> Unit,
    onReconnect: () -> Unit,
    onDisconnect: () -> Unit,
    onBackToConnection: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var showDisconnectConfirm by remember { mutableStateOf(false) }
    var showCombosOverlay by remember { mutableStateOf(false) }

    val ps = settings.usePlayStationLayout
    val hints = settings.milesLabels
    val showHints = settings.showActionHints

    val statusColor = when (connection.phase) {
        ConnectionPhase.CONNECTED -> SpiderColors.StatusConnected
        ConnectionPhase.CONNECTING, ConnectionPhase.PAIRING -> SpiderColors.StatusConnecting
        ConnectionPhase.ERROR -> SpiderColors.StatusError
        ConnectionPhase.DISCONNECTED -> SpiderColors.TextMuted
    }

    val statusLabel = when (connection.phase) {
        ConnectionPhase.CONNECTED -> "CONNECTED"
        ConnectionPhase.CONNECTING -> "CONNECTING"
        ConnectionPhase.PAIRING -> "PAIRING"
        ConnectionPhase.ERROR -> "ERROR"
        ConnectionPhase.DISCONNECTED -> "OFFLINE"
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(SpiderColors.Background)
    ) {
        val h = maxHeight
        val w = maxWidth

        // Responsive sizing derived directly from visible screen dimensions
        val topBtnH = (h * 0.105f).coerceIn(36.dp, 48.dp)
        val topTrigW = (w * 0.155f).coerceIn(96.dp, 148.dp)
        val topShldW = (w * 0.145f).coerceIn(88.dp, 138.dp)
        val topCtrW = (w * 0.088f).coerceIn(60.dp, 86.dp)

        // Large responsive joysticks (~40% of screen height, clear thumb well)
        val stickSize = (h * 0.41f).coerceIn(134.dp, 210.dp)
        val l3r3Size = (h * 0.115f).coerceIn(42.dp, 54.dp)

        val dpadSize = (h * 0.295f).coerceIn(96.dp, 140.dp)
        val faceBtnSize = (h * 0.135f).coerceIn(44.dp, 62.dp)
        val faceSpread = (h * 0.118f).coerceIn(38.dp, 54.dp)
        val healW = (w * 0.125f).coerceIn(82.dp, 114.dp)
        val healH = (h * 0.074f).coerceIn(26.dp, 34.dp)
        val emblemSize = (h * 0.25f).coerceIn(76.dp, 116.dp)
        val utilSize = (h * 0.11f).coerceIn(40.dp, 50.dp)

        // Pure Compose Canvas futuristic background lighting & accent wing lines
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cw = size.width
            val ch = size.height

            // Soft left neon-blue ambient corner wash
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(SpiderColors.AccentBlue.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(cw * 0.10f, ch * 0.72f),
                    radius = ch * 0.85f
                ),
                radius = ch * 0.85f,
                center = Offset(cw * 0.10f, ch * 0.72f)
            )
            // Soft right neon-red ambient corner wash
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(SpiderColors.AccentRed.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(cw * 0.90f, ch * 0.72f),
                    radius = ch * 0.85f
                ),
                radius = ch * 0.85f,
                center = Offset(cw * 0.90f, ch * 0.72f)
            )
            // Subtle bottom-left & bottom-right cyber border stripes
            val bottomLeft = Path().apply {
                moveTo(0f, ch - 4.dp.toPx())
                lineTo(cw * 0.34f, ch - 4.dp.toPx())
                lineTo(cw * 0.36f, ch - 12.dp.toPx())
                lineTo(cw * 0.44f, ch - 12.dp.toPx())
            }
            val bottomRight = Path().apply {
                moveTo(cw, ch - 4.dp.toPx())
                lineTo(cw * 0.66f, ch - 4.dp.toPx())
                lineTo(cw * 0.64f, ch - 12.dp.toPx())
                lineTo(cw * 0.56f, ch - 12.dp.toPx())
            }
            drawPath(bottomLeft, SpiderColors.AccentBlue.copy(alpha = 0.55f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            drawPath(bottomRight, SpiderColors.AccentRed.copy(alpha = 0.55f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))

            // Diagonal neon side trim accents (left blue, right red)
            drawLine(
                SpiderColors.AccentBlue.copy(alpha = 0.38f),
                Offset(0f, ch * 0.08f),
                Offset(cw * 0.07f, ch * 0.24f),
                strokeWidth = 2.5.dp.toPx()
            )
            drawLine(
                SpiderColors.AccentBlue.copy(alpha = 0.22f),
                Offset(0f, ch * 0.14f),
                Offset(cw * 0.055f, ch * 0.26f),
                strokeWidth = 1.5.dp.toPx()
            )
            drawLine(
                SpiderColors.AccentRed.copy(alpha = 0.38f),
                Offset(cw, ch * 0.08f),
                Offset(cw * 0.93f, ch * 0.24f),
                strokeWidth = 2.5.dp.toPx()
            )
            drawLine(
                SpiderColors.AccentRed.copy(alpha = 0.22f),
                Offset(cw, ch * 0.14f),
                Offset(cw * 0.945f, ch * 0.26f),
                strokeWidth = 1.5.dp.toPx()
            )

            // Faint red cyber wing lines flanking the center emblem
            val wy = ch * 0.43f
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, SpiderColors.AccentRed.copy(alpha = 0.55f)),
                    startX = cw * 0.28f,
                    endX = cw * 0.43f
                ),
                start = Offset(cw * 0.28f, wy),
                end = Offset(cw * 0.43f, wy),
                strokeWidth = 2.dp.toPx()
            )
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(SpiderColors.AccentRed.copy(alpha = 0.55f), Color.Transparent),
                    startX = cw * 0.57f,
                    endX = cw * 0.72f
                ),
                start = Offset(cw * 0.57f, wy),
                end = Offset(cw * 0.72f, wy),
                strokeWidth = 2.dp.toPx()
            )
        }

        // Main interactive UI grid
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            // ================= TOP ROW: L2 · L1  |  MAP · OPTIONS  |  R1 · R2 =================
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnalogTrigger(
                        label = ControllerProfiles.displayButtonName("LT", ps),
                        hint = if (showHints) (hints["LT"] ?: "AIM") else null,
                        accentColor = SpiderColors.AccentBlue,
                        invertHorizontalFill = false,
                        width = topTrigW,
                        height = topBtnH,
                        onValueChange = { onTrigger("LT", it) }
                    )
                    ShoulderButton(
                        label = ControllerProfiles.displayButtonName("LB", ps),
                        hint = if (showHints) (hints["LB"] ?: "VENOM") else null,
                        accentColor = SpiderColors.AccentBlue,
                        width = topShldW,
                        height = topBtnH,
                        onPressedChange = { onButton("LB", it) }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MultiTouchButton(
                        label = "MAP",
                        accentColor = Color(0xFFB7C4DC),
                        shape = RoundedCornerShape(14.dp),
                        borderWidthDp = 1.2.dp,
                        fillBrush = Brush.verticalGradient(
                            colors = listOf(Color(0xFF1A202F), Color(0xFF0B0E17))
                        ),
                        onPressedChange = { onButton("SELECT", it) },
                        customContent = { _, _ ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Default.LocationOn,
                                    contentDescription = "Map",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text("MAP", color = Color.White, fontSize = 7.5.sp, fontWeight = FontWeight.Bold)
                            }
                        },
                        modifier = Modifier.width(topCtrW).height(topBtnH)
                    )
                    MultiTouchButton(
                        label = "OPTIONS",
                        accentColor = Color(0xFFB7C4DC),
                        shape = RoundedCornerShape(14.dp),
                        borderWidthDp = 1.2.dp,
                        fillBrush = Brush.verticalGradient(
                            colors = listOf(Color(0xFF1A202F), Color(0xFF0B0E17))
                        ),
                        onPressedChange = { onButton("START", it) },
                        customContent = { _, _ ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Default.Settings,
                                    contentDescription = "Options",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text("OPTIONS", color = Color.White, fontSize = 7.5.sp, fontWeight = FontWeight.Bold)
                            }
                        },
                        modifier = Modifier.width(topCtrW).height(topBtnH)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShoulderButton(
                        label = ControllerProfiles.displayButtonName("RB", ps),
                        hint = if (showHints) (hints["RB"] ?: "GADGET") else null,
                        accentColor = SpiderColors.AccentRed,
                        width = topShldW,
                        height = topBtnH,
                        onPressedChange = { onButton("RB", it) }
                    )
                    AnalogTrigger(
                        label = ControllerProfiles.displayButtonName("RT", ps),
                        hint = if (showHints) (hints["RT"] ?: "SWING / SPRINT") else null,
                        accentColor = SpiderColors.AccentRed,
                        invertHorizontalFill = true,
                        width = topTrigW,
                        height = topBtnH,
                        onValueChange = { onTrigger("RT", it) }
                    )
                }
            }

            // ================= BODY: LEFT  |  CENTER  |  RIGHT =================
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                // --- CENTER COLUMN: Status pill, Spider Emblem, COMBOS, Settings + Reconnect ---
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxHeight()
                        .padding(top = 6.dp, bottom = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Glowing Wi-Fi connection status pill (tap to disconnect safely)
                    Row(
                        modifier = Modifier
                            .shadow(8.dp, RoundedCornerShape(50), ambientColor = statusColor, spotColor = statusColor)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xE60B111A))
                            .border(1.5.dp, statusColor, RoundedCornerShape(50))
                            .clickable {
                                if (connection.phase == ConnectionPhase.CONNECTED) {
                                    showDisconnectConfirm = true
                                } else {
                                    onBackToConnection()
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.Wifi,
                            contentDescription = "Connection Status",
                            tint = statusColor,
                            modifier = Modifier.size(15.dp)
                        )
                        val rtt = connection.latencyMs?.let { " · ${it}ms" } ?: ""
                        Text(
                            text = "$statusLabel$rtt",
                            color = statusColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp
                        )
                    }

                    // Emblem + COMBOS pill
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SpiderEmblem(modifier = Modifier.size(emblemSize))

                        Box(
                            modifier = Modifier
                                .shadow(10.dp, RoundedCornerShape(50), ambientColor = SpiderColors.AccentRed, spotColor = SpiderColors.AccentRed)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color(0xFF4A0A16), Color(0xFF1D0409))
                                    )
                                )
                                .border(1.6.dp, SpiderColors.AccentRed, RoundedCornerShape(50))
                                .clickable { showCombosOverlay = true }
                                .padding(horizontal = 24.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = "COMBOS",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.2.sp
                            )
                        }
                    }

                    // Bottom center circular Settings & Reconnect controls
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(utilSize)
                                .shadow(6.dp, CircleShape, ambientColor = Color(0xFF8AA4D6), spotColor = Color(0xFF8AA4D6))
                                .clip(CircleShape)
                                .background(Color(0xFF0E1422))
                                .border(1.4.dp, Color(0xFF8AA4D6), CircleShape)
                                .clickable { onOpenSettings() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = "Settings",
                                tint = Color.White,
                                modifier = Modifier.size(utilSize * 0.50f)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(utilSize * 0.55f)
                                .background(SpiderColors.BorderSubtle)
                        )

                        Box(
                            modifier = Modifier
                                .size(utilSize)
                                .shadow(6.dp, CircleShape, ambientColor = SpiderColors.AccentBlue, spotColor = SpiderColors.AccentBlue)
                                .clip(CircleShape)
                                .background(Color(0xFF0E1422))
                                .border(1.4.dp, SpiderColors.AccentBlue, CircleShape)
                                .clickable { onReconnect() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = "Reconnect",
                                tint = SpiderColors.AccentBlue,
                                modifier = Modifier.size(utilSize * 0.52f)
                            )
                        }
                    }
                }

                // --- UPPER LEFT: Glowing D-Pad + HEAL pill below ---
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 18.dp, top = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DPad(
                        size = dpadSize,
                        accentColor = SpiderColors.AccentBlue,
                        onDirectionChange = onDpad
                    )
                    HealPillButton(
                        width = healW,
                        height = healH,
                        onPressedChange = { pressed ->
                            // Mapped directly to D-Pad Down (Miles Morales Heal)
                            onDpad(false, pressed, false, false)
                        }
                    )
                }

                // --- LOWER LEFT: L3 circle beside LARGE Left Analog Joystick ---
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 2.dp, bottom = 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MultiTouchButton(
                        label = "L3",
                        accentColor = SpiderColors.AccentBlue,
                        shape = CircleShape,
                        fontSizeSp = 13,
                        borderWidthDp = 1.6.dp,
                        onPressedChange = { onButton("L3", it) },
                        modifier = Modifier.size(l3r3Size)
                    )
                    AnalogStick(
                        size = stickSize,
                        accentColor = SpiderColors.AccentBlue,
                        label = "L",
                        onMove = onLeftStick
                    )
                }

                // --- UPPER RIGHT: Glowing WEB STRIKE / ATTACK / DODGE / JUMP diamond ---
                FaceButtonCluster(
                    buttonSize = faceBtnSize,
                    spread = faceSpread,
                    playStationSymbols = ps,
                    showHints = showHints,
                    hints = hints,
                    onButtonChange = onButton,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 10.dp, top = 2.dp)
                )

                // --- LOWER RIGHT: LARGE Right Analog Joystick beside R3 circle ---
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 2.dp, bottom = 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnalogStick(
                        size = stickSize,
                        accentColor = SpiderColors.AccentRed,
                        label = "R",
                        onMove = onRightStick
                    )
                    MultiTouchButton(
                        label = "R3",
                        accentColor = SpiderColors.AccentRed,
                        shape = CircleShape,
                        fontSizeSp = 13,
                        borderWidthDp = 1.6.dp,
                        onPressedChange = { onButton("R3", it) },
                        modifier = Modifier.size(l3r3Size)
                    )
                }
            }
        }

        // Slide-over Combos Reference Card
        if (showCombosOverlay) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x99000000))
                    .clickable { showCombosOverlay = false },
                contentAlignment = Alignment.CenterEnd
            ) {
                Column(
                    modifier = Modifier
                        .width(264.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xF50B0E17))
                        .border(1.5.dp, SpiderColors.AccentRed.copy(alpha = 0.85f), RoundedCornerShape(16.dp))
                        .clickable(enabled = false) {}
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "COMBOS",
                            color = SpiderColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.5.sp
                        )
                        IconButton(
                            onClick = { showCombosOverlay = false },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = SpiderColors.TextSecondary)
                        }
                    }
                    HorizontalDivider(color = SpiderColors.AccentRed.copy(alpha = 0.45f), modifier = Modifier.padding(vertical = 6.dp))

                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ControllerProfiles.MILES_COMBOS.forEach { combo ->
                            Column {
                                Text(
                                    text = combo.name,
                                    color = SpiderColors.TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = combo.buttons,
                                    color = SpiderColors.AccentRed,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                HorizontalDivider(
                                    color = SpiderColors.BorderSubtle,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDisconnectConfirm) {
        AlertDialog(
            onDismissRequest = { showDisconnectConfirm = false },
            containerColor = SpiderColors.SurfaceCard,
            titleContentColor = SpiderColors.TextPrimary,
            textContentColor = SpiderColors.TextSecondary,
            title = { Text("Disconnect Controller?") },
            text = { Text("All currently held buttons and sticks will be released safely on your PC.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDisconnectConfirm = false
                        onDisconnect()
                    }
                ) {
                    Text("DISCONNECT", color = SpiderColors.AccentRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisconnectConfirm = false }) {
                    Text("CANCEL", color = SpiderColors.TextSecondary)
                }
            }
        )
    }
}
