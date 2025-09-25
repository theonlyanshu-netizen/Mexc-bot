package com.mexc.deskbot.mexc

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Typography
import androidx.compose.material3.Shapes

private val Primary = Color(0xFF22C55E)   // green
private val Secondary = Color(0xFF60A5FA) // blue
private val Tertiary = Color(0xFFF59E0B)  // amber
private val Error = Color(0xFFEF4444)

private val Bg = Color(0xFF0B1220)           // page background
private val SurfaceDark = Color(0xFF0F172A)  // cards/toolbars
private val SurfaceVariantDark = Color(0xFF1F2937)

private val OnBg = Color(0xFFE5E7EB)         // main text
private val OnSurface = Color(0xFFCBD5E1)    // secondary text
private val Outline = Color(0xFF374151)

private val DarkScheme = darkColorScheme(
    primary = Primary,
    onPrimary = Color.Black,
    secondary = Secondary,
    onSecondary = Color.Black,
    tertiary = Tertiary,
    error = Error,
    background = Bg,
    onBackground = OnBg,
    surface = SurfaceDark,
    onSurface = OnSurface,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurface,
    outline = Outline
)

@Composable
fun TradeBotTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkScheme,
        typography = Typography(),
        shapes = Shapes(),
        content = content
    )
}
