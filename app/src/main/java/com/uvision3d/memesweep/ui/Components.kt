package com.uvision3d.memesweep.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Farbe für Text-Aktionen: normal Teal, im grünen Kopfbereich Weiß. */
val LocalActionColor = compositionLocalOf<Color?> { null }

/** Weicher Karten-Schatten wie in der Referenz (kaum sichtbar, großer Radius). */
fun Modifier.softShadow(shape: Shape, color: Color, elevation: Dp = 8.dp): Modifier =
    shadow(elevation, shape, clip = false, ambientColor = color.copy(alpha = 0.10f), spotColor = color.copy(alpha = 0.16f))

/** Zieht ein Element um [by] nach oben (überlappt den grünen Kopfbereich), ohne Lücke darunter. */
fun Modifier.pullUp(by: Dp): Modifier = layout { measurable, constraints ->
    val px = by.roundToPx()
    val p = measurable.measure(constraints)
    layout(p.width, (p.height - px).coerceAtLeast(0)) { p.place(0, -px) }
}

/** Raster-Rand, den Kopf-Elemente über volle Breite wieder aufheben. */
val GridEdge = 12.dp

/** Lässt ein Element links und rechts um [by] über den Rand hinausragen (volle Breite im Raster). */
fun Modifier.bleed(by: Dp): Modifier = layout { measurable, constraints ->
    val px = by.roundToPx()
    val wide = constraints.copy(
        minWidth = constraints.minWidth + 2 * px,
        maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth + 2 * px else constraints.maxWidth,
    )
    val p = measurable.measure(wide)
    layout(p.width - 2 * px, p.height) { p.place(-px, 0) }
}

/** Kopf-Element über die ganze Raster-Breite (inkl. Rand). */
fun LazyGridScope.fullItem(key: Any, content: @Composable LazyGridItemScope.() -> Unit) {
    item(span = { GridItemSpan(maxLineSpan) }, key = key) {
        Box(Modifier.bleed(GridEdge)) { Column { content() } }
    }
}

/**
 * Grüner Kopfbereich einer Tab-Seite: Verlauf, Titel in Weiß, Aktionen rechts, unten abgerundet.
 * [extraBottom]: zusätzlicher Platz, in den die erste Karte hineinragen kann.
 */
@Composable
fun LargeTitle(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    extraBottom: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(Ios.colors.header)
            .statusBarsPadding()
            .padding(start = 20.dp, end = 8.dp, bottom = 22.dp + extraBottom),
    ) {
        CompositionLocalProvider(LocalActionColor provides Color.White) {
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.headlineMedium, color = Color.White, modifier = Modifier.weight(1f))
                actions()
            }
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.padding(end = 12.dp, top = 4.dp),
                )
            }
            Column(Modifier.padding(end = 12.dp), content = content)
        }
    }
}

/** Kopfleiste einer Unterseite: runder Zurück-Button links, Titel mittig, Aktion rechts – auf Teal-Verlauf. */
@Composable
fun NavBar(
    title: String,
    backLabel: String,
    onBack: () -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
            .background(Ios.colors.header)
            .statusBarsPadding()
            .height(60.dp),
    ) {
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .padding(start = 12.dp)
                .size(38.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.2f))
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(KashIcons.Back, contentDescription = "Zurück zu $backLabel", tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 110.dp),
        )
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp)) {
            CompositionLocalProvider(LocalActionColor provides Color.White) { trailing() }
        }
    }
}

/** Kleine Text-Aktion (z. B. "Alle", "Bearbeiten"): Teal, im Kopfbereich Weiß. */
@Composable
fun TextAction(text: String, color: Color? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val c = color ?: LocalActionColor.current ?: Ios.colors.accentDark
    Text(
        text,
        color = c,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

/** Kurze Erklärung oben auf einer Seite: was diese Seite / Funktion bewirkt. */
@Composable
fun PageIntro(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = Ios.colors.secondaryLabel,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 2.dp),
    )
}

/** Überschrift über einer Karte: fett, dunkel. */
@Composable
fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = Ios.colors.label,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 8.dp),
    )
}

/** Erklärtext unter einer Karte. */
@Composable
fun SectionFooter(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = Ios.colors.secondaryLabel,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
    )
}

/** Weiße, abgerundete Karte mit weichem Schatten; Zeilen darin mit feinen Trennlinien. */
@Composable
fun InsetGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .softShadow(shape, Ios.colors.shadow)
            .clip(shape)
            .background(Ios.colors.card)
            .padding(vertical = 4.dp),
        content = content,
    )
}

@Composable
fun RowDivider(inset: Int = 16) {
    HorizontalDivider(Modifier.padding(start = inset.dp, end = 16.dp), thickness = 1.dp, color = Ios.colors.separator)
}

/**
 * Eine Karten-Zeile: optional Emoji-Kachel links, fetter Titel (+ grauer Untertitel), Wert und Pfeil rechts.
 */
@Composable
fun GroupRow(
    title: String,
    subtitle: String? = null,
    emoji: String? = null,
    emojiTint: Color = Ios.colors.accentTint,
    value: String? = null,
    titleColor: Color = Ios.colors.label,
    chevron: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (emoji != null) {
            Box(
                Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(emojiTint),
                contentAlignment = Alignment.Center,
            ) { Text(emoji, style = MaterialTheme.typography.titleMedium) }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = titleColor)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Ios.colors.secondaryLabel)
            }
        }
        if (value != null) {
            Text(value, style = MaterialTheme.typography.labelLarge, color = Ios.colors.accentDark)
        }
        trailing?.invoke()
        if (chevron) {
            Spacer(Modifier.width(8.dp))
            Icon(KashIcons.Chevron, contentDescription = null, tint = Ios.colors.tertiaryLabel, modifier = Modifier.size(18.dp))
        }
    }
}

/** Auswahl-Pille: aktiv = Teal gefüllt, sonst weiße Karte. */
@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) Color.White else Ios.colors.label,
        maxLines = 1,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Ios.colors.accent else Ios.colors.card)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** Runder Pillen-Button (gefüllt oder getönt). */
@Composable
fun IosButton(
    text: String,
    color: Color = Ios.colors.accent,
    filled: Boolean = true,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = if (filled) Color.White else if (color == Ios.colors.accent) Ios.colors.accentDark else color,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .clip(CircleShape)
            .background(if (filled) color else color.copy(alpha = 0.13f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
    )
}

/** Kleine Kennzahl im Kopfbereich: Titel, Mini-Balken in Mint, Wert. */
@Composable
fun HeaderStat(label: String, value: String, fraction: Float, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White)
        Box(Modifier.width(84.dp).height(6.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f))) {
            Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(6.dp).clip(CircleShape).background(Ios.colors.mint))
        }
        Text(value, style = MaterialTheme.typography.labelMedium, color = Color.White)
    }
}
