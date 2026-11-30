package com.uvision3d.memesweep.ui

import android.text.format.Formatter
import androidx.compose.foundation.background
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
    onDeleteSelected: () -> Unit,
    onRescan: () -> Unit,
    justUpdated: Boolean = false,
    onDismissJustUpdated: () -> Unit = {},
) {
    val context = LocalContext.current
    val sel = remember(junk, selected) { junk.filter { it.selKey in selected } }
    val allSelected = junk.isNotEmpty() && sel.size == junk.size
    // Pillen: angehakte zuerst, dann alle anderen mit Treffern (Schutz-Kategorien nie).
    val pills = remember(junkCategories, counts) {
        Category.entries.filter { !it.protect && (it in junkCategories || (counts[it] ?: 0) > 0) }
            .sortedByDescending { it in junkCategories }
    }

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
                    LargeTitle("Aufräumen") {
                        TextAction("↻", enabled = scanState !is ScanState.Scanning, onClick = onRescan)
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
                item(span = { GridItemSpan(maxLineSpan) }, key = "pills") {
                    Column {
                        Text(
                            "Was ist für dich unnütz?",
                            style = MaterialTheme.typography.bodySmall,
                            color = Ios.colors.secondaryLabel,
                            modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp),
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(pills, key = { it.name }) { cat ->
                                val on = cat in junkCategories
                                Pill("${cat.emoji} ${cat.title} ${counts[cat] ?: 0}", on) { onToggleCategory(cat, !on) }
                            }
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }, key = "toolbar") {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 16.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${junk.size} Bilder · nach Score sortiert",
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
            onDelete = onDeleteSelected,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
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
