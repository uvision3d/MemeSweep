package com.uvision3d.memesweep.ui

import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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

    LazyColumn(
        Modifier.fillMaxSize().background(Ios.colors.background),
        contentPadding = PaddingValues(bottom = 40.dp),
    ) {
        item {
            LargeTitle("Einstellungen")
            PageIntro("Stell ein, wie streng die App sortiert und was sie berücksichtigt. Änderungen wirken sofort – ein neuer Scan ist nicht nötig.")
        }

        if (update !is UpdateState.None) {
            item { Column(Modifier.padding(top = 12.dp)) { UpdateBanner(update, installedVersion, onInstallUpdate) } }
        }

        item {
            SectionHeader("Unnütz-Score")
            InsetGroup {
                SliderRow("Vorauswählen ab", pct(t.junkPreselect), t.junkPreselect, 0.5f..0.99f,
                    onChange = { t = t.copy(junkPreselect = it) }, onDone = { onTuning(t) })
                RowDivider()
                SliderRow("Gewicht deines Trainings", pct(t.personalWeight), t.personalWeight, 0f..1f,
                    onChange = { t = t.copy(personalWeight = it) }, onDone = { onTuning(t) })
                RowDivider()
                SliderRow("Eigene Funde des Trainings ab", pct(t.junkShow), t.junkShow, 0.5f..0.99f,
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
                    "auch Unnützes außerhalb deiner Kategorien.",
            )
        }

        item {
            SectionHeader("Meme-Erkennung")
            InsetGroup {
                SliderRow("Meme ab", pct(t.memeShow), t.memeShow, 0.3f..0.95f,
                    onChange = { t = t.copy(memeShow = it) }, onDone = { onTuning(t) })
                RowDivider()
                SliderRow("Text für sichere Memes", "${t.minTextChars} Zeichen", t.minTextChars.toFloat(), 0f..60f,
                    onChange = { t = t.copy(minTextChars = it.roundToInt()) }, onDone = { onTuning(t) })
            }
            SectionFooter("Memes ohne genug Text gelten höchstens zu 60 % als unnütz – Fotos von Leuten haben kaum Text.")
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
                GroupRow("Personen", emoji = "👤", emojiTint = Ios.colors.blue.copy(alpha = 0.2f),
                    value = if (personsCount > 0) "$personsCount" else null, chevron = true, onClick = onPersons)
                RowDivider(inset = 58)
                GroupRow("Ordner ausschließen", emoji = "📁", emojiTint = Ios.colors.blue.copy(alpha = 0.2f),
                    value = if (excludedFolders > 0) "$excludedFolders" else null, chevron = true, onClick = onFolders)
                RowDivider(inset = 58)
                GroupRow("Neu scannen", emoji = "🔄", emojiTint = Ios.colors.green.copy(alpha = 0.2f), onClick = onRescan)
                RowDivider(inset = 58)
                GroupRow(
                    "Löschen ohne Android-Nachfrage",
                    subtitle = if (canManage) "Aktiv – MemeSweep fragt trotzdem selbst" else "Berechtigung „Medienverwaltung“",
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
                GroupRow("Alle Behaltenen freigeben", value = "$keptCount", titleColor = Ios.colors.blue, enabled = keptCount > 0, onClick = onResetKept)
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
                GroupRow("Nach Updates suchen", titleColor = Ios.colors.blue, onClick = onCheckUpdate)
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
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Ios.colors.label, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.bodyLarge, color = Ios.colors.secondaryLabel)
        }
        Slider(
            value = current,
            onValueChange = onChange,
            onValueChangeFinished = onDone,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Ios.colors.blue,
                inactiveTrackColor = Ios.colors.fill,
            ),
        )
    }
}

/** Grüner iOS-Schalter. */
@Composable
fun IosSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedTrackColor = Ios.colors.green,
            checkedThumbColor = Color.White,
            checkedBorderColor = Color.Transparent,
            uncheckedTrackColor = Ios.colors.fill,
            uncheckedThumbColor = Color.White,
            uncheckedBorderColor = Color.Transparent,
        ),
    )
}
