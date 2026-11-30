package com.uvision3d.memesweep.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.uvision3d.memesweep.UpdateState
import com.uvision3d.memesweep.update.Updater

/** Update-Hinweis als Karte (oben auf "Aufräumen" und in den Einstellungen). */
@Composable
fun UpdateBanner(state: UpdateState, installed: String, onInstall: () -> Unit) {
    if (state is UpdateState.None) return
    val context = LocalContext.current
    fun openBrowser() = context.startActivity(
        Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/uvision3d/memesweep/releases/latest"))
    )

    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Ios.colors.card)
            .padding(16.dp),
    ) {
        when (state) {
            is UpdateState.Available -> {
                Title("⬆️ Update auf v${state.release.version}")
                Sub("Installiert: v$installed · ${Formatter.formatShortFileSize(context, state.release.sizeBytes)}")
                if (state.release.notes.isNotBlank()) {
                    Text(
                        state.release.notes.replace("**", "").replace("*", ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = Ios.colors.secondaryLabel,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                AutoBlockerHint()
                IosButton("Jetzt updaten", modifier = Modifier.fillMaxWidth().padding(top = 12.dp), onClick = onInstall)
            }
            is UpdateState.Downloading -> {
                Title("Lade v${state.release.version} …")
                LinearProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(4.dp)),
                    color = Ios.colors.blue,
                    trackColor = Ios.colors.fill,
                    drawStopIndicator = {},
                )
                Sub("${(state.progress * 100).toInt()} %")
            }
            is UpdateState.Ready -> {
                Title("📦 v${state.release.version} ist bereit")
                Sub("Im Android-Dialog auf „Aktualisieren“ tippen. Kein Dialog gekommen? Nochmal tippen.")
                AutoBlockerHint()
                IosButton("Installieren", modifier = Modifier.fillMaxWidth().padding(top = 12.dp), onClick = onInstall)
                Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                    TextAction("Klappt nicht? Im Browser laden") { openBrowser() }
                }
            }
            is UpdateState.NeedsPermission -> {
                Title("🔐 Einmal erlauben")
                Sub("Damit MemeSweep Updates installieren darf: „Apps aus dieser Quelle zulassen“ aktivieren, dann zurück.")
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IosButton("Einstellungen", filled = false, modifier = Modifier.weight(1f)) {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                                .setData(Uri.parse("package:${context.packageName}"))
                        )
                    }
                    IosButton("Jetzt updaten", modifier = Modifier.weight(1f), onClick = onInstall)
                }
            }
            is UpdateState.Failed -> {
                Title("⚠️ Update fehlgeschlagen")
                Sub(state.error)
                AutoBlockerHint()
                if (state.release != null) {
                    IosButton("Nochmal versuchen", modifier = Modifier.fillMaxWidth().padding(top = 12.dp), onClick = onInstall)
                }
                Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                    TextAction("Im Browser laden") { openBrowser() }
                }
            }
            UpdateState.None -> Unit
        }
    }
}

/** Samsung: Die "Automatische Sperre" blockiert Updates außerhalb des Play Stores. */
@Composable
private fun AutoBlockerHint() {
    if (!Updater.isSamsung) return
    val context = LocalContext.current
    Column(
        Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Ios.colors.orange.copy(alpha = 0.15f))
            .padding(12.dp),
    ) {
        Text("🔒 Vorher „Automatische Sperre“ ausschalten", style = MaterialTheme.typography.labelLarge, color = Ios.colors.label)
        Text(
            "Einstellungen → Sicherheit und Datenschutz → Automatische Sperre. Nach dem Update erinnert dich die App ans Wiedereinschalten.",
            style = MaterialTheme.typography.bodySmall,
            color = Ios.colors.secondaryLabel,
        )
        TextAction("Sicherheits-Einstellungen öffnen", color = Ios.colors.orange) { Updater.openSecuritySettings(context) }
    }
}

/** Nach einem Update: daran erinnern, die Samsung-Sperre wieder einzuschalten. */
@Composable
fun ReenableBlockerCard(installed: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Ios.colors.card)
            .padding(16.dp),
    ) {
        Title("✅ Update auf v$installed installiert")
        Sub("Denk dran, die „Automatische Sperre“ wieder einzuschalten – sie schützt dich vor fremden Apps.")
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IosButton("Später", filled = false, modifier = Modifier.weight(1f), onClick = onDismiss)
            IosButton("Einschalten", color = Ios.colors.green, modifier = Modifier.weight(1f)) {
                Updater.openSecuritySettings(context)
                onDismiss()
            }
        }
    }
}

@Composable
private fun Title(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, color = Ios.colors.label)

@Composable
private fun Sub(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = Ios.colors.secondaryLabel, modifier = Modifier.padding(top = 2.dp))
