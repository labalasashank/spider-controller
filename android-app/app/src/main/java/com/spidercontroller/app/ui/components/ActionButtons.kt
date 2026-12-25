package com.spidercontroller.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spidercontroller.app.ui.theme.SpiderColors

/**
 * Glowing neon multi-touch press button that tracks its own pointerId independently.
 * Safe for holding multiple controls simultaneously alongside sticks and triggers.
 */
@Composable
fun MultiTouchButton(
    label: String,
    hint: String? = null,
    accentColor: Color = SpiderColors.AccentBlue,
    shape: Shape = CircleShape,
    onPressedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    fontSizeSp: Int = 14,
    fillBrush: Brush? = null,
    borderWidthDp: Dp = 1.6.dp,
    customContent: (@Composable (pressed: Boolean, color: Color) -> Unit)? = null
) {
    val callback by rememberUpdatedState(onPressedChange)
    var pressed by remember { mutableStateOf(false) }

    val baseBrush = fillBrush ?: Brush.radialGradient(
        colors = listOf(Color(0xFF151C2B), Color(0xFF070A12))
    )

    Box(
        modifier = modifier
            .shadow(
                elevation = if (pressed) 12.dp else 5.dp,
                shape = shape,
                ambientColor = accentColor,
                spotColor = accentColor
            )
            .clip(shape)
            .background(
                if (pressed) {
                    Brush.radialGradient(
                        colors = listOf(accentColor.copy(alpha = 0.55f), accentColor.copy(alpha = 0.22f))
                    )
                } else {
                    baseBrush
                }
            )
            .border(
                width = if (pressed) 2.4.dp else borderWidthDp,
                color = if (pressed) Color.White.copy(alpha = 0.92f) else accentColor.copy(alpha = 0.88f),
                shape = shape
            )
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var activeId: PointerId? = null
                    while (true) {
                        val event = awaitPointerEvent()
                        if (activeId == null) {
                            val d = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                            if (d != null) {
                                activeId = d.id
                                pressed = true
                                callback(true)
                                d.consume()
                            }
                        } else {
                            val tracked = event.changes.firstOrNull { it.id == activeId }
                            if (tracked == null || !tracked.pressed) {
                                activeId = null
                                pressed = false
                                callback(false)
                                tracked?.consume()
                            } else {
                                tracked.consume()
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (customContent != null) {
            customContent(pressed, if (pressed) Color.White else accentColor)
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = fontSizeSp.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                if (!hint.isNullOrBlank()) {
                    Text(
                        text = hint,
                        color = if (pressed) Color.White else SpiderColors.TextSecondary,
                        fontSize = 7.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.3.sp,
                        lineHeight = 8.sp
                    )
                }
            }
        }
    }
}

@Composable
fun PlayStationGlyph(symbol: String, color: Color, sizeDp: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(sizeDp)) {
        val stroke = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height
        val pad = w * 0.14f
        when (symbol) {
            "Y" -> { // Triangle △
                val p = Path().apply {
                    moveTo(w / 2f, pad)
                    lineTo(w - pad, h - pad)
                    lineTo(pad, h - pad)
                    close()
                }
                drawPath(p, color = color, style = stroke)
            }
            "B" -> { // Circle ○
                drawCircle(color = color, radius = (w / 2f) - pad, style = stroke)
            }
            "A" -> { // Cross ✕
                drawLine(color, Offset(pad, pad), Offset(w - pad, h - pad), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(w - pad, pad), Offset(pad, h - pad), strokeWidth = stroke.width, cap = StrokeCap.Round)
            }
            "X" -> { // Square □
                drawRect(
                    color = color,
                    topLeft = Offset(pad, pad),
                    size = Size(w - pad * 2, h - pad * 2),
                    style = stroke
                )
            }
        }
    }
}

@Composable
fun ShoulderButton(
    label: String,
    hint: String? = null,
    accentColor: Color = SpiderColors.AccentBlue,
    width: Dp = 112.dp,
    height: Dp = 42.dp,
    onPressedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    MultiTouchButton(
        label = label,
        hint = hint,
        accentColor = accentColor,
        shape = RoundedCornerShape(14.dp),
        onPressedChange = onPressedChange,
        fontSizeSp = 13,
        fillBrush = Brush.verticalGradient(
            colors = listOf(Color(0xFF151C2B), Color(0xFF0A0E17))
        ),
        modifier = modifier.width(width).height(height)
    )
}

@Composable
fun HealPillButton(
    width: Dp = 94.dp,
    height: Dp = 30.dp,
    onPressedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    MultiTouchButton(
        label = "HEAL",
        accentColor = SpiderColors.HealGreen,
        shape = RoundedCornerShape(50),
        onPressedChange = onPressedChange,
        borderWidthDp = 1.2.dp,
        fillBrush = Brush.verticalGradient(
            colors = listOf(Color(0xFF161D2A), Color(0xFF090D16))
        ),
        customContent = { _, _ ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Canvas(modifier = Modifier.size(11.dp)) {
                    val strokeW = 3.dp.toPx()
                    drawLine(
                        color = SpiderColors.HealGreen,
                        start = Offset(size.width / 2f, 0f),
                        end = Offset(size.width / 2f, size.height),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Butt
                    )
                    drawLine(
                        color = SpiderColors.HealGreen,
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Butt
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "HEAL",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp
                )
            }
        },
        modifier = modifier.width(width).height(height)
    )
}

/**
 * Glowing neon face-button diamond matching the reference image:
 *   Top    (Y): Green  △ WEB STRIKE
 *   Left   (X): Purple □ ATTACK
 *   Right  (B): Red    ○ DODGE
 *   Bottom (A): Blue   ✕ JUMP
 */
@Composable
fun FaceButtonCluster(
    buttonSize: Dp = 58.dp,
    spread: Dp = 50.dp,
    playStationSymbols: Boolean = true,
    showHints: Boolean,
    hints: Map<String, String>,
    onButtonChange: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val clusterSize = spread * 2 + buttonSize
    val iconSize = (buttonSize.value * 0.31f).dp

    @Composable
    fun FaceBtn(
        protocol: String,
        actionLabel: String,
        color: Color,
        offsetX: Dp = 0.dp,
        offsetY: Dp = 0.dp
    ) {
        MultiTouchButton(
            label = protocol,
            accentColor = color,
            borderWidthDp = 1.9.dp,
            onPressedChange = { onButtonChange(protocol, it) },
            fillBrush = Brush.radialGradient(
                colors = listOf(color.copy(alpha = 0.24f), Color(0xFF0A0D16))
            ),
            customContent = { pressed, c ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (playStationSymbols) {
                        PlayStationGlyph(protocol, if (pressed) Color.White else c, iconSize)
                    } else {
                        Text(
                            text = protocol,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    if (showHints) {
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = actionLabel,
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 6.2.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.2.sp,
                            lineHeight = 7.sp
                        )
                    }
                }
            },
            modifier = Modifier
                .offset(x = offsetX, y = offsetY)
                .size(buttonSize)
        )
    }

    Box(modifier = modifier.size(clusterSize), contentAlignment = Alignment.Center) {
        FaceBtn("Y", hints["Y"] ?: "WEB STRIKE", SpiderColors.ButtonTriangle, offsetY = -spread)
        FaceBtn("X", hints["X"] ?: "ATTACK", SpiderColors.ButtonSquare, offsetX = -spread)
        FaceBtn("B", hints["B"] ?: "DODGE", SpiderColors.ButtonCircle, offsetX = spread)
        FaceBtn("A", hints["A"] ?: "JUMP", SpiderColors.ButtonCross, offsetY = spread)
    }
}
