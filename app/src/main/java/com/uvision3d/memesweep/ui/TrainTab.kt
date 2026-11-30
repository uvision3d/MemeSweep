package com.uvision3d.memesweep.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.uvision3d.memesweep.TrainCard
import com.uvision3d.memesweep.TrainingStats
import com.uvision3d.memesweep.data.MediaItem
import com.uvision3d.memesweep.data.PersonalModel
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/**
 * Tab "Trainieren": Swipe-Karten. ⬅️ unnütz · ➡️ behalten.
 * Die App zeigt die Bilder, bei denen sie am unsichersten ist.
 */
@Composable
fun TrainTab(
    queue: List<TrainCard>,
    stats: TrainingStats,
    onLabel: (Long, Boolean) -> Unit,
    onApply: () -> Unit,
    trainCategories: Set<com.uvision3d.memesweep.data.Category> = emptySet(),
    counts: Map<com.uvision3d.memesweep.data.Category, Int> = emptyMap(),
    onToggleTrainCategory: (com.uvision3d.memesweep.data.Category, Boolean) -> Unit = { _, _ -> },
) {
    var skipped by remember { mutableStateOf(setOf<Long>()) }
    var answeredNow by remember { mutableIntStateOf(0) }
    val cards = remember(queue, skipped) { queue.filter { it.item.id !in skipped } }
    val goal = PersonalModel.MIN_PER_CLASS
    val progress = (minOf(stats.junk, goal) + minOf(stats.keep, goal)) / (2f * goal)

    Column(Modifier.fillMaxSize().background(Ios.colors.background)) {
        LargeTitle("Trainieren") {
            TextAction("Anwenden", enabled = answeredNow > 0) {
                onApply()
                answeredNow = 0
            }
        }
        PageIntro("Bring der App bei, was für dich unnütz ist: nach links wischen = unnütz, nach rechts = behalten. Ab 5× „Unnütz“ und 5× „Behalten“ lernt sie deinen Geschmack und findet mehr Passendes. „Anwenden“ übernimmt deine Antworten.")
        // Begrenzte Höhe + eigenes Scrollen: aufgeklappt hat die Liste ~30 Kategorien.
        Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
        CategoryPanel(
            title = "🎯 Trainieren für",
            emptyText = "Alle Bilder – tippe, um gezielt Kategorien zu trainieren",
            choices = com.uvision3d.memesweep.data.Category.entries.filter { !it.protect },
            selected = trainCategories,
            counts = counts,
            onToggle = onToggleTrainCategory,
            checkMark = "🎯",
            footer = "Du bekommst nur Karten aus den angehakten Kategorien. Nichts angehakt = alle Bilder.",
        )
        }
        Spacer(Modifier.height(8.dp))
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(
                if (stats.personalActive) "🗑️ ${stats.junk}× unnütz · 💚 ${stats.keep}× behalten · 🧠 dein Modell ist aktiv"
                else "🗑️ ${minOf(stats.junk, goal)} von $goal× unnütz · 💚 ${minOf(stats.keep, goal)} von $goal× behalten",
                style = MaterialTheme.typography.bodyMedium,
                color = Ios.colors.secondaryLabel,
            )
            if (!stats.personalActive) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(4.dp)),
                    color = Ios.colors.blue,
                    trackColor = Ios.colors.fill,
                    drawStopIndicator = {},
                )
                Text(
                    "Noch ${maxOf(0, goal - stats.junk)}× „Unnütz“ und ${maxOf(0, goal - stats.keep)}× „Behalten“, dann lernt die App mit.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ios.colors.tertiaryLabel,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (cards.isEmpty()) {
                Text(
                    if (trainCategories.isEmpty()) "Alles beantwortet 🎉\nTippe oben auf „Anwenden“."
                    else "In diesen Kategorien ist alles beantwortet 🎉\nWähl oben andere oder tippe auf „Anwenden“.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Ios.colors.secondaryLabel,
                    textAlign = TextAlign.Center,
                )
            } else {
                // Nächste Karte dahinter (leicht kleiner), aktuelle oben drauf.
                cards.getOrNull(1)?.let { next ->
                    key(next.item.id) { CardFace(next.item, Modifier.graphicsLayer { scaleX = 0.94f; scaleY = 0.94f; alpha = 0.7f }) }
                }
                key(cards.first().item.id) {
                    SwipeCard(cards.first().item) { junk ->
                        onLabel(cards.first().item.id, junk)
                        answeredNow++
                    }
                }
            }
        }

        cards.firstOrNull()?.let { current ->
            // Woher kommt das Bild – und warum fragt die App?
            Column(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (current.categories.isNotEmpty()) {
                    Text(
                        current.categories.joinToString("  ·  ") { "${it.emoji} ${it.title}" },
                        style = MaterialTheme.typography.labelLarge,
                        color = Ios.colors.label,
                        textAlign = TextAlign.Center,
                    )
                }
                Text(current.reason, style = MaterialTheme.typography.bodySmall, color = Ios.colors.secondaryLabel, textAlign = TextAlign.Center)
            }
            Row(
                Modifier.fillMaxWidth().padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundButton("🗑️", Ios.colors.red, "Unnütz") { onLabel(current.item.id, true); answeredNow++ }
                RoundButton("⏭️", Ios.colors.secondaryLabel, "Weiß nicht", small = true) { skipped = skipped + current.item.id }
                RoundButton("💚", Ios.colors.green, "Behalten") { onLabel(current.item.id, false); answeredNow++ }
            }
        }
    }
}

