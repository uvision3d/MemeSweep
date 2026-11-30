package com.uvision3d.memesweep.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.uvision3d.memesweep.Folder

/** Unterseite der Einstellungen: Ordner, die nie durchsucht werden. */
@Composable
fun FoldersScreen(
    folders: List<Folder>,
    onBack: () -> Unit,
    onToggle: (String, Boolean) -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Ios.colors.background)) {
        NavBar(title = "Ordner", backLabel = "Einstellungen", onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
            item {
                SectionFooter(
                    "Bilder in ausgeschalteten Ordnern (inkl. Unterordnern) werden nie vorgeschlagen – " +
                        "perfekt für Sammlungen, die bleiben sollen 😎",
                )
            }
            item {
                SectionHeader("Ordner in deiner Galerie")
                InsetGroup {
                    if (folders.isEmpty()) GroupRow("Noch keine Ordner – erst scannen lassen")
                    folders.forEachIndexed { i, f ->
                        if (i > 0) RowDivider()
                        GroupRow(
                            title = f.path.trimEnd('/').substringAfterLast('/'),
                            subtitle = "${f.count} Bilder · ${f.path.trimEnd('/')}",
                            trailing = { IosSwitch(!f.excluded) { on -> onToggle(f.path, !on) } },
                        )
                    }
                }
                SectionFooter("Schalter an = wird durchsucht, aus = ignoriert.")
            }
        }
    }
}
