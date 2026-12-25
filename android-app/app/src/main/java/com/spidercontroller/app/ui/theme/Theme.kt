package com.spidercontroller.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object SpiderColors {
    val Background = Color(0xFF04060B)
    val BackgroundElevated = Color(0xFF0D111B)
    val SurfaceCard = Color(0xFF101521)
    val SurfaceGlass = Color(0xCC0C111C)
    val SurfacePressed = Color(0xF01C2538)
    val BorderSubtle = Color(0xFF283247)

    // Reference neon gaming accents
    val AccentBlue = Color(0xFF00A8FF)
    val AccentBlueGlow = Color(0x6600A8FF)
    val AccentRed = Color(0xFFFF1E42)
    val AccentRedGlow = Color(0x66FF1E42)

    val StatusConnected = Color(0xFF00E676)
    val StatusConnecting = Color(0xFFFFAB00)
    val StatusError = Color(0xFFFF3B5C)

    val TextPrimary = Color(0xFFF5F8FF)
    val TextSecondary = Color(0xFFA8B4C9)
    val TextMuted = Color(0xFF6B778F)

    // Face button neon colors matching reference image
    val ButtonTriangle = Color(0xFF00E676)  // △ WEB STRIKE (neon green)
    val ButtonSquare = Color(0xFFC026D3)    // □ ATTACK (neon purple)
    val ButtonCircle = Color(0xFFFF1E42)    // ○ DODGE (neon red)
    val ButtonCross = Color(0xFF00A8FF)     // ✕ JUMP (neon blue)
    val HealGreen = Color(0xFF00E676)
}

private val SpiderDarkColorScheme = darkColorScheme(
    primary = SpiderColors.AccentRed,
    secondary = SpiderColors.AccentBlue,
    background = SpiderColors.Background,
    surface = SpiderColors.SurfaceCard,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = SpiderColors.TextPrimary,
    onSurface = SpiderColors.TextPrimary
)

@Composable
fun SpiderControllerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SpiderDarkColorScheme,
        content = content
    )
}
