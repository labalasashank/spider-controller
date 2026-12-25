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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.spidercontroller.app.ui.theme.SpiderColors
import kotlin.math.abs

/**
 * Futuristic glowing four-way D-pad with 4 separate neon-blue arrow caps
 * pointing toward the center (matching the reference design), while keeping
 * smooth slide & diagonal multi-touch tracking.
 */
@Composable
fun DPad(
    size: Dp = 122.dp,
    accentColor: Color = SpiderColors.AccentBlue,
    onDirectionChange: (up: Boolean, down: Boolean, left: Boolean, right: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val callback by rememberUpdatedState(onDirectionChange)
    var up by remember { mutableStateOf(false) }
    var down by remember { mutableStateOf(false) }
    var left by remember { mutableStateOf(false) }
    var right by remember { mutableStateOf(false) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    fun updateFromOffset(pos: Offset) {
        val w = boxSize.width.toFloat().coerceAtLeast(1f)
        val h = boxSize.height.toFloat().coerceAtLeast(1f)
        val nx = (pos.x - w / 2f) / (w / 2f)
        val ny = (pos.y - h / 2f) / (h / 2f)
        val dead = 0.20f
        val nextUp = ny < -dead && abs(ny) >= abs(nx) * 0.45f
        val nextDown = ny > dead && abs(ny) >= abs(nx) * 0.45f
        val nextLeft = nx < -dead && abs(nx) >= abs(ny) * 0.45f
        val nextRight = nx > dead && abs(nx) >= abs(ny) * 0.45f
        if (nextUp != up || nextDown != down || nextLeft != left || nextRight != right) {
            up = nextUp; down = nextDown; left = nextLeft; right = nextRight
            callback(up, down, left, right)
        }
    }

    fun clearAll() {
        if (up || down || left || right) {
            up = false; down = false; left = false; right = false
            callback(false, false, false, false)
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .onSizeChanged { boxSize = it }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var activeId: PointerId? = null
                    while (true) {
                        val event = awaitPointerEvent()
                        if (activeId == null) {
                            val d = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                            if (d != null) {
                                activeId = d.id
                                updateFromOffset(d.position)
                                d.consume()
                            }
                        } else {
                            val tracked = event.changes.firstOrNull { it.id == activeId }
                            if (tracked == null || !tracked.pressed) {
                                activeId = null
                                clearAll()
                                tracked?.consume()
                            } else {
                                updateFromOffset(tracked.position)
                                tracked.consume()
                            }
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val s = this.size.minDimension
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f

            // Dimensions for DualSense-style separate pointed directional petals
            val outerEdge = s * 0.47f
            val innerTip = s * 0.11f
            val shoulderDist = s * 0.23f
            val halfW = s * 0.145f

            fun drawPetal(path: Path, tipX: Float, tipY: Float, active: Boolean) {
                val fillBrush = Brush.radialGradient(
                    colors = if (active) {
                        listOf(accentColor.copy(alpha = 0.55f), Color(0xFF0A1D35))
                    } else {
                        listOf(Color(0xFF141E30), Color(0xFF080C15))
                    },
                    center = Offset(tipX, tipY),
                    radius = s * 0.34f
                )
                // Soft outer neon glow
                drawPath(
                    path = path,
                    color = accentColor.copy(alpha = if (active) 0.55f else 0.24f),
                    style = Stroke(width = 5.dp.toPx(), join = StrokeJoin.Round)
                )
                drawPath(path = path, brush = fillBrush)
                drawPath(
                    path = path,
                    color = if (active) Color(0xFF9BE1FF) else accentColor.copy(alpha = 0.9f),
                    style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round)
                )
            }

            fun drawTriangleArrow(ax: Float, ay: Float, dx: Float, dy: Float, active: Boolean) {
                val tri = s * 0.065f
                val arrow = Path().apply {
                    moveTo(ax + dx * tri, ay + dy * tri)
                    lineTo(ax - dy * tri * 0.9f - dx * tri * 0.65f, ay + dx * tri * 0.9f - dy * tri * 0.65f)
                    lineTo(ax + dy * tri * 0.9f - dx * tri * 0.65f, ay - dx * tri * 0.9f - dy * tri * 0.65f)
                    close()
                }
                drawPath(arrow, color = if (active) Color.White else Color(0xFFE8F3FF))
            }

            // UP petal
            val upPath = Path().apply {
                moveTo(cx, cy - innerTip)
                lineTo(cx - halfW, cy - shoulderDist)
                lineTo(cx - halfW, cy - outerEdge)
                lineTo(cx + halfW, cy - outerEdge)
                lineTo(cx + halfW, cy - shoulderDist)
                close()
            }
            drawPetal(upPath, cx, cy - outerEdge * 0.7f, up)
            drawTriangleArrow(cx, cy - s * 0.33f, 0f, -1f, up)

            // DOWN petal
            val downPath = Path().apply {
                moveTo(cx, cy + innerTip)
                lineTo(cx - halfW, cy + shoulderDist)
                lineTo(cx - halfW, cy + outerEdge)
                lineTo(cx + halfW, cy + outerEdge)
                lineTo(cx + halfW, cy + shoulderDist)
                close()
            }
            drawPetal(downPath, cx, cy + outerEdge * 0.7f, down)
            drawTriangleArrow(cx, cy + s * 0.33f, 0f, 1f, down)

            // LEFT petal
            val leftPath = Path().apply {
                moveTo(cx - innerTip, cy)
                lineTo(cx - shoulderDist, cy - halfW)
                lineTo(cx - outerEdge, cy - halfW)
                lineTo(cx - outerEdge, cy + halfW)
                lineTo(cx - shoulderDist, cy + halfW)
                close()
            }
            drawPetal(leftPath, cx - outerEdge * 0.7f, cy, left)
            drawTriangleArrow(cx - s * 0.33f, cy, -1f, 0f, left)

            // RIGHT petal
            val rightPath = Path().apply {
                moveTo(cx + innerTip, cy)
                lineTo(cx + shoulderDist, cy - halfW)
                lineTo(cx + outerEdge, cy - halfW)
                lineTo(cx + outerEdge, cy + halfW)
                lineTo(cx + shoulderDist, cy + halfW)
                close()
            }
            drawPetal(rightPath, cx + outerEdge * 0.7f, cy, right)
            drawTriangleArrow(cx + s * 0.33f, cy, 1f, 0f, right)
        }
    }
}
