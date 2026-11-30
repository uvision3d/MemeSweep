package com.uvision3d.memesweep.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * iOS-inspirierte Farben (Apple Human Interface Guidelines: System- und Grouped-Farben),
 * jeweils für hell und dunkel. Bewusst ohne Material-You-Dynamik – einheitlicher, ruhiger Look.
 */
@Immutable
data class IosColors(
    /** Seitenhintergrund (grouped background). */
    val background: Color,
    /** Karten & Listen-Gruppen (secondary grouped background). */
    val card: Color,
    /** Erhöhte Flächen in Karten (tertiary). */
    val elevated: Color,
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val separator: Color,
    /** Neutrale Füllung (Pillen, inaktive Buttons). */
    val fill: Color,
    val blue: Color,
    val red: Color,
    val green: Color,
    val orange: Color,
)

private val Light = IosColors(
    background = Color(0xFFF2F2F7),
    card = Color(0xFFFFFFFF),
    elevated = Color(0xFFF2F2F7),
    label = Color(0xFF000000),
    secondaryLabel = Color(0x993C3C43),
    tertiaryLabel = Color(0x4D3C3C43),
    separator = Color(0x4A3C3C43),
    fill = Color(0x1F787880),
    blue = Color(0xFF007AFF),
    red = Color(0xFFFF3B30),
    green = Color(0xFF34C759),
    orange = Color(0xFFFF9500),
)

private val Dark = IosColors(
    background = Color(0xFF000000),
    card = Color(0xFF1C1C1E),
    elevated = Color(0xFF2C2C2E),
    label = Color(0xFFFFFFFF),
    secondaryLabel = Color(0x99EBEBF5),
    tertiaryLabel = Color(0x4DEBEBF5),
    separator = Color(0xA6545458),
    fill = Color(0x3D767680),
    blue = Color(0xFF0A84FF),
    red = Color(0xFFFF453A),
    green = Color(0xFF30D158),
    orange = Color(0xFFFF9F0A),
)

val LocalIos = staticCompositionLocalOf { Light }

/** Kurzer Zugriff: `Ios.colors.blue` usw. */
object Ios {
    val colors: IosColors
        @Composable get() = LocalIos.current
}

/** iOS-Textstile (SF-Größen: Large Title 34, Title 22, Headline 17 semibold, Body 17, Footnote 13 …). */
private val IosTypography = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, lineHeight = 41.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.3.sp),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun MemeSweepTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val c = if (dark) Dark else Light
    // Material-Komponenten (Slider, Switch, Sheets …) übernehmen die iOS-Farben.
    val scheme = if (dark) {
        darkColorScheme(
            primary = c.blue, onPrimary = Color.White,
            secondary = c.green, onSecondary = Color.White,
            error = c.red, onError = Color.White,
            background = c.background, onBackground = c.label,
            surface = c.card, onSurface = c.label,
            surfaceVariant = c.elevated, onSurfaceVariant = c.secondaryLabel,
            surfaceContainer = c.card, surfaceContainerLow = c.card, surfaceContainerHigh = c.elevated,
            surfaceContainerHighest = c.elevated, surfaceContainerLowest = c.background,
            outline = c.separator, outlineVariant = c.separator,
            primaryContainer = c.blue.copy(alpha = 0.2f), onPrimaryContainer = c.label,
            secondaryContainer = c.fill, onSecondaryContainer = c.label,
        )
    } else {
        lightColorScheme(
            primary = c.blue, onPrimary = Color.White,
            secondary = c.green, onSecondary = Color.White,
            error = c.red, onError = Color.White,
            background = c.background, onBackground = c.label,
            surface = c.card, onSurface = c.label,
            surfaceVariant = c.elevated, onSurfaceVariant = c.secondaryLabel,
            surfaceContainer = c.card, surfaceContainerLow = c.card, surfaceContainerHigh = c.elevated,
            surfaceContainerHighest = c.elevated, surfaceContainerLowest = c.background,
            outline = c.separator, outlineVariant = c.separator,
            primaryContainer = c.blue.copy(alpha = 0.12f), onPrimaryContainer = c.label,
            secondaryContainer = c.fill, onSecondaryContainer = c.label,
        )
    }
    CompositionLocalProvider(LocalIos provides c) {
        MaterialTheme(colorScheme = scheme, typography = IosTypography, content = content)
    }
}
