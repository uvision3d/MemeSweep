package com.uvision3d.memesweep.ui

import android.text.format.Formatter
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.uvision3d.memesweep.data.Candidate
import com.uvision3d.memesweep.data.selKey
import java.text.DateFormat
import java.util.Date

/**
 * Randloses Foto-Raster wie in iOS Fotos. [header] wird über volle Breite davor gesetzt.
 * Tippen: im Auswahl-Modus an/abhaken, sonst Vorschau. Lang drücken: immer Vorschau.
 */
@Composable
fun PhotoGrid(
    candidates: List<Candidate>,
    selected: Set<Long>,
    selectionMode: Boolean,
    onToggle: (Candidate) -> Unit,
    onPreview: (Candidate) -> Unit,
    modifier: Modifier = Modifier,
    emptyText: String = "Keine Bilder ✨",
    header: LazyGridScope.() -> Unit = {},
    /** Optional: Abschnitt eines Bildes. Wechselt er, kommt ein deutlicher Trenner über volle Breite. */
    section: ((Candidate) -> GridSection?)? = null,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(118.dp),
        modifier = modifier.fillMaxSize().background(Ios.colors.background),
        contentPadding = PaddingValues(start = GridEdge, end = GridEdge, bottom = 130.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        header()
        if (candidates.isEmpty()) {
            fullItem("empty") {
                Text(
                    emptyText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Ios.colors.secondaryLabel,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(48.dp),
                )
            }
        }
        // Aufeinanderfolgende Bilder mit gleichem Abschnitt bilden einen Block; zwischen Blöcken ein Trenner.
        val blocks: List<Pair<GridSection?, List<Candidate>>> = if (section == null) listOf(null to candidates)
        else buildList<Pair<GridSection?, List<Candidate>>> {
            var cur: GridSection? = null
            var acc = ArrayList<Candidate>()
            candidates.forEachIndexed { i, c ->
                val sec = section(c)
                if (i > 0 && sec != cur) { add(cur to acc); acc = ArrayList() }
                cur = sec
                acc += c
            }
            if (acc.isNotEmpty()) add(cur to acc)
        }
        blocks.forEachIndexed { idx, (sec, list) ->
            if (sec != null) {
                // Index im Schlüssel: falls ein Abschnitt (selten) zweimal vorkommt, bleiben Schlüssel eindeutig.
                fullItem("section-${sec.key}-$idx") { SectionDivider(sec, list.size) }
            }
            items(list, key = { it.item.id }) { cand ->
                PhotoTile(
                    cand = cand,
                    selectionMode = selectionMode,
                    isSelected = cand.selKey in selected,
                    onClick = { if (selectionMode) onToggle(cand) else onPreview(cand) },
                    onLongClick = { onPreview(cand) },
                )
            }
        }
    }
}

/** Abschnitt im Raster, z. B. "Geschützt" oder "Keep" am Ende der Trash-Liste. */
data class GridSection(val key: String, val emoji: String, val title: String, val text: String)

