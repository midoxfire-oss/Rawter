package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

@Immutable
data class StatusColors(
    val online: Color,
    val onlineContainer: Color,
    val warn: Color,
    val warnContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val surfaceHigh: Color,
)

val LocalStatusColors = staticCompositionLocalOf {
    StatusColors(
        online = EmeraldAccentDark,
        onlineContainer = EmeraldContainerDark,
        warn = AmberWarnDark,
        warnContainer = AmberContainerDark,
        danger = CoralErrorDark,
        dangerContainer = CoralContainerDark,
        surfaceHigh = DarkSurfaceHigh,
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = CyanPrimaryDark,
    onPrimary = Color(0xFF042029),
    primaryContainer = CyanContainerDark,
    onPrimaryContainer = OnCyanContainerDark,
    secondary = EmeraldAccentDark,
    onSecondary = Color(0xFF042117),
    secondaryContainer = EmeraldContainerDark,
    onSecondaryContainer = Color(0xFFA7F3D0),
    tertiary = AmberWarnDark,
    onTertiary = Color(0xFF2B1A00),
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = Color(0xFFFDE68A),
    error = CoralErrorDark,
    onError = Color(0xFF2F0808),
    errorContainer = CoralContainerDark,
    onErrorContainer = Color(0xFFFECACA),
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkSurfaceHigh,
)

private val LightColorScheme = lightColorScheme(
    primary = CyanPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = CyanContainerLight,
    onPrimaryContainer = OnCyanContainerLight,
    secondary = EmeraldAccentLight,
    onSecondary = Color.White,
    secondaryContainer = EmeraldContainerLight,
    onSecondaryContainer = Color(0xFF064E3B),
    tertiary = AmberWarnLight,
    onTertiary = Color.White,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = Color(0xFF78350F),
    error = CoralErrorLight,
    onError = Color.White,
    errorContainer = CoralContainerLight,
    onErrorContainer = Color(0xFF7F1D1D),
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnBackground,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightSurfaceHigh,
)

private val RouterProShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

enum class ThemeMode {
    DARK,
    LIGHT,
    SYSTEM,
}

@Composable
fun RouterProTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (isDark) DarkColorScheme else LightColorScheme
    val statusColors = if (isDark) {
        StatusColors(
            online = EmeraldAccentDark,
            onlineContainer = EmeraldContainerDark,
            warn = AmberWarnDark,
            warnContainer = AmberContainerDark,
            danger = CoralErrorDark,
            dangerContainer = CoralContainerDark,
            surfaceHigh = DarkSurfaceHigh,
        )
    } else {
        StatusColors(
            online = EmeraldAccentLight,
            onlineContainer = EmeraldContainerLight,
            warn = AmberWarnLight,
            warnContainer = AmberContainerLight,
            danger = CoralErrorLight,
            dangerContainer = CoralContainerLight,
            surfaceHigh = LightSurfaceHigh,
        )
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalStatusColors provides statusColors,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RouterProTypography,
            shapes = RouterProShapes,
            content = content,
        )
    }
}
