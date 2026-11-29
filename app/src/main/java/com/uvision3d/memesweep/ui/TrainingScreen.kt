package com.uvision3d.memesweep.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.uvision3d.memesweep.TrainingStats
import com.uvision3d.memesweep.data.MediaItem
import com.uvision3d.memesweep.data.PersonalModel

/**
 * Trainings-Modus: zeigt Bilder, bei denen die KI unsicher ist. Du sagst "Meme" oder
 * "kein Meme" – daraus lernt das persönliche Modell (komplett auf dem Handy).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrainingScreen(
    queue: List<MediaItem>,
    stats: TrainingStats,
    snackbar: SnackbarHostState,
    onLabel: (Long, Boolean) -> Unit,
    onDone: () -> Unit,
    onReset: () -> Unit,
) {
    var skipped by remember { mutableStateOf(setOf<Long>()) }
    val current = queue.firstOrNull { it.id !in skipped }
    val goal = PersonalModel.MIN_PER_CLASS
    val progress = (minOf(stats.positives, goal) + minOf(stats.negatives, goal)) / (2f * goal)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("🎯 Meme-Training") },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Fertig")
                    }
                },
                actions = { TextButton(onClick = onReset) { Text("Zurücksetzen") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "😂 ${stats.positives} Memes · 🙅 ${stats.negatives} keine",
                style = MaterialTheme.typography.titleMedium,
            )
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
            Text(
                if (stats.positives >= goal && stats.negatives >= goal) {
                    "Genug für dein eigenes Modell ✅ Jedes weitere Beispiel macht es besser."
                } else {
                    "Ab $goal Beispielen je Sorte lernt die App mit. Die KI zeigt dir die Fälle, bei denen sie unsicher ist."
                },
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )

            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                if (current == null) {
                    Text("Keine unsicheren Bilder mehr 🎉\nTippe oben links auf ← zum Anwenden.", textAlign = TextAlign.Center)
                } else {
                    AsyncImage(
                        model = current.uri,
                        contentDescription = current.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            if (current != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { onLabel(current.id, false) },
                        modifier = Modifier.weight(1f).height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    ) { Text("🙅 Kein Meme") }
                    Button(
                        onClick = { onLabel(current.id, true) },
                        modifier = Modifier.weight(1f).height(56.dp),
                    ) { Text("😂 Meme") }
                }
                TextButton(onClick = { skipped = skipped + current.id }) { Text("Überspringen / weiß nicht") }
            }
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("✅ Fertig & anwenden") }
        }
    }
}
