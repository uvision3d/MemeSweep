package com.uvision3d.memesweep.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun PermissionScreen(partial: Boolean, onRequest: () -> Unit) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Ios.colors.background)
            .safeDrawingPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("🧹", fontSize = 72.sp)
        Spacer(Modifier.height(16.dp))
        Text("MemeSweep", style = MaterialTheme.typography.displaySmall, color = Ios.colors.label)
        Spacer(Modifier.height(12.dp))
        Text(
            if (partial) {
                "Du hast nur ein paar Fotos freigegeben. Zum Aufräumen braucht die App Zugriff auf alle " +
                    "Fotos – sonst sieht sie den Müll ja nicht 👀"
            } else {
                "Findet unnütze Bilder in deiner Galerie – Memes, Duplikate, alte Screenshots, Fehlfotos. " +
                    "Alles passiert nur auf deinem Handy, nichts wird hochgeladen 🔒"
            },
            style = MaterialTheme.typography.bodyLarge,
            color = Ios.colors.secondaryLabel,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(32.dp))
        IosButton("Zugriff auf alle Fotos erlauben", modifier = Modifier.fillMaxWidth(), onClick = onRequest)
        if (partial) {
            Spacer(Modifier.height(10.dp))
            IosButton("In den Einstellungen ändern", filled = false, modifier = Modifier.fillMaxWidth()) {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(Uri.parse("package:${context.packageName}"))
                )
            }
        }
    }
}
