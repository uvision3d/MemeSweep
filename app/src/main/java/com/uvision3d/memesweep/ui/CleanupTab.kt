package com.uvision3d.memesweep.ui

import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.uvision3d.memesweep.data.Group
import com.uvision3d.memesweep.data.ProtectPrefs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.uvision3d.memesweep.ScanState
import com.uvision3d.memesweep.UpdateState
import com.uvision3d.memesweep.data.Candidate
import com.uvision3d.memesweep.data.Category
import com.uvision3d.memesweep.data.selKey

/** Tab "Aufräumen": die Unnütz-Liste als Foto-Raster. */
@Composable
fun CleanupTab(
    scanState: ScanState,
    junk: List<Candidate>,
    selected: Set<Long>,
    junkCategories: Set<Category>,
    counts: Map<Category, Int>,
    update: UpdateState,
    installedVersion: String,
    onInstallUpdate: () -> Unit,
    onToggleCategory: (Category, Boolean) -> Unit,
    onToggle: (Candidate) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onPreview: (Candidate) -> Unit,
    onKeepSelected: () -> Unit,
    keepLabel: String = "Behalten",
    onDeleteSelected: () -> Unit,
    onRescan: () -> Unit,
    justUpdated: Boolean = false,
    onDismissJustUpdated: () -> Unit = {},
    preselectEnabled: Boolean = true,
    onPreselectChange: (Boolean) -> Unit = {},
    showKept: Boolean = false,
    keptCount: Int = 0,
    onShowKeptChange: (Boolean) -> Unit = {},
    protectCategories: Set<Category> = ProtectPrefs.ALWAYS,
    hiddenProtected: Int = 0,
    onToggleProtect: (Category, Boolean) -> Unit = { _, _ -> },
    personsProtected: Int = 0,
    onOpenPersons: () -> Unit = {},
) {
    val context = LocalContext.current
    val sel = remember(junk, selected) { junk.filter { it.selKey in selected } }
    val allSelected = junk.isNotEmpty() && sel.size == junk.size

    Box(Modifier.fillMaxSize().background(Ios.colors.background)) {
        PhotoGrid(
            candidates = junk,
            selected = selected,
            selectionMode = true,
            onToggle = onToggle,
            onPreview = onPreview,
            emptyText = if (junkCategories.isEmpty()) "Wähle oben aus, was für dich unnütz ist ☝️" else "Nichts Unnützes gefunden ✨",
            header = {
                item(span = { GridItemSpan(maxLineSpan) }, key = "title") {
                    Column {
                        LargeTitle("Aufräumen") {
                            TextAction("↻", enabled = scanState !is ScanState.Scanning, onClick = onRescan)
                        }
                        PageIntro("Hier findest du Bilder, die du wahrscheinlich nicht brauchst – sortiert nach Unnütz-Score. Du legst fest, was unnütz ist und was geschützt bleibt. Angehakte Bilder löschst du unten; sie liegen danach 30 Tage im Papierkorb.")
                    }
                }
                if (justUpdated) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "reenable") {
                        Box(Modifier.padding(top = 12.dp)) { ReenableBlockerCard(installedVersion, onDismissJustUpdated) }
                    }
                }
                if (update !is UpdateState.None) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "update") {
                        Box(Modifier.padding(top = 12.dp)) { UpdateBanner(update, installedVersion, onInstallUpdate) }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }, key = "hero") {
                    Hero(scanState, junk.size, junk.sumOf { it.item.sizeBytes }, sel.size, sel.sumOf { it.item.sizeBytes })
                }
                item(span = { GridItemSpan(maxLineSpan) }, key = "categories") {
                    Column(Modifier.padding(top = 8.dp)) {
                        CategoryPanel(
                            title = "Was ist für dich unnütz?",
                            emptyText = "Noch nichts ausgewählt – tippe zum Auswählen",
                            choices = Category.entries.filter { !it.protect },
                            selected = junkCategories,
                            counts = counts,
                            onToggle = onToggleCategory,
                        )
                        CategoryPanel(
                            title = "🛡️ Was möchtest du schützen?",
                            emptyText = "Nur Kinder & Ausweise",
                            choices = ProtectPrefs.CHOOSABLE,
                            selected = protectCategories,
                            counts = counts,
                            onToggle = onToggleProtect,
                            checkMark = "🛡️",
                            checkColor = Ios.colors.green,
                            locked = ProtectPrefs.ALWAYS,
                            footer = "Geschützte Bilder erscheinen nie als unnütz – auch wenn sie z. B. aus dem Messenger kommen. " +
                                "Eine Kategorie ist entweder unnütz oder geschützt.",
                        )
                        Column(Modifier.padding(top = 12.dp)) {
                            InsetGroup {
                                GroupRow(
                                    title = "👤 Personen schützen",
                                    subtitle = if (personsProtected == 0) "Dich oder bestimmte Leute per Gesichtserkennung"
                                    else "$personsProtected ${if (personsProtected == 1) "Person" else "Personen"} geschützt",
                                    chevron = true,
                                    onClick = onOpenPersons,
                                )
                            }
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }, key = "preselect") {
                    Column(Modifier.padding(top = 12.dp)) {
                        InsetGroup {
                            GroupRow(
                                title = "Vorauswahl",
                                subtitle = if (preselectEnabled) "Sichere Funde sind schon angehakt" else "Aus – du hakst alles selbst an",
                                emoji = "✅",
                                emojiTint = Ios.colors.green.copy(alpha = 0.2f),
                                trailing = { IosSwitch(preselectEnabled, onPreselectChange) },
                            )
                            RowDivider(inset = 58)
                            GroupRow(
                                title = "Behaltene & Geschützte anzeigen",
                                subtitle = when {
                                    keptCount + hiddenProtected == 0 -> "Gerade ist nichts ausgeblendet"
                                    showKept -> "Unten in der Liste (💚 behalten · 🛡️ geschützt)"
                                    else -> "💚 $keptCount behalten · 🛡️ $hiddenProtected geschützt – zum Umentscheiden einblenden"
                                },
                                emoji = "💚",
                                emojiTint = Ios.colors.green.copy(alpha = 0.2f),
                                enabled = keptCount + hiddenProtected > 0 || showKept,
                                trailing = { IosSwitch(showKept, onShowKeptChange) },
                            )
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }, key = "toolbar") {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 16.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${junk.size} Bilder · Tippen = auswählen · lang = Vorschau",
                            style = MaterialTheme.typography.bodySmall,
                            color = Ios.colors.secondaryLabel,
                            modifier = Modifier.weight(1f),
                        )
                        TextAction(if (allSelected) "Keine" else "Alle auswählen", enabled = junk.isNotEmpty()) {
                            onSelectAll(!allSelected)
                        }
                    }
                }
            },
        )
        SelectionBar(
            count = sel.size,
            bytes = sel.sumOf { it.item.sizeBytes },
            onKeep = onKeepSelected,
            keepLabel = keepLabel,
            onDelete = onDeleteSelected,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/**
 * Aufklappbare iOS-Liste mit Häkchen: zugeklappt eine Zusammenfassung, aufgeklappt die Kategorien
 * nach Gruppen. Genutzt für "Was ist für dich unnütz?" und "Was möchtest du schützen?".
 * [locked]: fest angehakt, nicht abwählbar (Kinder & Ausweise beim Schützen).
 */
@Composable
fun CategoryPanel(
    title: String,
    emptyText: String,
    choices: List<Category>,
    selected: Set<Category>,
    counts: Map<Category, Int>,
    onToggle: (Category, Boolean) -> Unit,
    checkMark: String = "✓",
    checkColor: androidx.compose.ui.graphics.Color = Ios.colors.blue,
    locked: Set<Category> = emptySet(),
    footer: String? = null,
    initiallyExpanded: Boolean = false,
) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    val active = choices.filter { it in selected }
    Column(Modifier.padding(top = 12.dp)) {
        InsetGroup {
            GroupRow(
                title = title,
                subtitle = if (active.isEmpty()) emptyText else active.joinToString(" · ") { "${it.emoji} ${it.title}" },
                trailing = {
                    Text(
                        if (expanded) "Fertig" else "Ändern",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Ios.colors.blue,
                    )
                },
                onClick = { expanded = !expanded },
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column {
                for (group in Group.entries) {
                    val cats = choices.filter { it.group == group }
                    if (cats.isEmpty()) continue
                    SectionHeader(group.title.substringAfter(' '))
                    InsetGroup {
                        cats.forEachIndexed { i, cat ->
                            if (i > 0) RowDivider(inset = 58)
                            val on = cat in selected
                            val isLocked = cat in locked
                            val n = counts[cat] ?: 0
                            GroupRow(
                                title = cat.title,
                                subtitle = (if (n == 1) "1 Bild" else "$n Bilder") + if (isLocked) " · immer geschützt" else "",
                                emoji = cat.emoji,
                                onClick = if (isLocked) null else { { onToggle(cat, !on) } },
                                trailing = {
                                    Text(
                                        if (on) checkMark else "",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = checkColor,
                                    )
                                },
                            )
                        }
                    }
                }
                footer?.let { SectionFooter(it) }
            }
        }
    }
}

/** Speicher-Karte: wie viel Unnützes gefunden wurde – oder der Scan-Fortschritt. */
@Composable
private fun Hero(scanState: ScanState, count: Int, bytes: Long, selCount: Int, selBytes: Long) {
    val context = LocalContext.current
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Ios.colors.card)
            .padding(20.dp),
    ) {
        if (scanState is ScanState.Scanning) {
            Text(scanState.phase, style = MaterialTheme.typography.titleMedium, color = Ios.colors.label)
            Spacer(Modifier.height(10.dp))
            if (scanState.total > 0) {
                LinearProgressIndicator(
                    progress = { scanState.done.toFloat() / scanState.total },
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                    color = Ios.colors.blue,
                    trackColor = Ios.colors.fill,
                    drawStopIndicator = {},
                )
                Text(
                    "${scanState.done} von ${scanState.total} · läuft auch im Hintergrund",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ios.colors.secondaryLabel,
                    modifier = Modifier.padding(top = 6.dp),
                )
            } else {
                LinearProgressIndicator(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                    color = Ios.colors.blue,
                    trackColor = Ios.colors.fill,
                )
            }
            Spacer(Modifier.height(16.dp))
        }
        Text("Kann weg", style = MaterialTheme.typography.bodySmall, color = Ios.colors.secondaryLabel)
        Text(
            Formatter.formatShortFileSize(context, bytes),
            style = MaterialTheme.typography.displaySmall,
            color = Ios.colors.red,
        )
        Text(
            "$count unnütze Bilder · $selCount ausgewählt (${Formatter.formatShortFileSize(context, selBytes)})",
            style = MaterialTheme.typography.bodyMedium,
            color = Ios.colors.secondaryLabel,
        )
        if (scanState is ScanState.Done) {
            Text(
                "von ${scanState.totalImages} Bildern in deiner Galerie",
                style = MaterialTheme.typography.bodySmall,
                color = Ios.colors.tertiaryLabel,
            )
        }
    }
}
