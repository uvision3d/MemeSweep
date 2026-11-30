package com.uvision3d.memesweep.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.uvision3d.memesweep.data.Candidate
import com.uvision3d.memesweep.data.Category
import com.uvision3d.memesweep.data.Group
import com.uvision3d.memesweep.data.selKey

/** Tab "Stöbern": alle Kategorien als gruppierte iOS-Liste. */
@Composable
fun BrowseTab(counts: Map<Category, Int>, onOpen: (Category) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().background(Ios.colors.background),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 32.dp),
    ) {
        item { LargeTitle("Stöbern") }
        item {
            Text(
                "Alle Kategorien deiner Galerie. Was du davon unnütz findest, hakst du unter „Aufräumen“ an.",
                style = MaterialTheme.typography.bodyMedium,
                color = Ios.colors.secondaryLabel,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        for (group in Group.entries) {
            item(key = group.name) {
                Column {
                    SectionHeader(group.title.substringAfter(' '))
                    InsetGroup {
                        Category.entries.filter { it.group == group }.forEachIndexed { i, cat ->
                            if (i > 0) RowDivider(inset = 58)
                            val n = counts[cat] ?: 0
                            GroupRow(
                                title = cat.title,
                                subtitle = cat.subtitle,
                                emoji = cat.emoji,
                                value = n.toString(),
                                chevron = true,
                                enabled = n > 0,
                                onClick = { onOpen(cat) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Unterseite einer Kategorie: Raster, "Auswählen"-Modus wie in iOS Fotos. */
@Composable
fun CategoryScreen(
    category: Category,
    candidates: List<Candidate>,
    selected: Set<Long>,
    onBack: () -> Unit,
    onToggle: (Candidate) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onPreview: (Candidate) -> Unit,
    onKeepSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
) {
    var selecting by rememberSaveable { mutableStateOf(false) }
    val sel = remember(candidates, selected) { candidates.filter { it.selKey in selected } }
    val allSelected = candidates.isNotEmpty() && sel.size == candidates.size

    Box(Modifier.fillMaxSize().background(Ios.colors.background)) {
        Column(Modifier.fillMaxSize()) {
            NavBar(
                title = "${category.emoji} ${category.title}",
                backLabel = "Stöbern",
                onBack = onBack,
            ) {
                TextAction(if (selecting) "Fertig" else "Auswählen", enabled = candidates.isNotEmpty()) {
                    if (selecting) onSelectAll(false)
                    selecting = !selecting
                }
            }
            PhotoGrid(
                candidates = candidates,
                selected = selected,
                selectionMode = selecting,
                onToggle = onToggle,
                onPreview = onPreview,
                emptyText = "Keine Bilder in dieser Kategorie ✨",
                header = {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "info") {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text(category.subtitle, style = MaterialTheme.typography.bodyMedium, color = Ios.colors.secondaryLabel)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (selecting) "Tippe Bilder zum Auswählen an." else "Tippen = Vorschau · „Auswählen“ zum Löschen",
                                style = MaterialTheme.typography.bodySmall,
                                color = Ios.colors.tertiaryLabel,
                            )
                            if (selecting) {
                                TextAction(if (allSelected) "Keine" else "Alle auswählen") { onSelectAll(!allSelected) }
                            }
                        }
                    }
                },
            )
        }
        if (selecting) {
            SelectionBar(
                count = sel.size,
                bytes = sel.sumOf { it.item.sizeBytes },
                onKeep = onKeepSelected,
                onDelete = onDeleteSelected,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
