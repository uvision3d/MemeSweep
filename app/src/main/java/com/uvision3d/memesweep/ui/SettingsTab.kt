package com.uvision3d.memesweep.ui

import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.uvision3d.memesweep.TrainingStats
import com.uvision3d.memesweep.UpdateState
import com.uvision3d.memesweep.data.Tuning
import kotlin.math.roundToInt

/** Tab "Einstellungen": Feinjustieren, Galerie, Training, App. */
@Composable
fun SettingsTab(
    tuning: Tuning,
    stats: TrainingStats,
    keptCount: Int,
    excludedFolders: Int,
    update: UpdateState,
    installedVersion: String,
    onTuning: (Tuning) -> Unit,
    onResetTuning: () -> Unit,
    onFolders: () -> Unit,
    onResetKept: () -> Unit,
    onResetTraining: () -> Unit,
    onRescan: () -> Unit,
    onCheckUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    personsCount: Int = 0,
    onPersons: () -> Unit = {},
) {
    val context = LocalContext.current
    // Lokale Kopie: Regler bewegen sich flüssig, angewendet wird beim Loslassen.
    var t by remember(tuning) { mutableStateOf(tuning) }
    var canManage by remember { mutableStateOf(MediaStore.canManageMedia(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { canManage = MediaStore.canManageMedia(context) }
    fun pct(v: Float) = "${(v * 100).roundToInt()} %"
    fun score(v: Float) = "${(v * 100).roundToInt().coerceIn(0, 99)}"

    LazyColumn(
        Modifier.fillMaxSize().background(Ios.colors.background),
        contentPadding = PaddingValues(bottom = 40.dp),
    ) {
        item {
            LargeTitle(
                "Einstellungen",
                subtitle = "Stell ein, wie streng Kash sortiert. Änderungen wirken sofort – kein neuer Scan nötig.",
            )
        }

        if (update !is UpdateState.None) {
            item { Column(Modifier.padding(top = 12.dp)) { UpdateBanner(update, installedVersion, onInstallUpdate) } }
        }

        item {
            SectionHeader("Darstellung")
            Column(Modifier.padding(horizontal = 16.dp)) {
                Segmented(UiMode.entries, UiModeStore.mode, { it.label }) { UiModeStore.set(context, it) }
            }
            SectionFooter(
                when (UiModeStore.mode) {
                    UiMode.SYSTEM -> "Folgt der Einstellung deines Handys (gerade ${if (androidx.compose.foundation.isSystemInDarkTheme()) "dunkel" else "hell"})."
                    UiMode.LIGHT -> "Kash ist immer hell – egal, was am Handy eingestellt ist."
                    UiMode.DARK -> "Kash ist immer dunkel – egal, was am Handy eingestellt ist."
                },
            )
        }

        item {
            SectionHeader("Kash Score")
            InsetGroup {
                SliderRow("Vorauswählen ab Kash Score", score(t.junkPreselect), t.junkPreselect, 0.5f..0.99f,
                    onChange = { t = t.copy(junkPreselect = it) }, onDone = { onTuning(t) })
                RowDivider()
                SliderRow("Gewicht deines Trainings", pct(t.personalWeight), t.personalWeight, 0f..1f,
                    onChange = { t = t.copy(personalWeight = it) }, onDone = { onTuning(t) })
                RowDivider()
                SliderRow("Eigene Funde des Trainings ab Kash Score", score(t.junkShow), t.junkShow, 0.5f..0.99f,
                    onChange = { t = t.copy(junkShow = it) }, onDone = { onTuning(t) })
                RowDivider()
                GroupRow(
                    title = "Kamerafotos vorauswählen",
                    trailing = {
                        IosSwitch(t.cameraPreselect) { t = t.copy(cameraPreselect = it); onTuning(t) }
                    },
                )
            }
            SectionFooter(
                "Höhere Vorauswahl = vorsichtiger. Dein Training greift ab 5 Antworten je Sorte und findet dann " +
                    "auch Trash außerhalb deiner Kategorien.",
            )
        }

        item {
            SectionHeader("Meme-Erkennung")
            InsetGroup {
                SliderRow("Meme ab KI-Sicherheit", pct(t.memeShow), t.memeShow, 0.3f..0.95f,
                    onChange = { t = t.copy(memeShow = it) }, onDone = { onTuning(t) })
                RowDivider()
                SliderRow("Text für sichere Memes", "${t.minTextChars} Zeichen", t.minTextChars.toFloat(), 0f..60f,
                    onChange = { t = t.copy(minTextChars = it.roundToInt()) }, onDone = { onTuning(t) })
            }
            SectionFooter("Memes ohne genug Text bekommen höchstens Kash Score 60 – Fotos von Leuten haben kaum Text.")
        }

        item {
            SectionHeader("Gesichtserkennung")
            InsetGroup {
                SliderRow("Gleiche Person ab", pct(t.faceThreshold), t.faceThreshold, 0.3f..0.8f,
                    onChange = { t = t.copy(faceThreshold = it) }, onDone = { onTuning(t) })
            }
            SectionFooter("Höher = strenger (weniger falsche Treffer, aber manche Fotos werden nicht erkannt). Standard 45 %.")
        }

        item {
            SectionHeader("Galerie")
            InsetGroup {
                GroupRow("Personen", emoji = "👤", 
                    value = if (personsCount > 0) "$personsCount" else null, chevron = true, onClick = onPersons)
                RowDivider(inset = 72)
                GroupRow("Ordner ausschließen", emoji = "📁", 
                    value = if (excludedFolders > 0) "$excludedFolders" else null, chevron = true, onClick = onFolders)
                RowDivider(inset = 72)
                GroupRow("Neu scannen", emoji = "🔄", onClick = onRescan)
                RowDivider(inset = 72)
                GroupRow(
                    "Trash ohne Android-Nachfrage",
                    subtitle = if (canManage) "Aktiv – Kash fragt trotzdem selbst" else "Berechtigung „Medienverwaltung“",
                    emoji = "⚡",
                    emojiTint = Ios.colors.orange.copy(alpha = 0.2f),
                    chevron = !canManage,
                    onClick = if (canManage) null else {
                        {
                            context.startActivity(
                                Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA).setData(Uri.parse("package:${context.packageName}"))
                            )
                        }
                    },
                )
            }
        }

        item {
            SectionHeader("Training")
            InsetGroup {
                GroupRow("Antworten", value = "🗑️ ${stats.junk} · 💚 ${stats.keep}")
                RowDivider()
                GroupRow("Persönliches Modell", value = if (stats.personalActive) "Aktiv" else "Noch nicht")
                RowDivider()
                GroupRow("Alle Keep-Bilder freigeben", value = "$keptCount", titleColor = Ios.colors.accentDark, enabled = keptCount > 0, onClick = onResetKept)
                RowDivider()
                GroupRow("Training zurücksetzen", titleColor = Ios.colors.red, onClick = onResetTraining)
                RowDivider()
                GroupRow("Regler auf Standard", titleColor = Ios.colors.red, onClick = onResetTuning)
            }
        }

        item {
            SectionHeader("App")
            InsetGroup {
                GroupRow("Version", value = "v$installedVersion")
                RowDivider()
                GroupRow("Nach Updates suchen", titleColor = Ios.colors.accentDark, onClick = onCheckUpdate)
            }
            SectionFooter(
                "🛡️ Alles läuft auf deinem Handy, nichts wird hochgeladen. Favoriten, Bilder mit QR-Code, " +
                    "Ausweise und Kinderfotos werden nie vorausgewählt. Gelöschtes liegt 30 Tage im Papierkorb.",
            )
        }
    }
}

@Composable
private fun SliderRow(
    title: String,
    value: String,
    current: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Ios.colors.label, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.labelLarge, color = Ios.colors.accentDark)
        }
        KashSlider(current, range, onChange, onDone)
    }
}

