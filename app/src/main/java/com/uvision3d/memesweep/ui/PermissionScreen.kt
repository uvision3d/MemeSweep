package com.uvision3d.memesweep.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun PermissionScreen(partial: Boolean, onRequest: () -> Unit) {
    val context = LocalContext.current
    Scaffold { pad ->
        Column(
            modifier = Modifier.fillMaxSize().padding(pad).padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("🧹", style = MaterialTheme.typography.displayLarge)
            Spacer(Modifier.height(16.dp))
            Text("MemeSweep", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(12.dp))
            Text(
                if (partial) {
                    "Du hast nur ein paar ausgewählte Fotos freigegeben. Zum Aufräumen brauche ich " +
                        "Zugriff auf alle Fotos – sonst seh ich die Memes ja nicht 👀"
                } else {
                    "Ich scanne deine Galerie nach Memes und Screenshots. Alles passiert nur auf " +
                        "deinem Handy, nichts wird hochgeladen 🔒"
                },
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onRequest) { Text("Zugriff auf alle Fotos erlauben") }
            if (partial) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            .setData(Uri.parse("package:${context.packageName}"))
                    )
                }) { Text("In den Einstellungen ändern") }
            }
        }
    }
}
