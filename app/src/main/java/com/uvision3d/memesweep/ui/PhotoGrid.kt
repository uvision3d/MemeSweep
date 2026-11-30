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
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(118.dp),
        modifier = modifier.fillMaxSize().background(Ios.colors.background),
        contentPadding = PaddingValues(bottom = 120.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        header()
        if (candidates.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                Text(
                    emptyText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Ios.colors.secondaryLabel,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(48.dp),
                )
            }
        }
        items(candidates, key = { it.item.id }) { cand ->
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoTile(
    cand: Candidate,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Box(
        Modifier
            .aspectRatio(1f)
            .background(Ios.colors.fill)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        AsyncImage(
            model = cand.item.uri,
            contentDescription = cand.item.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (isSelected) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.18f)))

        // Oben links: Schutz / bestes Bild
        val badge = when {
            cand.kept -> "💚"
            cand.importantReason != null -> "🛡️"
            cand.reasons.firstOrNull()?.startsWith("⭐") == true -> "⭐"
            else -> null
        }
        if (badge != null) {
            Text(badge, style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.TopStart).padding(5.dp))
        }
        // Unten links: Score als kleine Kapsel
        val score = cand.score
        if (score != null && score > 0f) {
            Text(
                "${(score * 100).toInt()} %",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(5.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        // Unten rechts: iOS-Auswahlkreis
        if (selectionMode) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) Ios.colors.blue else Color.Black.copy(alpha = 0.2f))
                    .border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) Text("✓", color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/** Schwebende Leiste unten (wie die Auswahl-Leiste in iOS Fotos). */
@Composable
fun SelectionBar(
    count: Int,
    bytes: Long,
    onKeep: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    keepLabel: String = "Behalten",
) {
    val context = LocalContext.current
    // Kein navigationBarsPadding: die Leiste sitzt über der Tab-Leiste, die das schon übernimmt.
    Row(
        modifier
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .shadow(16.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(Ios.colors.elevated)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextAction(keepLabel, color = Ios.colors.green, enabled = count > 0, onClick = onKeep)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (count == 0) "Nichts ausgewählt" else "$count ausgewählt",
                style = MaterialTheme.typography.labelLarge,
                color = Ios.colors.label,
            )
            if (count > 0) {
                Text(Formatter.formatShortFileSize(context, bytes), style = MaterialTheme.typography.bodySmall, color = Ios.colors.secondaryLabel)
            }
        }
        IosButton("Löschen", color = Ios.colors.red, enabled = count > 0, onClick = onDelete)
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
            AsyncImage(
                model = item.uri,
                contentDescription = item.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp)),
            )
            Spacer(Modifier.height(12.dp))

            // Score + Kurzinfo in einer Zeile
            Row(verticalAlignment = Alignment.CenterVertically) {
                cand.score?.takeIf { it > 0f }?.let { s ->
                    Text(
                        "${(s * 100).toInt()} %",
                        style = MaterialTheme.typography.titleLarge,
                        color = if (s >= 0.8f) Ios.colors.red else if (s >= 0.5f) Ios.colors.orange else Ios.colors.green,
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        item.relativePath.trimEnd('/').substringAfterLast('/').ifEmpty { item.name },
                        style = MaterialTheme.typography.labelLarge,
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
                    .clip(RoundedCornerShape(12.dp))
                    .background(Ios.colors.card)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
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
                IosButton(if (kept) "↩️ Nicht mehr behalten" else "💚 Behalten", color = Ios.colors.green, filled = false, modifier = Modifier.weight(1f), onClick = onKeep)
                IosButton("🗑️ Unnütz", color = Ios.colors.red, filled = false, modifier = Modifier.weight(1f), onClick = onJunk)
            }
            if (onSimilar != null) {
                IosButton(
                    "🔍 Ähnliche Bilder anzeigen",
                    filled = false,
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
