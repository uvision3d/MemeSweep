package com.uvision3d.memesweep.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.uvision3d.memesweep.data.Tuning
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TuningScreen(
    initial: Tuning,
    onBack: () -> Unit,
    onApply: (Tuning) -> Unit,
    onReset: () -> Unit,
) {
    var t by remember { mutableStateOf(initial) }
    fun pct(v: Float) = "${(v * 100).roundToInt()} %"

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("🎚️ Feinjustieren") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                    }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
        ) {
            Text("🗑️ Unnütz-Score", style = MaterialTheme.typography.titleLarge)
            Setting(
                title = "Ab wann vorauswählen?",
                value = pct(t.junkPreselect),
                hint = "Bilder ab diesem Unnütz-Score sind in der Liste schon angehakt. Höher = vorsichtiger.",
            ) {
                Slider(value = t.junkPreselect, onValueChange = { t = t.copy(junkPreselect = it) }, valueRange = 0.5f..0.99f)
            }
            Setting(
                title = "Wie sehr zählt dein Training?",
                value = pct(t.personalWeight),
                hint = "0 % = nur deine Kategorien, 100 % = nur dein persönliches Modell. " +
                    "Greift erst ab 5 Antworten je Sorte.",
            ) {
                Slider(value = t.personalWeight, onValueChange = { t = t.copy(personalWeight = it) }, valueRange = 0f..1f)
            }
            Setting(
                title = "Training schlägt eigene Funde vor ab",
                value = pct(t.junkShow),
                hint = "Ab hier zeigt dein Training auch Bilder, die in keiner angehakten Kategorie sind. " +
                    "Niedriger = mehr Funde, aber auch mehr Fehlalarme.",
            ) {
                Slider(value = t.junkShow, onValueChange = { t = t.copy(junkShow = it) }, valueRange = 0.5f..0.99f)
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Kamerafotos vorauswählen", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Aus: eigene Fotos (DCIM/Camera) musst du immer selbst antippen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = t.cameraPreselect, onCheckedChange = { t = t.copy(cameraPreselect = it) })
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Text("😂 Meme-Erkennung", style = MaterialTheme.typography.titleLarge)
            Setting(
                title = "Ab wann ist es ein Meme?",
                value = pct(t.memeShow),
                hint = "Niedriger = mehr Bilder landen in der Kategorie Memes.",
            ) {
                Slider(value = t.memeShow, onValueChange = { t = t.copy(memeShow = it) }, valueRange = 0.3f..0.95f)
            }
            Setting(
                title = "Text, damit ein Meme als sicher gilt",
                value = "${t.minTextChars} Zeichen",
                hint = "Fotos von Leuten haben kaum Text, Memes fast immer. Ohne genug Text zählt ein Meme höchstens 60 %.",
            ) {
                Slider(
                    value = t.minTextChars.toFloat(),
                    onValueChange = { t = t.copy(minTextChars = it.roundToInt()) },
                    valueRange = 0f..60f,
                    steps = 59,
                )
            }

            Spacer(Modifier.height(16.dp))
            Button(onClick = { onApply(t) }, modifier = Modifier.fillMaxWidth()) { Text("✅ Übernehmen") }
            OutlinedButton(onClick = onReset, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text("Auf Standard zurücksetzen")
            }
            Text(
                "Änderungen wirken sofort – kein neuer Scan nötig.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun Setting(title: String, value: String, hint: String, slider: @Composable () -> Unit) {
    Column(Modifier.padding(vertical = 10.dp)) {
        Text("$title  ·  $value", style = MaterialTheme.typography.titleMedium)
        slider()
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
