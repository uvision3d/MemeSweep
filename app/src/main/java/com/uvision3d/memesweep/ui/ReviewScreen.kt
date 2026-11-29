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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.uvision3d.memesweep.data.Candidate
import com.uvision3d.memesweep.data.Category
import com.uvision3d.memesweep.data.Classifier
import com.uvision3d.memesweep.data.selKey
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    title: String,
    candidates: List<Candidate>,
    selected: Set<Long>,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onToggle: (Candidate) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onKeep: () -> Unit,
    onTrash: () -> Unit,
    onKeepOne: (Candidate) -> Unit,
    onExcludeFolder: (Candidate) -> Unit,
    onMarkJunk: (Candidate) -> Unit,
    emptyText: String = "Alles clean hier ✨",
    header: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val selectedHere = candidates.filter { it.selKey in selected }
    val allSelected = candidates.isNotEmpty() && selectedHere.size == candidates.size
    val selectedBytes = selectedHere.sumOf { it.item.sizeBytes }
    var confirm by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Candidate?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                    }
                },
                actions = {
                    TextButton(onClick = { onSelectAll(!allSelected) }) {
                        Text(if (allSelected) "Keine" else "Alle")
                    }
                },
            )
        },
        bottomBar = {
            BottomAppBar {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onKeep,
                        enabled = selectedHere.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                    ) { Text("Behalten") }
                    Button(
                        onClick = { confirm = true },
                        enabled = selectedHere.isNotEmpty(),
                        modifier = Modifier.weight(1.4f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text("Löschen (${selectedHere.size} · ${Formatter.formatShortFileSize(context, selectedBytes)})")
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(110.dp),
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (header != null) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "header") { header() }
            }
            if (candidates.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        Text(emptyText)
                    }
                }
            }
            run {
                items(candidates, key = { it.item.id }) { cand ->
                    Tile(
                        cand = cand,
                        isSelected = cand.selKey in selected,
                        onClick = { onToggle(cand) },
                        onLongClick = { preview = cand },
                    )
                }
            }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("${selectedHere.size} Bilder löschen?") },
            text = {
                Text(
                    "Sie wandern in den Papierkorb und sind dort ca. 30 Tage wiederherstellbar. " +
                        "Danach bestätigt Android das nochmal."
                )
            },
            confirmButton = {
                TextButton(onClick = { confirm = false; onTrash() }) { Text("Ab damit 🗑️") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Doch nicht") } },
        )
    }

    preview?.let { cand ->
        PreviewDialog(
            cand = cand,
            onDismiss = { preview = null },
            onKeep = { preview = null; onKeepOne(cand) },
            onExcludeFolder = { preview = null; onExcludeFolder(cand) },
            onMarkJunk = { preview = null; onMarkJunk(cand) },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tile(cand: Candidate, isSelected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(shape)
            .then(
                if (isSelected) Modifier.border(3.dp, MaterialTheme.colorScheme.error, shape) else Modifier
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        AsyncImage(
            model = cand.item.uri,
            contentDescription = cand.item.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (isSelected) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
            Icon(
                Icons.Default.CheckCircle,
                contentDescription = "Ausgewählt",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(22.dp)
                    .background(Color.White, CircleShape),
            )
        }
        if (cand.reasons.firstOrNull()?.startsWith("⭐") == true) {
            Text(
                "⭐",
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp),
            )
        }
        if (cand.score != null && cand.score > 0f) {
            Text(
                "${(cand.score * 100).toInt()} %",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp),
            )
        }
        if (cand.importantReason != null) {
            Text(
                "🛡️",
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun PreviewDialog(
    cand: Candidate,
    onDismiss: () -> Unit,
    onKeep: () -> Unit,
    onExcludeFolder: () -> Unit,
    onMarkJunk: () -> Unit,
) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
        ) {
            AsyncImage(
                model = cand.item.uri,
                contentDescription = cand.item.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp).aspectRatio(
                    if (cand.item.width > 0 && cand.item.height > 0) {
                        (cand.item.width.toFloat() / cand.item.height).coerceIn(0.4f, 2.5f)
                    } else 1f
                ),
            )
            Text(cand.item.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            Text(
                "${cand.item.relativePath} · ${Formatter.formatShortFileSize(context, cand.item.sizeBytes)} · " +
                    DateFormat.getDateInstance().format(Date(cand.item.timestampMs)),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                cand.score?.let { "${(it * 100).toInt()} % · " }.orEmpty() + "Warum:\n" + cand.reasons.joinToString("\n") { "• $it" },
                style = MaterialTheme.typography.bodySmall,
            )
            cand.importantReason?.let {
                Text("🛡️ Geschützt: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = onExcludeFolder, modifier = Modifier.weight(1f)) {
                    Text("📁 Ordner ignorieren", maxLines = 1)
                }
                Button(onClick = onKeep, modifier = Modifier.weight(1f)) {
                    Text("💚 Behalten", maxLines = 1)
                }
            }
            // Training direkt aus der Vorschau: "Behalten" zählt automatisch als "nicht unnütz".
            OutlinedButton(
                onClick = onMarkJunk,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            ) {
                Text("🗑️ Ist unnütz – App lernt mit")
            }
        }
    }
}
