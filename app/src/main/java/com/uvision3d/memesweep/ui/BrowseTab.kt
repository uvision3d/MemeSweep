package com.uvision3d.memesweep.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.uvision3d.memesweep.data.Candidate
import com.uvision3d.memesweep.data.Category
import com.uvision3d.memesweep.data.selKey

/**
 * Tab "Stöbern": mehrere Kategorien gleichzeitig anhaken (👁) – darunter alle Bilder daraus
 * in einem Raster, jedes Bild nur einmal, neueste zuerst. Tippen = auswählen, lang = Vorschau.
 */
@Composable
fun BrowseTab(
    candidates: List<Candidate>,
    counts: Map<Category, Int>,
    shownCategories: Set<Category>,
    onToggleCategory: (Category, Boolean) -> Unit,
    selected: Set<Long>,
    onToggle: (Candidate) -> Unit,
    onSelectAll: (List<Candidate>, Boolean) -> Unit,
    onPreview: (Candidate) -> Unit,
    onKeepSelected: (List<Candidate>) -> Unit,
    onDeleteSelected: (List<Candidate>) -> Unit,
    keepLabelFor: (List<Candidate>) -> String,
) {
    val list = remember(candidates, shownCategories) {
        candidates.filter { it.category in shownCategories }
            .distinctBy { it.item.id }
            .sortedByDescending { it.item.timestampMs }
    }
    val sel = remember(list, selected) { list.filter { it.selKey in selected } }
    val byCategory = remember(candidates) { candidates.groupBy { it.category } }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val allSelected = list.isNotEmpty() && sel.size == list.size

    Box(Modifier.fillMaxSize().background(Ios.colors.background)) {
        PhotoGrid(
            candidates = list,
            selected = selected,
            selectionMode = true,
            onToggle = onToggle,
            onPreview = onPreview,
            emptyText = if (shownCategories.isEmpty()) "Hak oben Kategorien an, um sie anzuzeigen ☝️" else "Keine Bilder in diesen Kategorien ✨",
            header = {
                fullItem("title") {
                    LargeTitle(
                        "Stöbern",
                        subtitle = "Deine Bilder nach Kategorien – auch mehrere gleichzeitig. Hier ist nichts vorausgewählt, du entscheidest selbst.",
                        extraBottom = 36.dp,
                    )
                }
                fullItem("panel") {
                    Column(Modifier.pullUp(36.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val withImages = Category.entries.filter { (counts[it] ?: 0) > 0 }
                        val visible = if (showAll || shownCategories.isEmpty()) withImages else withImages.filter { it in shownCategories }
                        visible.forEach { cat ->
                            val members = byCategory[cat].orEmpty()
                            CategoryCard(
                                cat = cat,
                                count = counts[cat] ?: 0,
                                bytes = members.sumOf { it.item.sizeBytes },
                                thumb = members.firstOrNull()?.item?.uri,
                                on = cat in shownCategories,
                                onToggle = { onToggleCategory(cat, cat !in shownCategories) },
                            )
                        }
                        if (shownCategories.isNotEmpty()) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                TextAction(if (showAll) "Nur Auswahl zeigen" else "Weitere Kategorien (${withImages.size - visible.size})") { showAll = !showAll }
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
                            Text("Deine Auswahl · ${list.size} Bilder", style = MaterialTheme.typography.titleMedium, color = Ios.colors.label)
                            Text("Tippen = auswählen · lang = Vorschau", style = MaterialTheme.typography.bodySmall, color = Ios.colors.secondaryLabel)
                        }
                        IosButton(if (allSelected) "Keine" else "Alle", filled = false, enabled = list.isNotEmpty()) {
                            onSelectAll(list, !allSelected)
                        }
                    }
                }
            },
        )
        SelectionBar(
            count = sel.size,
            bytes = sel.sumOf { it.item.sizeBytes },
            onKeep = { onKeepSelected(list) },
            onDelete = { onDeleteSelected(list) },
            keepLabel = keepLabelFor(list),
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/** Kategorie-Karte wie in der Referenz: Bild links, fetter Titel, graue Beschreibung, Meta-Zeile, Häkchen rechts. */
@Composable
private fun CategoryCard(cat: Category, count: Int, bytes: Long, thumb: android.net.Uri?, on: Boolean, onToggle: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .softShadow(shape, Ios.colors.shadow)
            .clip(shape)
            .background(Ios.colors.card)
            .then(if (on) Modifier.border(2.dp, Ios.colors.accent, shape) else Modifier)
            .clickable(onClick = onToggle)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(Ios.colors.fill), contentAlignment = Alignment.Center) {
            if (thumb != null) {
                coil3.compose.AsyncImage(model = thumb, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text(cat.emoji, style = MaterialTheme.typography.titleLarge)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("${cat.emoji} ${cat.title}", style = MaterialTheme.typography.titleMedium, color = Ios.colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(cat.subtitle, style = MaterialTheme.typography.bodySmall, color = Ios.colors.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "🖼️ $count  ·  💾 ${android.text.format.Formatter.formatShortFileSize(context, bytes)}",
                style = MaterialTheme.typography.labelMedium,
                color = Ios.colors.secondaryLabel,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(if (on) Ios.colors.accent else Color.Transparent)
                .border(2.dp, if (on) Ios.colors.accent else Ios.colors.tertiaryLabel, CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (on) Text("✓", style = MaterialTheme.typography.labelMedium, color = Color.White) }
    }
}