@Composable
private fun SwipeCard(item: MediaItem, onSwiped: (junk: Boolean) -> Unit) {
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
        val threshold = widthPx * 0.3f
        val progress = (offset.value / threshold).coerceIn(-1f, 1f)
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = offset.value
                    rotationZ = offset.value / widthPx * 12f
                }
                .pointerInput(item.id) {
                    detectDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (abs(offset.value) > threshold) {
                                    val dir = sign(offset.value)
                                    offset.animateTo(dir * widthPx * 1.6f, tween(220))
                                    onSwiped(dir < 0) // nach links = unnütz
                                } else {
                                    offset.animateTo(0f, spring())
                                }
                            }
                        },
                        onDragCancel = { scope.launch { offset.animateTo(0f, spring()) } },
                    ) { change, drag ->
                        change.consume()
                        scope.launch { offset.snapTo(offset.value + drag.x) }
                    }
                },
        ) {
            CardFace(item, Modifier.fillMaxSize())
            Stamp("UNNÜTZ", Ios.colors.red, Modifier.align(Alignment.TopEnd).alpha((-progress).coerceAtLeast(0f)))
            Stamp("BEHALTEN", Ios.colors.green, Modifier.align(Alignment.TopStart).alpha(progress.coerceAtLeast(0f)))
        }
    }
}

@Composable
private fun CardFace(item: MediaItem, modifier: Modifier) {
    Box(
        modifier
            .shadow(12.dp, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(Ios.colors.card),
    ) {
        AsyncImage(
            model = item.uri,
            contentDescription = item.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun Stamp(text: String, color: Color, modifier: Modifier) {
    Text(
        text,
        color = color,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
        modifier = modifier
            .padding(20.dp)
            .graphicsLayer { rotationZ = if (text == "UNNÜTZ") 12f else -12f }
            .border(3.dp, color, RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun RoundButton(icon: String, color: Color, label: String, small: Boolean = false, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(if (small) 52.dp else 68.dp)
                .shadow(6.dp, CircleShape)
                .clip(CircleShape)
                .background(Ios.colors.card)
                .border(1.dp, color.copy(alpha = 0.35f), CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Text(icon, style = if (small) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge) }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Ios.colors.secondaryLabel)
    }
}
