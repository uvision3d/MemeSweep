package com.uvision3d.memesweep.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.uvision3d.memesweep.Folder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoldersScreen(
    folders: List<Folder>,
    onBack: () -> Unit,
    onToggle: (String, Boolean) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("📁 Ordner ausschließen") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                    }
                },
            )
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad)) {
            item {
                Text(
                    "Bilder in ausgeschlossenen Ordnern (inkl. Unterordnern) werden nie vorgeschlagen. " +
                        "Perfekt für deine Meme-Sammlung, die bleiben soll 😎",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }
            if (folders.isEmpty()) {
                item { Text("Noch keine Ordner – erst scannen lassen.", Modifier.padding(16.dp)) }
            }
            items(folders, key = { it.path }) { folder ->
                ListItem(
                    headlineContent = { Text(folder.path.trimEnd('/').substringAfterLast('/')) },
                    supportingContent = {
                        Column {
                            Text(folder.path, style = MaterialTheme.typography.bodySmall)
                            Text("${folder.count} Bilder", style = MaterialTheme.typography.bodySmall)
                        }
                    },
                    trailingContent = {
                        Switch(checked = folder.excluded, onCheckedChange = { onToggle(folder.path, it) })
                    },
                )
                HorizontalDivider()
            }
        }
    }
}
