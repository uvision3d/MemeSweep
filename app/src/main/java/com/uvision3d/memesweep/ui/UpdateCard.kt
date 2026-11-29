package com.uvision3d.memesweep.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.uvision3d.memesweep.UpdateState

/** Notausgang: Release-Seite im Browser öffnen und die APK von Hand installieren. */
@Composable
private fun BrowserFallback() {
    val context = LocalContext.current
    TextButton(onClick = {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/uvision3d/memesweep/releases/latest"))
        )
    }) { Text("🌐 Klappt nicht? Im Browser laden") }
}

@Composable
fun UpdateCard(state: UpdateState, installed: String, onInstall: () -> Unit) {
    if (state is UpdateState.None) return
    val context = LocalContext.current
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            when (state) {
                is UpdateState.Available -> {
                    Text("⬆️ Update verfügbar: v${state.release.version}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Installiert: v$installed · ${Formatter.formatShortFileSize(context, state.release.sizeBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (state.release.notes.isNotBlank()) {
                        Text(
                            state.release.notes,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    Button(onClick = onInstall, modifier = Modifier.padding(top = 8.dp)) { Text("Jetzt updaten") }
                }
                is UpdateState.Downloading -> {
                    Text("⬇️ Lade v${state.release.version}…", style = MaterialTheme.typography.titleMedium)
                    LinearProgressIndicator(
                        progress = { state.progress },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                    Text("${(state.progress * 100).toInt()} %", style = MaterialTheme.typography.bodySmall)
                }
                is UpdateState.Ready -> {
                    Text("📦 v${state.release.version} ist bereit", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Im Android-Dialog auf „Aktualisieren“ tippen. Kein Dialog gekommen oder weggedrückt? " +
                            "Einfach nochmal tippen.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Button(onClick = onInstall, modifier = Modifier.padding(top = 8.dp)) { Text("Installieren") }
                    BrowserFallback()
                }
                is UpdateState.NeedsPermission -> {
                    Text("🔐 Einmal erlauben", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Damit MemeSweep sich selbst updaten darf, aktiviere „Apps aus dieser Quelle zulassen“. " +
                            "Danach zurück und nochmal auf „Jetzt updaten“.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Button(
                        onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                                    .setData(Uri.parse("package:${context.packageName}"))
                            )
                        },
                        modifier = Modifier.padding(top = 8.dp),
                    ) { Text("Einstellungen öffnen") }
                    Button(onClick = onInstall, modifier = Modifier.padding(top = 4.dp)) { Text("Jetzt updaten") }
                }
                is UpdateState.Failed -> {
                    Text("⚠️ Update fehlgeschlagen", style = MaterialTheme.typography.titleMedium)
                    Text(state.error, style = MaterialTheme.typography.bodySmall)
                    if (state.release != null) {
                        Button(onClick = onInstall, modifier = Modifier.padding(top = 8.dp)) { Text("Nochmal versuchen") }
                    }
                    BrowserFallback()
                }
                UpdateState.None -> Unit
            }
        }
    }
}
