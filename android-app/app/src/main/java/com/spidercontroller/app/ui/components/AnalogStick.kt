package com.spidercontroller.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.spidercontroller.app.ui.theme.SpiderColors
import kotlin.math.hypot

/**
 * Large multi-touch analog joystick with neon double-ring bezel, subtle bloom,
 * cardinal tick marks, and sculpted dark-metallic dome (~44% of outer diameter).
 * Preserves independent pointerId tracking, 360-degree continuous values, and
 * immediate return to (0, 0) on release/cancel.
 */
@Composable
fun AnalogStick(
    size: Dp = 168.dp,
    accentColor: Color = SpiderColors.AccentBlue,
    label: String = "L",
    onMove: (x: Float, y: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentOnMove by rememberUpdatedState(onMove)
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    var isActive by remember { mutableStateOf(false) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = modifier
            .size(size)
            .onSizeChanged { boxSize = it }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var activePointerId: PointerId? = null
                    while (true) {
                        val event = awaitPointerEvent()
                        val w = boxSize.width.toFloat().coerceAtLeast(1f)
                        val h = boxSize.height.toFloat().coerceAtLeast(1f)
                        val center = Offset(w / 2f, h / 2f)
                        val maxRadius = (minOf(w, h) * 0.34f).coerceAtLeast(1f)

                        if (activePointerId == null) {
                            val down = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                            if (down != null) {
                                activePointerId = down.id
                                isActive = true
                                val raw = down.position - center
                                val dist = hypot(raw.x, raw.y)
                                val clamped = if (dist > maxRadius) raw * (maxRadius / dist) else raw
                                knobOffset = clamped
                                currentOnMove(clamped.x / maxRadius, clamped.y / maxRadius)
                                down.consume()
                            }
                        } else {
                            val tracked = event.changes.firstOrNull { it.id == activePointerId }
                            if (tracked == null || !tracked.pressed) {
                                activePointerId = null
                                isActive = false
                                knobOffset = Offset.Zero
                                currentOnMove(0f, 0f)
                                tracked?.consume()
                            } else {
                                val raw = tracked.position - center
                                val dist = hypot(raw.x, raw.y)
                                val clamped = if (dist > maxRadius) raw * (maxRadius / dist) else raw
                                knobOffset = clamped
                                currentOnMove(clamped.x / maxRadius, clamped.y / maxRadius)
                                tracked.consume()
                            }
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val outerRing = this.size.minDimension * 0.44f
            // Thumb dome = ~44% of outer ring diameter
            val knobRadius = outerRing * 0.44f

            // Ambient neon outer bloom
            val glowAlpha = if (isActive) 0.42f else 0.24f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = glowAlpha),
                        accentColor.copy(alpha = glowAlpha * 0.35f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = outerRing * 1.18f
                ),
                radius = outerRing * 1.18f,
                center = center
            )

            // Recessed dark dish well
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF0B101B),
                        Color(0xFF05070D)
                    ),
                    center = center,
                    radius = outerRing
                ),
                radius = outerRing,
                center = center
            )

            // Inner subtle neon dish glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Transparent,
                        accentColor.copy(alpha = if (isActive) 0.28f else 0.14f)
                    ),
                    center = center,
                    radius = outerRing
                ),
                radius = outerRing,
                center = center
            )

            // Outer thick glowing rim (halo + crisp core)
            drawCircle(
                color = accentColor.copy(alpha = if (isActive) 0.50f else 0.28f),
                radius = outerRing,
                center = center,
                style = Stroke(width = 7.dp.toPx())
            )
            drawCircle(
                color = accentColor.copy(alpha = if (isActive) 1.0f else 0.88f),
                radius = outerRing,
                center = center,
                style = Stroke(width = 2.4.dp.toPx())
            )
            // Secondary subtle hairline inner bezel ring
            drawCircle(
                color = Color.White.copy(alpha = 0.22f),
                radius = outerRing * 0.91f,
                center = center,
                style = Stroke(width = 0.8.dp.toPx())
            )

            // Four cardinal precision tick marks
            val tickOuter = outerRing * 0.96f
            val tickInner = outerRing * 0.82f
            val tickColor = Color(0xFFB4C3DE).copy(alpha = 0.55f)
            val tickW = 1.6.dp.toPx()
            drawLine(tickColor, Offset(center.x, center.y - tickOuter), Offset(center.x, center.y - tickInner), tickW)
            drawLine(tickColor, Offset(center.x, center.y + tickOuter), Offset(center.x, center.y + tickInner), tickW)
            drawLine(tickColor, Offset(center.x - tickOuter, center.y), Offset(center.x - tickInner, center.y), tickW)
            drawLine(tickColor, Offset(center.x + tickOuter, center.y), Offset(center.x + tickInner, center.y), tickW)

            // Soft drop shadow under thumbstick dome
            val knobCenter = center + knobOffset
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
                    center = knobCenter + Offset(0f, knobRadius * 0.22f),
                    radius = knobRadius * 1.25f
                ),
                radius = knobRadius * 1.25f,
                center = knobCenter + Offset(0f, knobRadius * 0.22f)
            )

            // Sculpted dark metallic thumbstick dome
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        if (isActive) Color(0xFF475573) else Color(0xFF39445E),
                        if (isActive) Color(0xFF232B3E) else Color(0xFF1A202F),
                        Color(0xFF0A0D14)
                    ),
                    center = knobCenter - Offset(knobRadius * 0.26f, knobRadius * 0.30f),
                    radius = knobRadius * 1.45f
                ),
                radius = knobRadius,
                center = knobCenter
            )

            // Crisp dome rim highlight
            drawCircle(
                color = if (isActive) accentColor.copy(alpha = 0.90f) else Color(0xFF7B8AA8).copy(alpha = 0.55f),
                radius = knobRadius,
                center = knobCenter,
                style = Stroke(width = if (isActive) 2.dp.toPx() else 1.2.dp.toPx())
            )
            // Top subtle specular sheen
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.20f), Color.Transparent),
                    center = knobCenter - Offset(knobRadius * 0.22f, knobRadius * 0.28f),
                    radius = knobRadius * 0.65f
                ),
                radius = knobRadius * 0.65f,
                center = knobCenter - Offset(knobRadius * 0.22f, knobRadius * 0.28f)
            )
        }
    }
}