/** Deutlicher Trenner: großer Abstand, Linie, Karte mit Titel und Erklärung. */
@Composable
private fun SectionDivider(sec: GridSection, count: Int) {
    Column(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 10.dp)) {
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(2.dp).clip(CircleShape).background(Ios.colors.separator))
            Text(
                "  ab hier: ${sec.title}  ",
                style = MaterialTheme.typography.labelMedium,
                color = Ios.colors.tertiaryLabel,
            )
            Box(Modifier.weight(1f).height(2.dp).clip(CircleShape).background(Ios.colors.separator))
        }
        InsetGroup(Modifier.padding(top = 12.dp)) {
            GroupRow(
                title = "${sec.title} · $count ${if (count == 1) "Bild" else "Bilder"}",
                subtitle = sec.text,
                emoji = sec.emoji,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoTile(
    cand: Candidate,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(Ios.colors.fill)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        AsyncImage(
            model = cand.item.uri,
            contentDescription = cand.item.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (isSelected) Box(Modifier.fillMaxSize().border(3.dp, Ios.colors.accent, shape))

        // Oben links: Schutz / bestes Bild
        val badge = when {
            cand.kept -> "💚"
            cand.importantReason != null -> "🛡️"
            cand.reasons.firstOrNull()?.startsWith("⭐") == true -> "⭐"
            else -> null
        }
        if (badge != null) {
            Text(badge, style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.TopStart).padding(6.dp))
        }
        // Unten links: Kash Score als weiße Kapsel
        val score = cand.score
        if (score != null && score > 0f) {
            Text(
                kashScore(score),
                style = MaterialTheme.typography.labelSmall,
                color = scoreColor(score),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.92f))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        // Oben rechts: Auswahlkreis
        if (selectionMode) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) Ios.colors.accent else Color.Black.copy(alpha = 0.25f))
                    .border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) Text("✓", color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/** Kash Score 0–99: wie wahrscheinlich ein Bild Trash ist. */
fun kashScore(score: Float): String = (score * 100).toInt().coerceIn(0, 99).toString()

@Composable
fun scoreColor(score: Float): Color =
    if (score >= 0.8f) Ios.colors.red else if (score >= 0.5f) Ios.colors.orange else Ios.colors.accentDark

/** Schwebende weiße Pillen-Leiste unten: Anzahl/MB links, Keep und Trash rechts. */
@Composable
fun SelectionBar(
    count: Int,
    bytes: Long,
    onKeep: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    keepLabel: String = "Keep",
) {
    val context = LocalContext.current
    // Kein navigationBarsPadding: die Leiste sitzt über der Tab-Leiste, die das schon übernimmt.
    Row(
        modifier
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .shadow(18.dp, CircleShape, ambientColor = Ios.colors.shadow.copy(alpha = 0.2f), spotColor = Ios.colors.shadow.copy(alpha = 0.25f))
            .clip(CircleShape)
            .background(Ios.colors.elevated)
            .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                if (count == 0) "Nichts ausgewählt" else "$count ausgewählt",
                style = MaterialTheme.typography.labelLarge,
                color = Ios.colors.label,
            )
            Text(
                if (count > 0) Formatter.formatShortFileSize(context, bytes) + " · 30 Tage im Papierkorb" else "Tippe Bilder an",
                style = MaterialTheme.typography.bodySmall,
                color = Ios.colors.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IosButton(keepLabel, color = Ios.colors.accent, filled = false, enabled = count > 0, onClick = onKeep)
        IosButton("Trash", color = Ios.colors.red, enabled = count > 0, onClick = onDelete)
    }
}

/**
 * Vorschau als Sheet von unten – alles auf einen Blick, ohne Scrollen:
 * Das Bild bekommt den Platz, der übrig bleibt; Score, Begründung, Infos und Aktionen stehen kompakt darunter.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoSheet(
    cand: Candidate,
    onDismiss: () -> Unit,
    onKeep: () -> Unit,
    onJunk: () -> Unit,
    onExcludeFolder: () -> Unit,
    onSimilar: (() -> Unit)? = null,
    kept: Boolean = false,
) {
    val context = LocalContext.current
    val item = cand.item
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Ios.colors.background,
        contentColor = Ios.colors.label,
    ) {
        Column(
            Modifier
                .fillMaxHeight(0.9f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp),
        ) {
            // Bild: nimmt den restlichen Platz ein (schrumpft statt zu scrollen).
            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ios.colors.card)) {
                AsyncImage(
                    model = item.uri,
                    contentDescription = item.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
                cand.score?.takeIf { it > 0f }?.let { s ->
                    Text(
                        "Kash Score ${kashScore(s)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                            .clip(CircleShape)
                            .background(scoreColor(s))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            // Score + Kurzinfo in einer Zeile
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        item.relativePath.trimEnd('/').substringAfterLast('/').ifEmpty { item.name },
                        style = MaterialTheme.typography.titleMedium,
                        color = Ios.colors.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        Formatter.formatShortFileSize(context, item.sizeBytes) + " · " +
                            DateFormat.getDateInstance().format(Date(item.timestampMs)),
                        style = MaterialTheme.typography.bodySmall,
                        color = Ios.colors.secondaryLabel,
                    )
                }
            }

            // Begründung kompakt (höchstens 4 Zeilen)
            Column(
                Modifier
                    .padding(top = 10.dp)
                    .fillMaxWidth()
                    .softShadow(RoundedCornerShape(16.dp), Ios.colors.shadow)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Ios.colors.card)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                cand.reasons.take(4).forEach { r ->
                    Text(
                        r,
                        style = MaterialTheme.typography.bodySmall,
                        color = Ios.colors.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IosButton(if (kept) "↩️ Nicht mehr Keep" else "💚 Keep", color = Ios.colors.accent, filled = false, modifier = Modifier.weight(1f), onClick = onKeep)
                IosButton("🗑️ Trash", color = Ios.colors.red, modifier = Modifier.weight(1f), onClick = onJunk)
            }
            if (onSimilar != null) {
                IosButton(
                    "🔍 Ähnliche Bilder anzeigen",
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    onClick = onSimilar,
                )
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TextAction(
                    "📁 Ordner „${item.relativePath.trimEnd('/').substringAfterLast('/')}“ ignorieren",
                    color = Ios.colors.secondaryLabel,
                    onClick = onExcludeFolder,
                )
            }
        }
    }
}
