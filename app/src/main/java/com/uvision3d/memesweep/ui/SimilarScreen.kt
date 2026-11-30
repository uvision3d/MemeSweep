package com.uvision3d.memesweep.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.uvision3d.memesweep.data.Candidate
import com.uvision3d.memesweep.data.selKey

/** Stufen für "Ähnliche Bilder" – kalibriert auf MobileCLIP (fremde Fotos ~0,27, Kopien ≥ 0,94). */
enum class Similarity(val label: String, val min: Float) {
    SAME("Fast gleich", 0.90f),
    VERY("Sehr ähnlich", 0.75f),
    THEME("Ähnliches Motiv", 0.60f),
}

/** Seite "Ähnliche Bilder": Ausgangsbild vorne, danach alle ähnlichen – kategorieübergreifend. */
@Composable
fun SimilarScreen(
    results: List<Candidate>,
    level: Similarity,
    selected: Set<Long>,
    onLevel: (Similarity) -> Unit,
    onBack: () -> Unit,
    onToggle: (Candidate) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onPreview: (Candidate) -> Unit,
    onKeepSelected: () -> Unit,
    keepLabel: String = "Behalten",
    onDeleteSelected: () -> Unit,
) {
    val sel = remember(results, selected) { results.filter { it.selKey in selected } }
    val others = (results.size - 1).coerceAtLeast(0)
    val allSelected = results.isNotEmpty() && sel.size == results.size

    Box(Modifier.fillMaxSize().background(Ios.colors.background)) {
        Column(Modifier.fillMaxSize()) {
            NavBar(title = "Ähnliche Bilder", backLabel = "Zurück", onBack = onBack) {
                TextAction(if (allSelected) "Keine" else "Alle", enabled = results.size > 1) { onSelectAll(!allSelected) }
            }
            PhotoGrid(
                candidates = results,
                selected = selected,
                selectionMode = true,
                onToggle = onToggle,
                onPreview = onPreview,
                emptyText = "Für dieses Bild gibt es keinen Fingerabdruck – erst scannen lassen.",
                header = {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "segments") {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                "Zeigt Bilder, die dem Ausgangsbild ⭐ ähneln – egal in welcher Kategorie. Oben wählst du, wie ähnlich sie sein müssen. Praktisch, um Serien und Kopien auf einen Schlag aufzuräumen.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Ios.colors.secondaryLabel,
                                modifier = Modifier.padding(bottom = 12.dp),
                            )
                            Segmented(Similarity.entries, level, { it.label }, onLevel)
                            Text(
                                if (others == 0) "Keine weiteren Bilder in dieser Stufe – probier eine gröbere."
                                else "$others ähnliche Bilder · ⭐ = Ausgangsbild · Tippen = auswählen",
                                style = MaterialTheme.typography.bodySmall,
                                color = Ios.colors.secondaryLabel,
                                modifier = Modifier.padding(top = 10.dp),
                            )
                        }
                    }
                },
            )
        }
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

/** iOS-Segment-Umschalter. */
@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    // Aktives Segment: hell = Weiß (wie iOS), dunkel = erhöhtes Grau.
    val activeBg = if (androidx.compose.foundation.isSystemInDarkTheme()) Ios.colors.elevated else Ios.colors.card
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(Ios.colors.fill)
            .padding(2.dp),
    ) {
        options.forEach { option ->
            val on = option == selected
            Text(
                label(option),
                style = MaterialTheme.typography.labelMedium,
                color = Ios.colors.label,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (on) activeBg else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { onSelect(option) }
                    .padding(vertical = 7.dp),
            )
        }
    }
}
