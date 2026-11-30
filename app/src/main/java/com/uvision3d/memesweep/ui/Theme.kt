package com.uvision3d.memesweep.ui

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.uvision3d.memesweep.R

/**
 * Kash-Farben ("Fresh Teal"): frisches Teal als Marke, helles Grau als Hintergrund,
 * weiße Karten mit weichem Schatten. Rot nur für Trash/Löschen. Hell ist Standard, Dunkel folgt dem System.
 */
@Immutable
data class IosColors(
    /** Seitenhintergrund. */
    val background: Color,
    /** Karten. */
    val card: Color,
    /** Erhöhte Flächen (Dialoge, schwebende Leisten). */
    val elevated: Color,
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val separator: Color,
    /** Neutrale Füllung (inaktive Schalter, Platzhalter). */
    val fill: Color,
    /** Markenfarbe Teal: Auswahl, Häkchen, Schalter, aktive Tabs. */
    val accent: Color,
    /** Dunkleres Teal für Text auf hellem Teal-Grund. */
    val accentDark: Color,
    /** Teal-Tönung als Hintergrund (Buttons "Keep", Icon-Kacheln). */
    val accentTint: Color,
    /** Helles Mint (Ring & Balken im Kopfbereich). */
    val mint: Color,
    /** Keep 💚 = Teal. */
    val keep: Color,
    /** Trash 🗑️ = Rot. */
    val red: Color,
    val redTint: Color,
    val orange: Color,
    val headerTop: Color,
    val headerBottom: Color,
    /** Farbe des weichen Karten-Schattens. */
    val shadow: Color,
    val inactiveIcon: Color,
) {
    val header: Brush get() = Brush.linearGradient(listOf(headerTop, headerBottom))
}

private val Light = IosColors(
    background = Color(0xFFF3F5F6),
    card = Color(0xFFFFFFFF),
    elevated = Color(0xFFFFFFFF),
    label = Color(0xFF1B1F22),
    secondaryLabel = Color(0xFF6E777C),
    tertiaryLabel = Color(0xFFA7AEB2),
    separator = Color(0x141B1F22),
    fill = Color(0xFFEEF1F2),
    accent = Color(0xFF1DB385),
    accentDark = Color(0xFF128A66),
    accentTint = Color(0x211DB385),
    mint = Color(0xFFD2F8EA),
    keep = Color(0xFF1DB385),
    red = Color(0xFFEF4F57),
    redTint = Color(0x1FEF4F57),
    orange = Color(0xFFD98A00),
    headerTop = Color(0xFF2CC79B),
    headerBottom = Color(0xFF17A57D),
    shadow = Color(0xFF102A20),
    inactiveIcon = Color(0xFFB9C0C3),
)

private val Dark = IosColors(
    background = Color(0xFF0F1413),
    card = Color(0xFF1A2120),
    elevated = Color(0xFF232B2A),
    label = Color(0xFFF1F5F4),
    secondaryLabel = Color(0x9EF1F5F4),
    tertiaryLabel = Color(0x59F1F5F4),
    separator = Color(0x14FFFFFF),
    fill = Color(0xFF232B2A),
    accent = Color(0xFF2DD4A0),
    accentDark = Color(0xFF2DD4A0),
    accentTint = Color(0x292DD4A0),
    mint = Color(0xFFBDF5E2),
    keep = Color(0xFF2DD4A0),
    red = Color(0xFFFF6B70),
    redTint = Color(0x29FF6B70),
    orange = Color(0xFFFFB340),
    headerTop = Color(0xFF1E9C79),
    headerBottom = Color(0xFF0F6E55),
    shadow = Color(0xFF000000),
    inactiveIcon = Color(0x59F1F5F4),
)

val LocalIos = staticCompositionLocalOf { Light }

/** Kurzer Zugriff: `Ios.colors.accent` usw. */
object Ios {
    val colors: IosColors
        @Composable get() = LocalIos.current
}

/** Nunito Sans (SIL Open Font License, Lizenztext in assets/NUNITO_SANS_OFL.txt). */
val Nunito = FontFamily(
    Font(R.font.nunito_sans_regular, FontWeight.Normal),
    Font(R.font.nunito_sans_semibold, FontWeight.SemiBold),
    Font(R.font.nunito_sans_bold, FontWeight.Bold),
    Font(R.font.nunito_sans_extrabold, FontWeight.ExtraBold),
    Font(R.font.nunito_sans_black, FontWeight.Black),
)