/** Schieberegler wie im Board: runde Spur in Teal, runder weißer Knopf mit Teal-Rand. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KashSlider(
    current: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
) {
    val accent = Ios.colors.accent
    val fill = Ios.colors.fill
    Slider(
        value = current,
        onValueChange = onChange,
        onValueChangeFinished = onDone,
        valueRange = range,
        thumb = {
            Box(
                Modifier
                    .size(26.dp)
                    .shadow(3.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(3.dp, accent, CircleShape),
            )
        },
        track = { state ->
            val f = ((state.value - state.valueRange.start) / (state.valueRange.endInclusive - state.valueRange.start)).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(fill)) {
                Box(Modifier.fillMaxWidth(f).height(6.dp).clip(CircleShape).background(accent))
            }
        },
    )
}

/** Schalter wie im Board: Pille in Teal (an) oder Grau (aus), weißer Knopf. */
@Composable
fun IosSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val knobX by animateDpAsState(if (checked) 22.dp else 0.dp, label = "knob")
    Box(
        Modifier
            .size(width = 52.dp, height = 30.dp)
            .clip(CircleShape)
            .background(if (checked) Ios.colors.accent else Ios.colors.fill)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(3.dp),
    ) {
        Box(Modifier.offset(x = knobX).size(24.dp).shadow(2.dp, CircleShape).clip(CircleShape).background(Color.White))
    }
}
