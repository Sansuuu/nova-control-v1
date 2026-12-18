package com.novarestrain.gamepad.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object NovaColors {
    val Background = Color(0xFF0A0D14)
    val Surface = Color(0xFF131823)
    val SurfaceElevated = Color(0xFF1B2232)
    val Border = Color(0xFF2B354B)
    val TextPrimary = Color(0xFFEAF0FA)
    val TextSecondary = Color(0xFF8F9BB3)

    val XboxGreen = Color(0xFF107C10)
    val XboxAccent = Color(0xFF2ECC71)
    val PsBlue = Color(0xFF0070D1)
    val PsAccent = Color(0xFF4DA3FF)

    val FaceGreen = Color(0xFF2ECC71)
    val FaceRed = Color(0xFFE74C3C)
    val FaceBlue = Color(0xFF3498DB)
    val FaceYellow = Color(0xFFF1C40F)

    val PsCross = Color(0xFF6BA4FF)
    val PsCircle = Color(0xFFFF6B6B)
    val PsSquare = Color(0xFFD97BFF)
    val PsTriangle = Color(0xFF4EE1A0)
}

private val DarkColorScheme = darkColorScheme(
    primary = NovaColors.PsAccent,
    secondary = NovaColors.XboxAccent,
    background = NovaColors.Background,
    surface = NovaColors.Surface,
    onPrimary = Color.White,
    onSecondary = Color.Black,
    onBackground = NovaColors.TextPrimary,
    onSurface = NovaColors.TextPrimary,
)

@Composable
fun NovaRestrainTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        content = content,
    )
}
