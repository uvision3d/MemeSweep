package com.uvision3d.memesweep.ui

import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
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

/** Tab "Aufräumen": grüner Kopf mit Ring, Karten zum Einstellen, darunter die Trash-Funde als Raster. */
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
    keepLabel: String = "Keep",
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
            section = { c ->
                when {
                    c.kept -> GridSection("kept", "💚", "Keep", "Hast du behalten. Tippen + „Freigeben“ holt sie zurück in die Trash-Liste.")
                    c.importantReason != null -> GridSection("protected", "🛡️", "Geschützt", "Werden nie als Trash vorgeschlagen – z. B. Personen, Kinder, Ausweise.")
                    else -> null
                }
            },
            emptyText = if (junkCategories.isEmpty()) "Wähle oben aus, was für dich Trash ist ☝️" else "Kein Trash gefunden ✨",
            header = {
                fullItem("top") {
                    val keptOrHidden = keptCount + hiddenProtected
                    LargeTitle("Kash", extraBottom = 64.dp, actions = {
                        TextAction("↻ Scan", enabled = scanState !is ScanState.Scanning, onClick = onRescan)
                    }, content = {
                        RingHeader(
                            scanState = scanState,
                            count = junk.size,
                            bytes = junk.sumOf { it.item.sizeBytes },
                            selCount = sel.size,
                            selBytes = sel.sumOf { it.item.sizeBytes },
                            protectedCount = hiddenProtected,
                        )
                    })
                    Column(Modifier.pullUp(64.dp)) {
                        if (justUpdated) {
                            Box(Modifier.padding(bottom = 12.dp)) { ReenableBlockerCard(installedVersion, onDismissJustUpdated) }
                        }
                        if (update !is UpdateState.None) {
                            Box(Modifier.padding(bottom = 12.dp)) { UpdateBanner(update, installedVersion, onInstallUpdate) }
                        }
                        CategoryPanel(
                            title = "Was ist für dich Trash?",
                            emptyText = "Noch nichts ausgewählt – tippe zum Auswählen",
                            choices = Category.entries.filter { !it.protect },
                            selected = junkCategories,
                            counts = counts,
                            onToggle = onToggleCategory,
                            emoji = "🗑️",
                            emojiTint = Ios.colors.redTint,
                            topPadding = 0.dp,
                        )
                        CategoryPanel(
                            title = "Was möchtest du schützen?",
                            emptyText = "Nur Kinder & Ausweise",
                            choices = ProtectPrefs.CHOOSABLE,
                            selected = protectCategories,
                            counts = counts,
                            onToggle = onToggleProtect,
                            checkMark = "🛡️",
                            checkColor = Ios.colors.keep,
                            locked = ProtectPrefs.ALWAYS,
                            emoji = "🛡️",
                            footer = "Geschützte Bilder sind nie Trash – auch wenn sie z. B. aus dem Messenger kommen. " +
                                "Eine Kategorie ist entweder Trash oder geschützt.",
                        )
                        Column(Modifier.padding(top = 12.dp)) {
                            InsetGroup {
                                GroupRow(
                                    title = "Personen schützen",
                                    subtitle = if (personsProtected == 0) "Dich oder bestimmte Leute per Gesichtserkennung"
                                    else "$personsProtected ${if (personsProtected == 1) "Person" else "Personen"} geschützt",
                                    emoji = "👤",
                                    chevron = true,
                                    onClick = onOpenPersons,
                                )
                            }
                        }
                        Column(Modifier.padding(top = 12.dp)) {
                            InsetGroup {
                                GroupRow(
                                    title = "Vorauswahl",
                                    subtitle = if (preselectEnabled) "Sichere Funde sind schon angehakt" else "Aus – du hakst alles selbst an",
                                    trailing = { IosSwitch(preselectEnabled, onPreselectChange) },
                                )
                                RowDivider()
                                GroupRow(
                                    title = "Keep & Geschützte anzeigen",
                                    subtitle = when {
                                        keptOrHidden == 0 -> "Gerade ist nichts ausgeblendet"
                                        showKept -> "Unten in der Liste (💚 Keep · 🛡️ geschützt)"
                                        else -> "💚 $keptCount Keep · 🛡️ $hiddenProtected geschützt – zum Umentscheiden einblenden"
                                    },
                                    enabled = keptOrHidden > 0 || showKept,
                                    trailing = { IosSwitch(showKept, onShowKeptChange) },
                                )
                            }
                        }
                    }
                }
                fullItem("toolbar") {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 22.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("${junk.size}× Trash gefunden", style = MaterialTheme.typography.titleMedium, color = Ios.colors.label)
                            Text(
                                "Zahl = Kash Score · Tippen = auswählen · lang = Vorschau",
                                style = MaterialTheme.typography.bodySmall,
                                color = Ios.colors.secondaryLabel,
                            )
                        }
                        IosButton(if (allSelected) "Keine" else "Alle", filled = false, enabled = junk.isNotEmpty()) {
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
 * nach Gruppen. Genutzt für "Was ist für dich Trash?" und "Was möchtest du schützen?".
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
    checkColor: androidx.compose.ui.graphics.Color = Ios.colors.accent,
    locked: Set<Category> = emptySet(),
    footer: String? = null,
    initiallyExpanded: Boolean = false,
    emoji: String? = null,
    emojiTint: androidx.compose.ui.graphics.Color = Ios.colors.accentTint,
    topPadding: androidx.compose.ui.unit.Dp = 12.dp,
) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    val active = choices.filter { it in selected }
    Column(Modifier.padding(top = topPadding)) {
        InsetGroup {
            GroupRow(
                title = title,
                subtitle = if (active.isEmpty()) emptyText else active.joinToString(" · ") { "${it.emoji} ${it.title}" },
                emoji = emoji,
                emojiTint = emojiTint,
                trailing = {
                    Text(
                        if (expanded) "Fertig" else "Ändern",
                        style = MaterialTheme.typography.labelMedium,
                        color = Ios.colors.accentDark,
                        modifier = Modifier.clip(CircleShape).background(Ios.colors.accentTint).padding(horizontal = 12.dp, vertical = 6.dp),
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
                            if (i > 0) RowDivider(inset = 72)
                            val on = cat in selected
                            val isLocked = cat in locked
                            val n = counts[cat] ?: 0
                            GroupRow(
                                title = cat.title,
                                subtitle = (if (n == 1) "1 Bild" else "$n Bilder") + if (isLocked) " · immer geschützt" else "",
                                emoji = cat.emoji,
                                onClick = if (isLocked) null else { { onToggle(cat, !on) } },
                                trailing = {
                                    if (checkMark == "✓") {
                                        Box(
                                            Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(if (on) checkColor else androidx.compose.ui.graphics.Color.Transparent)
                                                .border(2.dp, if (on) checkColor else Ios.colors.tertiaryLabel, CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (on) Text("✓", style = MaterialTheme.typography.labelMedium, color = androidx.compose.ui.graphics.Color.White)
                                        }
                                    } else {
                                        Text(if (on) checkMark else "", style = MaterialTheme.typography.titleLarge, color = checkColor)
                                    }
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

/** Ring im grünen Kopfbereich: ausgewählte MB von allen Trash-MB, darunter 3 Kennzahlen – oder der Scan-Fortschritt. */
@Composable
private fun RingHeader(scanState: ScanState, count: Int, bytes: Long, selCount: Int, selBytes: Long, protectedCount: Int) {
    val context = LocalContext.current
    val mint = Ios.colors.mint
    val scanning = scanState as? ScanState.Scanning
    val fraction = when {
        scanning != null && scanning.total > 0 -> scanning.done.toFloat() / scanning.total
        scanning != null -> 0f
        bytes > 0 -> selBytes.toFloat() / bytes
        else -> 0f
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 20.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(Color.White.copy(alpha = 0.16f), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                if (fraction > 0f) {
                    drawArc(mint, -90f, 360f * fraction.coerceIn(0f, 1f), false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (scanning != null) {
                    Text(
                        if (scanning.total > 0) "${(fraction * 100).toInt()} %" else "…",
                        style = MaterialTheme.typography.displayLarge,
                        color = Color.White,
                    )
                    Text(scanning.phase, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.9f), textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 36.dp))
                } else {
                    Text(Formatter.formatShortFileSize(context, selBytes), style = MaterialTheme.typography.displayLarge, color = Color.White)
                    Text(
                        "ausgewählt von ${Formatter.formatShortFileSize(context, bytes)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.9f),
                    )
                }
            }
        }
        if (scanning != null && scanning.total > 0) {
            Text(
                "${scanning.done} von ${scanning.total} · läuft auch im Hintergrund",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            val all = (count + protectedCount).coerceAtLeast(1)
            HeaderStat("Trash", "$count Bilder", if (count > 0) 1f else 0f)
            HeaderStat("Ausgewählt", "$selCount Bilder", if (count > 0) selCount.toFloat() / count else 0f)
            HeaderStat("Geschützt", "$protectedCount Bilder", protectedCount.toFloat() / all)
        }
        if (scanState is ScanState.Done) {
            Text(
                "von ${scanState.totalImages} Bildern in deiner Galerie",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.8f),
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}
