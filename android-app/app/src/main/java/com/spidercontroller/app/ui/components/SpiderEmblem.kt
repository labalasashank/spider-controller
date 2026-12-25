package com.spidercontroller.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import com.spidercontroller.app.ui.theme.SpiderColors

/**
 * Original glowing neon-red geometric arachnid-inspired emblem drawn in Compose Canvas.
 * No copyrighted artwork or logos.
 */
@Composable
fun SpiderEmblem(
    modifier: Modifier = Modifier,
    coreColor: Color = SpiderColors.AccentRed,
    ringColor: Color = SpiderColors.AccentBlue
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) * 0.46f

        // Subtle red energy aura behind emblem
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(coreColor.copy(alpha = 0.40f), coreColor.copy(alpha = 0.12f), Color.Transparent),
                center = Offset(cx, cy),
                radius = r * 1.15f
            ),
            radius = r * 1.15f,
            center = Offset(cx, cy)
        )

        // Sleek angular symmetric legs (4 pairs, sharp cyber style)
        val legW = r * 0.095f
        val legGlowW = r * 0.18f

        fun drawLegPair(pointsLeft: List<Offset>) {
            val leftPath = Path().apply {
                moveTo(pointsLeft[0].x, pointsLeft[0].y)
                for (i in 1 until pointsLeft.size) lineTo(pointsLeft[i].x, pointsLeft[i].y)
            }
            val rightPath = Path().apply {
                moveTo(2 * cx - pointsLeft[0].x, pointsLeft[0].y)
                for (i in 1 until pointsLeft.size) lineTo(2 * cx - pointsLeft[i].x, pointsLeft[i].y)
            }
            drawPath(leftPath, coreColor.copy(alpha = 0.28f), style = Stroke(legGlowW, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(rightPath, coreColor.copy(alpha = 0.28f), style = Stroke(legGlowW, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(leftPath, coreColor, style = Stroke(legW, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(rightPath, coreColor, style = Stroke(legW, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        // Upper pair sweeping high
        drawLegPair(
            listOf(
                Offset(cx - r * 0.14f, cy - r * 0.18f),
                Offset(cx - r * 0.48f, cy - r * 0.42f),
                Offset(cx - r * 0.34f, cy - r * 0.90f)
            )
        )
        // Upper-mid pair
        drawLegPair(
            listOf(
                Offset(cx - r * 0.18f, cy - r * 0.08f),
                Offset(cx - r * 0.68f, cy - r * 0.28f),
                Offset(cx - r * 0.56f, cy - r * 0.72f)
            )
        )
        // Lower-mid pair
        drawLegPair(
            listOf(
                Offset(cx - r * 0.18f, cy + r * 0.06f),
                Offset(cx - r * 0.68f, cy + r * 0.22f),
                Offset(cx - r * 0.58f, cy + r * 0.68f)
            )
        )
        // Lower pair sweeping down
        drawLegPair(
            listOf(
                Offset(cx - r * 0.12f, cy + r * 0.18f),
                Offset(cx - r * 0.48f, cy + r * 0.48f),
                Offset(cx - r * 0.34f, cy + r * 0.92f)
            )
        )

        // Central faceted head + thorax/abdomen
        val head = Path().apply {
            moveTo(cx, cy - r * 0.42f)
            lineTo(cx + r * 0.14f, cy - r * 0.20f)
            lineTo(cx, cy - r * 0.06f)
            lineTo(cx - r * 0.14f, cy - r * 0.20f)
            close()
        }
        val body = Path().apply {
            moveTo(cx, cy - r * 0.04f)
            lineTo(cx + r * 0.20f, cy + r * 0.22f)
            lineTo(cx, cy + r * 0.64f)
            lineTo(cx - r * 0.20f, cy + r * 0.22f)
            close()
        }
        drawPath(head, coreColor)
        drawPath(body, coreColor)
        // Subtle core highlight
        drawLine(
            color = Color(0xFFFF9AAD).copy(alpha = 0.75f),
            start = Offset(cx, cy + r * 0.04f),
            end = Offset(cx, cy + r * 0.44f),
            strokeWidth = r * 0.04f,
            cap = StrokeCap.Round
        )
    }
}