private fun s(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Nunito, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

/** Titel fett (ExtraBold), Fließtext normal, Nebeninfos grau. */
private val KashTypography = Typography(
    displayLarge = s(40, 44, FontWeight.ExtraBold),
    displayMedium = s(34, 40, FontWeight.ExtraBold),
    displaySmall = s(30, 36, FontWeight.ExtraBold),
    headlineLarge = s(28, 34, FontWeight.ExtraBold),
    headlineMedium = s(26, 32, FontWeight.ExtraBold),
    headlineSmall = s(24, 30, FontWeight.ExtraBold),
    titleLarge = s(20, 26, FontWeight.ExtraBold),
    titleMedium = s(16, 22, FontWeight.ExtraBold),
    titleSmall = s(15, 20, FontWeight.Bold),
    bodyLarge = s(16, 22),
    bodyMedium = s(15, 20),
    bodySmall = s(13, 18),
    labelLarge = s(15, 20, FontWeight.ExtraBold),
    labelMedium = s(13, 18, FontWeight.Bold),
    labelSmall = s(11, 14, FontWeight.ExtraBold),
)

/** Darstellung: wie das System (Standard), immer hell oder immer dunkel. Wird in den Einstellungen umgeschaltet. */
enum class UiMode(val label: String) { SYSTEM("System"), LIGHT("Hell"), DARK("Dunkel") }

object UiModeStore {
    private const val PREFS = "ui"
    private const val KEY = "ui_mode"
    var mode by mutableStateOf(UiMode.SYSTEM)
        private set

    fun load(context: Context) {
        val name = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        mode = UiMode.entries.firstOrNull { it.name == name } ?: UiMode.SYSTEM
    }

    fun set(context: Context, value: UiMode) {
        mode = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, value.name).apply()
    }
}

@Composable
fun MemeSweepTheme(content: @Composable () -> Unit) {
    val dark = when (UiModeStore.mode) {
        UiMode.SYSTEM -> isSystemInDarkTheme()
        UiMode.LIGHT -> false
        UiMode.DARK -> true
    }
    val c = if (dark) Dark else Light
    // Material-Komponenten (Slider, Switch, Sheets …) übernehmen die Kash-Farben.
    val scheme = if (dark) {
        darkColorScheme(
            primary = c.accent, onPrimary = Color.White,
            secondary = c.keep, onSecondary = Color.White,
            error = c.red, onError = Color.White,
            background = c.background, onBackground = c.label,
            surface = c.card, onSurface = c.label,
            surfaceVariant = c.elevated, onSurfaceVariant = c.secondaryLabel,
            surfaceContainer = c.card, surfaceContainerLow = c.card, surfaceContainerHigh = c.elevated,
            surfaceContainerHighest = c.elevated, surfaceContainerLowest = c.background,
            outline = c.separator, outlineVariant = c.separator,
            primaryContainer = c.accentTint, onPrimaryContainer = c.label,
            secondaryContainer = c.fill, onSecondaryContainer = c.label,
        )
    } else {
        lightColorScheme(
            primary = c.accent, onPrimary = Color.White,
            secondary = c.keep, onSecondary = Color.White,
            error = c.red, onError = Color.White,
            background = c.background, onBackground = c.label,
            surface = c.card, onSurface = c.label,
            surfaceVariant = c.elevated, onSurfaceVariant = c.secondaryLabel,
            surfaceContainer = c.card, surfaceContainerLow = c.card, surfaceContainerHigh = c.elevated,
            surfaceContainerHighest = c.elevated, surfaceContainerLowest = c.background,
            outline = c.separator, outlineVariant = c.separator,
            primaryContainer = c.accentTint, onPrimaryContainer = c.label,
            secondaryContainer = c.fill, onSecondaryContainer = c.label,
        )
    }
    CompositionLocalProvider(LocalIos provides c) {
        MaterialTheme(colorScheme = scheme, typography = KashTypography, content = content)
    }
}
