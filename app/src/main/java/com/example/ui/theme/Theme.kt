package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.data.model.ThemeStyle

@Immutable
data class MimoPalette(
    val isAurora: Boolean,
    val canvasBackground: Color,
    val drawerBackground: Color,
    val cardSurface: Color,
    val cardElevated: Color,
    val subtleBorder: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val mutedText: Color,
    val userBubbleBg: Color,
    val userBubbleText: Color,
    val glassFill: Color,
    val glassBorder: Color,
    val accentBlue: Color,
    val accentCyan: Color,
    val barSurface: Color,
    val barBorder: Color,
    val activeTabPill: Color,
    val composerStart: Color,
    val composerMid: Color,
    val composerEnd: Color
)

val NoirPalette = MimoPalette(
    isAurora = false,
    canvasBackground = MimoBlack,
    drawerBackground = Color(0xFF090A0D),
    cardSurface = MimoCardSurface,
    cardElevated = Color(0xFF191B21),
    subtleBorder = MimoCardBorder,
    primaryText = MimoTextPrimary,
    secondaryText = MimoTextSecondary,
    mutedText = MimoTextMuted,
    userBubbleBg = Color(0xFF1E2026),
    userBubbleText = MimoTextPrimary,
    glassFill = Color(0x20FFFFFF),
    glassBorder = Color(0x28FFFFFF),
    accentBlue = MimoAccentBlue,
    accentCyan = MimoAccentCyan,
    barSurface = MimoBarSurface,
    barBorder = MimoBarBorder,
    activeTabPill = MimoTabActivePill,
    composerStart = Color(0xFF17181B),
    composerMid = Color(0xFF17181B),
    composerEnd = Color(0xFF17181B)
)

val GraphitePalette = MimoPalette(
    isAurora = true,
    canvasBackground = Color(0xFF141517),
    drawerBackground = Color(0xFF101113),
    cardSurface = Color(0xFF1C1D20),
    cardElevated = Color(0xFF23252A),
    subtleBorder = Color(0xFF2B2D33),
    primaryText = MimoTextPrimary,
    secondaryText = Color(0xFFA0A5B0),
    mutedText = Color(0xFF6F7580),
    userBubbleBg = Color(0xFF26282E),
    userBubbleText = MimoTextPrimary,
    glassFill = Color(0x22FFFFFF),
    glassBorder = Color(0x2CFFFFFF),
    accentBlue = MimoAccentBlue,
    accentCyan = MimoAccentCyan,
    barSurface = Color(0xFF1B1C20),
    barBorder = Color(0xFF2B2D34),
    activeTabPill = Color(0xFF2B2D34),
    composerStart = Color(0xFF1D1E22),
    composerMid = Color(0xFF1D1E22),
    composerEnd = Color(0xFF1D1E22)
)

val LocalMimoPalette = staticCompositionLocalOf { NoirPalette }

private val NoirColorScheme = darkColorScheme(
    primary = Color.White,
    onPrimary = MimoBlack,
    primaryContainer = MimoTabActivePill,
    onPrimaryContainer = MimoTextPrimary,
    secondary = Color(0xFFD0D4DC),
    onSecondary = Color(0xFF111215),
    tertiary = MimoAccentBlue,
    onTertiary = Color.White,
    background = MimoBlack,
    onBackground = MimoTextPrimary,
    surface = MimoBarSurface,
    onSurface = MimoTextPrimary,
    surfaceVariant = MimoCardSurface,
    onSurfaceVariant = MimoTextSecondary,
    outline = MimoCardBorder,
    error = ErrorSoftRed,
    onError = Color(0xFF2B0A0D)
)

private val GraphiteColorScheme = darkColorScheme(
    primary = Color.White,
    onPrimary = Color(0xFF111214),
    primaryContainer = Color(0xFF2B2D34),
    onPrimaryContainer = MimoTextPrimary,
    secondary = Color(0xFFC5CAD3),
    onSecondary = Color(0xFF121316),
    tertiary = MimoAccentBlue,
    onTertiary = Color.White,
    background = Color(0xFF141517),
    onBackground = MimoTextPrimary,
    surface = Color(0xFF1B1C20),
    onSurface = MimoTextPrimary,
    surfaceVariant = Color(0xFF1C1D20),
    onSurfaceVariant = Color(0xFFA0A5B0),
    outline = Color(0xFF2B2D33),
    error = ErrorSoftRed,
    onError = Color(0xFF2B0A0D)
)

@Composable
fun MimoTheme(
    themeStyle: ThemeStyle = ThemeStyle.OBSIDIAN,
    content: @Composable () -> Unit
) {
    val palette = if (themeStyle == ThemeStyle.OBSIDIAN) NoirPalette else GraphitePalette
    val colorScheme = if (themeStyle == ThemeStyle.OBSIDIAN) NoirColorScheme else GraphiteColorScheme

    CompositionLocalProvider(LocalMimoPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MimoTypography,
            content = content
        )
    }
}
