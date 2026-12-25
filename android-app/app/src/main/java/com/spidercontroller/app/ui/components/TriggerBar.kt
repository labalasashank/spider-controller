package com.spidercontroller.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spidercontroller.app.ui.theme.SpiderColors

/**
 * Glowing neon rounded analog trigger (L2 / R2) outputting continuous 0.0 .. 1.0 values.
 * Supports smooth horizontal pressure sliding and crisp full-pull fill feedback.
 */
@Composable
fun AnalogTrigger(
    label: String,
    hint: String? = null,
    accentColor: Color = SpiderColors.AccentRed,
    invertHorizontalFill: Boolean = false,
    width: Dp = 128.dp,
    height: Dp = 42.dp,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentCallback by rememberUpdatedState(onValueChange)
    var value by remember { mutableFloatStateOf(0f) }
    var pxWidth by remember { mutableFloatStateOf(1f) }

    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .shadow(
                elevation = if (value > 0.05f) 10.dp else 4.dp,
                shape = shape,
                ambientColor = accentColor,
                spotColor = accentColor
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF151C2B), Color(0xFF0A0E17))
                )
            )
            .border(
                width = if (value > 0.05f) 2.2.dp else 1.6.dp,
                color = if (value > 0.05f) accentColor else accentColor.copy(alpha = 0.85f),
                shape = shape
            )
            .onSizeChanged { pxWidth = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(invertHorizontalFill) {
                awaitPointerEventScope {
                    var activeId: PointerId? = null
                    while (true) {
                        val event = awaitPointerEvent()
                        fun calcValue(posX: Float): Float {
                            val norm = (posX / pxWidth).coerceIn(0f, 1f)
                            val directed = if (invertHorizontalFill) norm else (1f - norm)
                            return (directed * 1.15f).coerceIn(0.15f, 1f)
                        }

                        if (activeId == null) {
                            val down = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                            if (down != null) {
                                activeId = down.id
                                val next = calcValue(down.position.x)
                                value = next
                                currentCallback(next)
                                down.consume()
                            }
                        } else {
                            val tracked = event.changes.firstOrNull { it.id == activeId }
                            if (tracked == null || !tracked.pressed) {
                                activeId = null
                                value = 0f
                                currentCallback(0f)
                                tracked?.consume()
                            } else {
                                val next = calcValue(tracked.position.x)
                                value = next
                                currentCallback(next)
                                tracked.consume()
                            }
                        }
                    }
                }
            },
        contentAlignment = if (invertHorizontalFill) Alignment.CenterStart else Alignment.CenterEnd
    ) {
        if (value > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(value)
                    .background(
                        Brush.horizontalGradient(
                            if (invertHorizontalFill) {
                                listOf(accentColor.copy(alpha = 0.72f), accentColor.copy(alpha = 0.25f))
                            } else {
                                listOf(accentColor.copy(alpha = 0.25f), accentColor.copy(alpha = 0.72f))
                            }
                        )
                    )
            )
        }

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (value > 0.05f) "$label ${(value * 100).toInt()}%" else label,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold
            )
            if (!hint.isNullOrBlank()) {
                Text(
                    text = hint,
                    color = if (value > 0.05f) Color.White else SpiderColors.TextSecondary,
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.4.sp
                )
            }
        }
    }
}
