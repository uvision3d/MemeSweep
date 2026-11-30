package com.uvision3d.memesweep.ui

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
                item(span = { GridItemSpan(maxLineSpan) }, key = "title") {
                    androidx.compose.foundation.layout.Column {
                        LargeTitle("Stöbern")
                        PageIntro("Schau dir deine Bilder nach Kategorien an – auch mehrere gleichzeitig. Hier wird nichts vorgeschlagen oder vorausgewählt: Du entscheidest selbst, was du behältst oder löschst.")
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }, key = "panel") {
                    CategoryPanel(
                        title = "Kategorien anzeigen",
                        emptyText = "Noch keine – tippe zum Auswählen",
                        choices = Category.entries.toList(),
                        selected = shownCategories,
                        counts = counts,
                        onToggle = onToggleCategory,
                        checkMark = "👁",
                        initiallyExpanded = shownCategories.isEmpty(),
                        footer = "Du kannst beliebig viele Kategorien gleichzeitig anzeigen. Jedes Bild erscheint nur einmal.",
                    )
                }
                item(span = { GridItemSpan(maxLineSpan) }, key = "toolbar") {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 16.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${list.size} Bilder · Tippen = auswählen · lang = Vorschau",
                            style = MaterialTheme.typography.bodySmall,
                            color = Ios.colors.secondaryLabel,
                            modifier = Modifier.weight(1f),
                        )
                        TextAction(if (allSelected) "Keine" else "Alle auswählen", enabled = list.isNotEmpty()) {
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
