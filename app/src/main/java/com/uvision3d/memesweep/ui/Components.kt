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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** iOS "Large Title" oben auf einer Tab-Seite, optional mit Aktionen rechts. */
@Composable
fun LargeTitle(title: String, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Column(modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 8.dp)) {
        Row(Modifier.fillMaxWidth().height(44.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            actions()
        }
        Text(title, style = MaterialTheme.typography.displaySmall, color = Ios.colors.label)
    }
}

/** iOS-Navigationsleiste einer Unterseite: "‹ Zurück" links, Titel mittig, Aktion rechts. */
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
            .background(Ios.colors.background)
            .statusBarsPadding()
            .height(44.dp),
    ) {
        Text(
            "‹ $backLabel",
            color = Ios.colors.blue,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onBack)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = Ios.colors.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 110.dp),
        )
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp)) { trailing() }
    }
}

/** Kleiner Text-Button in iOS-Blau (z. B. "Auswählen", "Alle"). */
@Composable
fun TextAction(text: String, color: Color = Ios.colors.blue, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        text,
        color = color,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.35f)
            .clip(RoundedCornerShape(8.dp))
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
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 4.dp),
    )
}

/** Überschrift über einer Listen-Gruppe (iOS: klein, grau, Großbuchstaben). */
@Composable
fun SectionHeader(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.bodySmall,
        color = Ios.colors.secondaryLabel,
        modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 24.dp, bottom = 6.dp),
    )
}

/** Erklärtext unter einer Listen-Gruppe. */
@Composable
fun SectionFooter(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = Ios.colors.secondaryLabel,
        modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 6.dp),
    )
}

/** iOS "Inset Grouped" Liste: abgerundete Karte, Zeilen mit eingerückten Trennlinien. */
@Composable
fun InsetGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Ios.colors.card),
        content = content,
    )
}

@Composable
fun RowDivider(inset: Int = 16) {
    HorizontalDivider(Modifier.padding(start = inset.dp), thickness = 0.5.dp, color = Ios.colors.separator)
}

/**
 * Eine Listen-Zeile: optional Emoji-Kachel links, Titel (+ Untertitel), Wert und Chevron rechts.
 */
@Composable
fun GroupRow(
    title: String,
    subtitle: String? = null,
    emoji: String? = null,
    emojiTint: Color = Ios.colors.fill,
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
            .heightIn(min = 44.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (emoji != null) {
            Box(
                Modifier.size(30.dp).clip(RoundedCornerShape(7.dp)).background(emojiTint),
                contentAlignment = Alignment.Center,
            ) { Text(emoji, style = MaterialTheme.typography.bodyMedium) }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = titleColor)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Ios.colors.secondaryLabel)
            }
        }
        if (value != null) {
            Text(value, style = MaterialTheme.typography.bodyLarge, color = Ios.colors.secondaryLabel)
        }
        trailing?.invoke()
        if (chevron) {
            Spacer(Modifier.width(6.dp))
            Text("›", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal), color = Ios.colors.tertiaryLabel)
        }
    }
}

/** Filter-Pille wie in iOS Fotos: aktiv = gefüllt blau, sonst graue Füllung. */
@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) Color.White else Ios.colors.label,
        maxLines = 1,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Ios.colors.blue else Ios.colors.fill)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** Großer, abgerundeter iOS-Button (gefüllt oder getönt). */
@Composable
fun IosButton(
    text: String,
    color: Color = Ios.colors.blue,
    filled: Boolean = true,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = if (filled) Color.White else color,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = modifier
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(14.dp))
            .background(if (filled) color else color.copy(alpha = 0.15f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    )
}
