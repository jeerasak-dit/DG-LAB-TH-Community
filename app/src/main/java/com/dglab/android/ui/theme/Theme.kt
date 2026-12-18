package com.dglab.android.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Light Palette
val LightBg = Color(0xFFF8FAFC)
val LightCard = Color(0xFFFFFFFF)
val LightBorder = Color(0xFFE2E8F0)
val LightSurfaceVar = Color(0xFFF1F5F9)
val LightTextPrimary = Color(0xFF0F172A)
val LightTextSecondary = Color(0xFF64748B)

// Pure OLED Black Dark Palette (#000000)
val DarkBg = Color(0xFF000000)
val DarkCard = Color(0xFF0B0E14)
val DarkBorder = Color(0xFF202736)
val DarkSurfaceVar = Color(0xFF141923)
val DarkTextPrimary = Color(0xFFF1F5F9)
val DarkTextSecondary = Color(0xFF94A3B8)

// Shared Brand Accents
val TopBarDarkBg = Color(0xFF000000)
val TealAccent = Color(0xFF0D9488)
val TealAccentBright = Color(0xFF2DD4BF)
val BlueChannelB = Color(0xFF2563EB)
val BlueChannelBBright = Color(0xFF60A5FA)
val AmberPause = Color(0xFFD97706)
val CrimsonStop = Color(0xFFDC2626)
val GoldBorder = Color(0xFFCA8A04)
val GoldText = Color(0xFFFDE047)

val AmberWarnBgLight = Color(0xFFFEF3C7)
val AmberWarnTextLight = Color(0xFF92400E)
val AmberWarnBgDark = Color(0xFF291C04)
val AmberWarnTextDark = Color(0xFFFCD34D)

private val LightColors = lightColorScheme(
    primary = LightTextPrimary,
    onPrimary = Color.White,
    secondary = TealAccent,
    onSecondary = Color.White,
    tertiary = BlueChannelB,
    onTertiary = Color.White,
    error = CrimsonStop,
    onError = Color.White,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightCard,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVar,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    outlineVariant = LightBorder
)

private val DarkColors = darkColorScheme(
    primary = TealAccentBright,
    onPrimary = Color(0xFF042F2E),
    secondary = TealAccentBright,
    onSecondary = Color(0xFF042F2E),
    tertiary = BlueChannelBBright,
    onTertiary = Color(0xFF0B1F44),
    error = Color(0xFFEF4444),
    onError = Color.White,
    background = DarkBg,
    onBackground = DarkTextPrimary,
    surface = DarkCard,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVar,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkBorder,
    outlineVariant = DarkBorder
)

@Composable
fun DglabTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
